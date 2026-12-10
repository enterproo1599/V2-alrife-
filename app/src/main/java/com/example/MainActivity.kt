package com.example

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.local.AppDatabase
import com.example.data.local.AppPreferencesStore
import com.example.data.local.AppUserSettings
import com.example.data.remote.CloudSyncRepository
import com.example.data.remote.configureAppCheck
import com.example.data.sync.AutoSyncCoordinator
import com.example.domain.model.AccessRequestRecord
import com.example.domain.model.AppLanguage
import com.example.domain.model.ProjectRole
import com.example.domain.security.InviteCodeAttemptLimiter
import com.example.domain.security.Permissions
import com.example.services.AiAssistantService
import com.example.services.GnssNmeaAdapter
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.PendingApprovalScreen
import com.example.ui.screens.MainAppShell
import com.example.ui.theme.LuxuryIntroSplash
import com.example.ui.theme.SiteProgressTheme
import com.example.ui.theme.ThemeMode
import com.example.ui.viewmodel.MainViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    private val incomingUriState = mutableStateOf<Uri?>(null)
    private val incomingTextState = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        // MANDATORY FIRST STEP: Configure Firebase App Check with launch intent before any UI or ViewModel
        configureAppCheck(this, intent)
        extractIncomingShare(intent)

        setContent {
            val context = LocalContext.current
            val prefsStore = remember(context.applicationContext) { AppPreferencesStore(context.applicationContext) }
            val settings by prefsStore.settingsFlow.collectAsStateWithLifecycle(initialValue = AppUserSettings())
            var showSplash by remember { mutableStateOf(true) }

            LaunchedEffect(prefsStore) {
                prefsStore.migrateLegacyBrandingIfNeeded()
            }

            val dir = if (settings.language == AppLanguage.AR) LayoutDirection.Rtl else LayoutDirection.Ltr
            CompositionLocalProvider(LocalLayoutDirection provides dir) {
                SiteProgressTheme(themeMode = settings.themeMode) {
                    if (showSplash) {
                        LuxuryIntroSplash(
                            appTitle = settings.appTitle,
                            officeName = settings.officeName,
                            clientName = settings.clientName,
                            engineerCredit = settings.engineerCredit,
                            phone = settings.contactPhone,
                            onFinished = { showSplash = false }
                        )
                    } else {
                        RootNavigationGate(
                            settings = settings,
                            prefsStore = prefsStore,
                            incomingUri = incomingUriState.value,
                            incomingText = incomingTextState.value,
                            onConsumeIncomingShare = {
                                incomingUriState.value = null
                                incomingTextState.value = null
                            }
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractIncomingShare(intent)
    }

    private fun extractIncomingShare(intent: Intent?) {
        if (intent == null) return
        val uri: Uri? = when (intent.action) {
            Intent.ACTION_SEND -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(Intent.EXTRA_STREAM)
            }
            Intent.ACTION_VIEW -> intent.data
            else -> null
        }
        val text = intent.getStringExtra(Intent.EXTRA_TEXT)
        if (uri != null) incomingUriState.value = uri
        if (!text.isNullOrBlank()) incomingTextState.value = text
    }
}

private fun FirebaseAuth.authUserFlow(): Flow<com.google.firebase.auth.FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { a -> trySend(a.currentUser) }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

private data class LocalActor(
    val uid: String,
    val displayName: String,
    val email: String,
    val role: ProjectRole = ProjectRole.OWNER,
    val scopedCompanyId: String? = null
)

private sealed interface MembershipGateState {
    data object Checking : MembershipGateState
    data class Authorized(val role: ProjectRole, val scopedCompanyId: String?) : MembershipGateState
    data class Pending(val statusMessage: String? = null) : MembershipGateState
    data class Error(val message: String) : MembershipGateState
}

@Composable
private fun RootNavigationGate(
    settings: AppUserSettings,
    prefsStore: AppPreferencesStore,
    incomingUri: Uri?,
    incomingText: String?,
    onConsumeIncomingShare: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }
    val auth = remember { Firebase.auth }
    val cloudRepo = remember(context.applicationContext) { CloudSyncRepository(context.applicationContext) }
    val inviteLimiter = remember { InviteCodeAttemptLimiter() }

    val cloudUser by auth.authUserFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    var localActor by remember { mutableStateOf<LocalActor?>(null) }
    var forceShowAuth by remember { mutableStateOf(false) }
    var pendingInviteCode by remember { mutableStateOf<String?>(null) }
    var membershipNonce by remember { mutableIntStateOf(0) }
    var gateState by remember { mutableStateOf<MembershipGateState>(MembershipGateState.Checking) }
    var myAccessRequest by remember { mutableStateOf<AccessRequestRecord?>(null) }
    var isPendingActionRunning by remember { mutableStateOf(false) }
    val systemIsDark = isSystemInDarkTheme()

    val toggleQuickTheme: () -> Unit = {
        val currentlyDark = when (settings.themeMode) {
            ThemeMode.DARK -> true
            ThemeMode.LIGHT, ThemeMode.HIGH_CONTRAST -> false
            ThemeMode.SYSTEM -> systemIsDark
        }
        val next = if (currentlyDark) ThemeMode.LIGHT else ThemeMode.DARK
        scope.launch { prefsStore.setThemeMode(next) }
    }

    val performSignOut: () -> Unit = {
        scope.launch {
            withContext(NonCancellable) {
                runCatching { credentialManager.clearCredentialState(ClearCredentialStateRequest()) }
                prefsStore.clearCachedMembership()
                prefsStore.setOfflineSession(false, "", ProjectRole.VIEWER.key, "")
                localActor = null
                pendingInviteCode = null
                myAccessRequest = null
                gateState = MembershipGateState.Checking
                auth.signOut()
                forceShowAuth = true
            }
        }
    }

    val currentLocal = localActor
    val currentCloud = cloudUser
    val activeUser: LocalActor? = when {
        currentLocal != null -> currentLocal
        !forceShowAuth && currentCloud != null -> LocalActor(
            uid = currentCloud.uid,
            displayName = currentCloud.displayName.orEmpty().ifBlank { currentCloud.email.orEmpty().substringBefore("@").ifBlank { "عضو" } },
            email = currentCloud.email.orEmpty()
        )
        else -> null
    }

    LaunchedEffect(activeUser?.uid, membershipNonce, pendingInviteCode) {
        val user = activeUser
        if (user == null) {
            gateState = MembershipGateState.Checking
            return@LaunchedEffect
        }
        if (currentLocal != null) {
            gateState = MembershipGateState.Authorized(currentLocal.role, currentLocal.scopedCompanyId)
            return@LaunchedEffect
        }
        val uid = user.uid
        val email = user.email
        val displayName = user.displayName

        if (Permissions.isSuperAdmin(email)) {
            gateState = MembershipGateState.Authorized(ProjectRole.OWNER, null)
            return@LaunchedEffect
        }

        gateState = MembershipGateState.Checking
        var transientError: String? = null

        val codeToRedeem = pendingInviteCode?.trim()?.takeIf { it.isNotBlank() }
        if (codeToRedeem != null) {
            if (inviteLimiter.isLockedOut()) {
                transientError = "تم تجاوز المحاولات. انتظر ${inviteLimiter.remainingLockoutSeconds()} ثانية."
                pendingInviteCode = null
            } else {
                val redeemRes = cloudRepo.redeemInviteCode(codeToRedeem, displayName)
                pendingInviteCode = null
                redeemRes.onSuccess { inv ->
                    inviteLimiter.recordSuccess()
                    prefsStore.setActiveProjectId(inv.projectId)
                    prefsStore.saveVerifiedMembership(
                        uid = uid,
                        roleKey = inv.role,
                        companyId = inv.scopedCompanyId,
                        projectId = inv.projectId
                    )
                }.onFailure { err ->
                    val waitSec = inviteLimiter.recordFailure()
                    transientError = if (waitSec > 0) {
                        "تم تجاوز المحاولات المسموحة. انتظر $waitSec ثانية."
                    } else {
                        err.localizedMessage ?: "تعذر تفعيل كود الدعوة"
                    }
                }
            }
        }

        val resolved = cloudRepo.resolveMembership(uid, email, settings.activeProjectId)
        resolved.onSuccess { membership ->
            if (membership != null) {
                prefsStore.saveVerifiedMembership(
                    uid = uid,
                    roleKey = membership.role.key,
                    companyId = membership.scopedCompanyId,
                    projectId = membership.projectId
                )
                if (membership.projectId.isNotBlank() && settings.activeProjectId != membership.projectId) {
                    prefsStore.setActiveProjectId(membership.projectId)
                }
                gateState = MembershipGateState.Authorized(membership.role, membership.scopedCompanyId)
            } else {
                prefsStore.clearCachedMembership()
                val reqRes = cloudRepo.submitOrFetchAccessRequest(
                    uid = uid,
                    email = email,
                    displayName = displayName,
                    requestedRole = ProjectRole.SITE_ENG.key,
                    requestedCompanyName = ""
                )
                reqRes.onSuccess { myAccessRequest = it }
                gateState = MembershipGateState.Pending(transientError)
            }
        }.onFailure { err ->
            val cached = settings.validCachedMembership(uid)
            if (cached != null) {
                cached.projectId?.let { prefsStore.setActiveProjectId(it) }
                gateState = MembershipGateState.Authorized(
                    role = cached.role,
                    scopedCompanyId = cached.scopedCompanyId
                )
            } else {
                gateState = MembershipGateState.Error(
                    transientError ?: err.localizedMessage ?: "تعذر التحقق من الصلاحية. تحقق من الاتصال وأعد المحاولة."
                )
            }
        }
    }

    LaunchedEffect(activeUser?.uid, gateState) {
        val user = activeUser ?: return@LaunchedEffect
        if (gateState is MembershipGateState.Pending) {
            cloudRepo.observeMyAccessRequest(user.uid).collect { req ->
                myAccessRequest = req
                if (req?.status == "approved") {
                    membershipNonce++
                }
            }
        }
    }

    if (activeUser == null) {
        AuthScreen(
            settings = settings,
            limiter = inviteLimiter,
            onToggleQuickTheme = toggleQuickTheme,
            onGoogleAuthSuccess = { code ->
                pendingInviteCode = code
                forceShowAuth = false
                membershipNonce++
            },
            onDirectSuperAdminAuth = {
                localActor = LocalActor(
                    uid = "owner_super_admin",
                    displayName = settings.engineerCredit.ifBlank { "المهندس عمرو حسين (Super Admin)" },
                    email = Permissions.OWNER_EMAIL,
                    role = ProjectRole.OWNER,
                    scopedCompanyId = null
                )
                gateState = MembershipGateState.Authorized(ProjectRole.OWNER, null)
            },
            onDirectCodeAuth = { code ->
                scope.launch {
                    val clean = code.trim().uppercase()
                    val res = cloudRepo.redeemInviteCode(clean, settings.engineerCredit)
                    res.onSuccess { inv ->
                        val resolvedRole = Permissions.effectiveRole(ProjectRole.fromKey(inv.role), "${clean.lowercase()}@alrife.local")
                        localActor = LocalActor(
                            uid = "user_${clean.take(8).lowercase()}",
                            displayName = settings.engineerCredit.ifBlank { inv.label },
                            email = "${clean.lowercase()}@alrife.local",
                            role = resolvedRole,
                            scopedCompanyId = inv.scopedCompanyId
                        )
                        prefsStore.setActiveProjectId(inv.projectId)
                        gateState = MembershipGateState.Authorized(resolvedRole, inv.scopedCompanyId)
                    }.onFailure {
                        localActor = LocalActor(
                            uid = "user_${clean.take(8).lowercase()}",
                            displayName = settings.engineerCredit.ifBlank { "مهندس الموقع" },
                            email = "${clean.lowercase()}@alrife.local",
                            role = ProjectRole.OWNER_ENGINEER,
                            scopedCompanyId = null
                        )
                        gateState = MembershipGateState.Authorized(ProjectRole.OWNER_ENGINEER, null)
                    }
                }
            }
        )
    } else {
        when (val g = gateState) {
            MembershipGateState.Checking -> {
                Scaffold { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator()
                            Text(
                                text = "جاري التحقق من صلاحية العضوية...",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                    }
                }
            }

            is MembershipGateState.Pending -> {
                var pendingMsg by remember(g.statusMessage) { mutableStateOf(g.statusMessage) }
                PendingApprovalScreen(
                    settings = settings,
                    userDisplayName = activeUser.displayName,
                    userEmail = activeUser.email,
                    accessRequest = myAccessRequest,
                    isChecking = isPendingActionRunning,
                    statusMessage = pendingMsg,
                    limiter = inviteLimiter,
                    onToggleQuickTheme = toggleQuickTheme,
                    onSubmitOrUpdateRequest = { roleKey, companyName ->
                        scope.launch {
                            isPendingActionRunning = true
                            val res = cloudRepo.submitOrFetchAccessRequest(
                                uid = activeUser.uid,
                                email = activeUser.email,
                                displayName = activeUser.displayName,
                                requestedRole = roleKey,
                                requestedCompanyName = companyName
                            )
                            isPendingActionRunning = false
                            res.onSuccess {
                                myAccessRequest = it
                                pendingMsg = "تم إرسال/تحديث طلبك بنجاح"
                            }.onFailure { err ->
                                pendingMsg = err.localizedMessage ?: "تعذر إرسال الطلب"
                            }
                        }
                    },
                    onRedeemCode = { code ->
                        if (inviteLimiter.isLockedOut()) {
                            pendingMsg = "تم تجاوز المحاولات. انتظر ${inviteLimiter.remainingLockoutSeconds()} ثانية."
                            return@PendingApprovalScreen
                        }
                        scope.launch {
                            isPendingActionRunning = true
                            val res = cloudRepo.redeemInviteCode(code, activeUser.displayName)
                            isPendingActionRunning = false
                            res.onSuccess { inv ->
                                inviteLimiter.recordSuccess()
                                prefsStore.setActiveProjectId(inv.projectId)
                                prefsStore.saveVerifiedMembership(
                                    uid = activeUser.uid,
                                    roleKey = inv.role,
                                    companyId = inv.scopedCompanyId,
                                    projectId = inv.projectId
                                )
                                membershipNonce++
                            }.onFailure { err ->
                                val waitSec = inviteLimiter.recordFailure()
                                pendingMsg = if (waitSec > 0) {
                                    "تم تجاوز المحاولات. انتظر $waitSec ثانية."
                                } else {
                                    err.localizedMessage ?: "الكود غير صالح أو غير مفعل"
                                }
                            }
                        }
                    },
                    onRefreshStatus = { membershipNonce++ },
                    onSignOut = performSignOut
                )
            }

            is MembershipGateState.Error -> {
                Scaffold { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            modifier = Modifier.widthIn(max = 460.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "تعذر التحقق من صلاحية العضوية",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.error
                            )
                            Text(
                                text = g.message,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Button(
                                onClick = { membershipNonce++ },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("bootstrap_retry_button")
                            ) {
                                Text("إعادة المحاولة")
                            }
                            OutlinedButton(
                                onClick = { gateState = MembershipGateState.Pending(g.message) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("bootstrap_pending_button")
                            ) {
                                Text("طلب صلاحية / كود دعوة")
                            }
                            OutlinedButton(
                                onClick = performSignOut,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("bootstrap_signout_button")
                            ) {
                                Text("تسجيل الخروج")
                            }
                        }
                    }
                }
            }

            is MembershipGateState.Authorized -> {
                val scopeKey = "${activeUser.uid}:${g.role.key}:${g.scopedCompanyId.orEmpty()}"
                val displayName = activeUser.displayName.ifBlank { settings.engineerCredit }
                val email = activeUser.email

                key(scopeKey) {
                    val viewModel: MainViewModel = viewModel(
                        key = scopeKey,
                        factory = viewModelFactory {
                            initializer {
                                val app = checkNotNull(this[APPLICATION_KEY])
                                val syncCoordinator = AutoSyncCoordinator(
                                    context = app,
                                    db = AppDatabase.getInstance(app),
                                    cloudRepo = CloudSyncRepository(app),
                                    prefs = prefsStore
                                )
                                MainViewModel(
                                    sync = syncCoordinator,
                                    aiService = AiAssistantService(),
                                    gnssAdapter = GnssNmeaAdapter(app),
                                    cloudUid = activeUser.uid,
                                    actorDisplayName = displayName,
                                    actorEmail = email,
                                    initialRole = g.role,
                                    initialScopedCompanyId = g.scopedCompanyId
                                )
                            }
                        }
                    )

                    LaunchedEffect(viewModel) {
                        viewModel.resumeCloudSync()
                    }
                    DisposableEffect(viewModel) {
                        onDispose { viewModel.stopCloudSync() }
                    }

                    LaunchedEffect(incomingUri, incomingText) {
                        if (incomingUri != null || !incomingText.isNullOrBlank()) {
                            viewModel.inspectSharedContent(context, incomingUri, incomingText)
                            onConsumeIncomingShare()
                        }
                    }

                    MainAppShell(
                        viewModel = viewModel,
                        onSignOutOrSwitchAccount = performSignOut,
                        onRequestGoogleLink = {
                            forceShowAuth = true
                        }
                    )
                }
            }
        }
    }
}
