package com.example

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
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
import com.example.domain.model.AppLanguage
import com.example.services.AiAssistantService
import com.example.services.GnssNmeaAdapter
import com.example.ui.auth.AuthScreen
import com.example.ui.screens.MainAppShell
import com.example.ui.theme.LuxuryIntroSplash
import com.example.ui.theme.SiteProgressTheme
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

            val dir = if (settings.language == AppLanguage.AR) LayoutDirection.Rtl else LayoutDirection.Ltr
            CompositionLocalProvider(LocalLayoutDirection provides dir) {
                SiteProgressTheme {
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
    val cloudUser by auth.authUserFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    var forceShowAuth by remember { mutableStateOf(false) }

    val canEnterWorkspace = (cloudUser != null || settings.offlineAccessActive) && !forceShowAuth

    if (!canEnterWorkspace) {
        AuthScreen(
            settings = settings,
            onGoogleAuthSuccess = {
                forceShowAuth = false
            },
            onOfflineWorkspaceEnter = { name, roleKey, code ->
                scope.launch {
                    prefsStore.setOfflineSession(true, name, roleKey, code)
                    forceShowAuth = false
                }
            }
        )
    } else {
        val scopeKey = cloudUser?.uid ?: "offline:${settings.offlineJoinCode.ifBlank { "local" }}"
        val displayName = cloudUser?.displayName ?: settings.offlineUserName.ifBlank { settings.engineerCredit }
        val email = cloudUser?.email.orEmpty()

        key(scopeKey) {
            val viewModel: MainViewModel = viewModel(
                key = scopeKey,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY])
                        val roomDb = AppDatabase.getInstance(app)
                        val cloudRepo = CloudSyncRepository(app)
                        val sync = AutoSyncCoordinator(app, roomDb, cloudRepo, prefsStore)
                        MainViewModel(
                            sync = sync,
                            aiService = AiAssistantService(),
                            gnssAdapter = GnssNmeaAdapter(app),
                            cloudUid = cloudUser?.uid,
                            actorDisplayName = displayName,
                            actorEmail = email
                        )
                    }
                }
            )

            LaunchedEffect(incomingUri, incomingText) {
                if (incomingUri != null || !incomingText.isNullOrBlank()) {
                    viewModel.inspectSharedContent(context, incomingUri, incomingText)
                    onConsumeIncomingShare()
                }
            }

            MainAppShell(
                viewModel = viewModel,
                onSignOutOrSwitchAccount = {
                    scope.launch {
                        withContext(NonCancellable) {
                            runCatching { credentialManager.clearCredentialState(ClearCredentialStateRequest()) }
                            prefsStore.setOfflineSession(false, "", settings.offlineUserRole, "")
                            auth.signOut()
                            forceShowAuth = true
                        }
                    }
                },
                onRequestGoogleLink = {
                    forceShowAuth = true
                }
            )
        }
    }
}
