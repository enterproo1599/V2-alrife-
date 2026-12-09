package com.example.ui.auth

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.example.data.local.AppUserSettings
import com.example.domain.model.ProjectRole
import com.example.ui.theme.CalligraphicBrandSeal
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.DeepSlate
import com.example.ui.theme.LuxuryLetterAEmblem
import com.example.ui.theme.MidnightSlate
import com.example.ui.theme.SoftGold
import com.example.ui.theme.WarmAmber
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

private const val AUTH_TAG = "AuthScreen"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuthScreen(
    settings: AppUserSettings,
    onGoogleAuthSuccess: () -> Unit,
    onOfflineWorkspaceEnter: (userName: String, roleKey: String, code: String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var showOtherMethodsSheet by remember { mutableStateOf(false) }

    // Silent auto sign-in check on startup
    LaunchedEffect(Unit) {
        attemptAutoSignIn(context, credentialManager, scope, onGoogleAuthSuccess)
    }

    Scaffold { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(listOf(DeepSlate, MidnightSlate, Color(0xFF0A101E)))
                )
                .padding(innerPadding),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 540.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                LuxuryLetterAEmblem(size = 86.dp)

                Text(
                    text = settings.appTitle,
                    style = MaterialTheme.typography.displayMedium,
                    color = SoftGold,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "نظام الإشراف الهندسي ومتابعة المشاريع الحية",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFFCBD5E1),
                    textAlign = TextAlign.Center
                )

                CalligraphicBrandSeal(
                    title = settings.officeName,
                    subtitle = "الاستشاري المشرف",
                    badgeTag = "مكتب هندسي",
                    darkMode = true
                )
                CalligraphicBrandSeal(
                    title = settings.clientName,
                    subtitle = settings.engineerCredit,
                    badgeTag = "الجهة والمنفذ",
                    darkMode = true
                )

                Card(
                    colors = CardDefaults.cardColors(containerColor = MidnightSlate.copy(alpha = 0.92f)),
                    border = BorderStroke(1.dp, ChampagneGold.copy(alpha = 0.45f)),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Button(
                            onClick = {
                                isLoading = true
                                errorMsg = null
                                onGoogleSignInClicked(
                                    context = context,
                                    credentialManager = credentialManager,
                                    scope = scope,
                                    onSuccess = {
                                        isLoading = false
                                        onGoogleAuthSuccess()
                                    },
                                    onError = {
                                        isLoading = false
                                        errorMsg = it
                                    },
                                    onCancelled = { isLoading = false }
                                )
                            },
                            enabled = !isLoading,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ChampagneGold,
                                contentColor = DeepSlate
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("google_signin_button")
                        ) {
                            if (isLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    color = DeepSlate,
                                    strokeWidth = 2.5.dp
                                )
                            } else {
                                Icon(Icons.AutoMirrored.Rounded.Login, contentDescription = "Google Sign In")
                                Spacer(Modifier.size(8.dp))
                                Text("تسجيل الدخول بحساب Google (مزامنة سحابية فورية)", fontWeight = FontWeight.Bold)
                            }
                        }

                        OutlinedButton(
                            onClick = { showOtherMethodsSheet = true },
                            border = BorderStroke(1.2.dp, WarmAmber.copy(alpha = 0.7f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = SoftGold),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("other_auth_methods_button")
                        ) {
                            Icon(Icons.Rounded.Tune, contentDescription = "طرق أخرى")
                            Spacer(Modifier.size(8.dp))
                            Text("طرق أخرى (أكواد الأدوار والعمل الميداني)", fontWeight = FontWeight.SemiBold)
                        }

                        if (!errorMsg.isNullOrBlank()) {
                            Surface(
                                color = MaterialTheme.colorScheme.error.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = errorMsg!!,
                                    color = Color(0xFFFCA5A5),
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showOtherMethodsSheet) {
        var userName by remember { mutableStateOf("") }
        var joinCode by remember { mutableStateOf("") }
        var selectedRole by remember { mutableStateOf(ProjectRole.OWNER) }

        ModalBottomSheet(
            onDismissRequest = { showOtherMethodsSheet = false },
            containerColor = DeepSlate,
            contentColor = Color.White
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Key, contentDescription = null, tint = ChampagneGold)
                    Text("طرق الدخول والأكواد لكل الأدوار", style = MaterialTheme.typography.titleLarge, color = SoftGold)
                }

                Text(
                    "يسمح التطبيق بدخول أي مهندس أو مقاول أو مالك باستخدام كود الدعوة الخاص بدوره، وتعمل المزامنة التلقائية عبر الإنترنت والموقع فور ربط حساب Google.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFFCBD5E1)
                )

                OutlinedTextField(
                    value = userName,
                    onValueChange = { userName = it },
                    label = { Text("الاسم الكامل (مثال: م/ عمرو عيسى)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("other_auth_name_input")
                )

                OutlinedTextField(
                    value = joinCode,
                    onValueChange = { joinCode = it.uppercase() },
                    label = { Text("كود الدخول / الدعوة (مثال: OWN-2026 أو من المالك)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("other_auth_code_input")
                )

                Text("اختر الدور أو انسخ نموذج الكود القياسي:", color = ChampagneGold, fontWeight = FontWeight.Bold)

                val sampleCodes = listOf(
                    ProjectRole.OWNER to "OWN-2026",
                    ProjectRole.CONSULTANT to "CON-2026",
                    ProjectRole.SITE_ENG to "SIT-2026",
                    ProjectRole.SURVEYOR to "SUR-2026",
                    ProjectRole.CONTRACTOR to "CTR-2026",
                    ProjectRole.VIEWER to "VIW-2026"
                )
                sampleCodes.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        pair.forEach { (role, sampleCode) ->
                            val isSelected = selectedRole == role
                            OutlinedButton(
                                onClick = {
                                    selectedRole = role
                                    if (joinCode.isBlank()) joinCode = sampleCode
                                },
                                border = BorderStroke(1.dp, if (isSelected) ChampagneGold else Color(0xFF475569)),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = if (isSelected) ChampagneGold.copy(alpha = 0.2f) else Color.Transparent,
                                    contentColor = if (isSelected) SoftGold else Color(0xFFCBD5E1)
                                ),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(role.arabicLabel, fontWeight = FontWeight.Bold)
                                    Text(sampleCode, style = MaterialTheme.typography.labelLarge, color = WarmAmber)
                                }
                            }
                        }
                    }
                }

                Surface(
                    color = MidnightSlate,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.Security, contentDescription = null, tint = WarmAmber)
                        Text(
                            "الدخول بالكود يفتح التطبيق فوراً على الجهاز. لتفعيل المزامنة السحابية وموقع الويب تلقائياً، اربط حساب Google من زر التسجيل أو من الإعدادات.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFFE2E8F0)
                        )
                    }
                }

                Button(
                    onClick = {
                        val finalName = userName.trim().ifBlank { selectedRole.arabicLabel }
                        val finalCode = joinCode.trim().ifBlank { "LOCAL-${selectedRole.key.uppercase()}" }
                        showOtherMethodsSheet = false
                        onOfflineWorkspaceEnter(finalName, selectedRole.key, finalCode)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ChampagneGold, contentColor = DeepSlate),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("enter_with_code_button")
                ) {
                    Icon(Icons.Rounded.Badge, contentDescription = null)
                    Spacer(Modifier.size(8.dp))
                    Text("دخول بالكود المختار", fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

private fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onSuccess: () -> Unit
) {
    if (Firebase.auth.currentUser != null) {
        onSuccess()
        return
    }
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        return
    }
    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()
    scope.launch {
        try {
            val cred = credentialManager.getCredential(context, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onSuccess()
            }
        } catch (_: NoCredentialException) {
            // No previously authorized Google account on device
        } catch (_: Exception) {
            // Silent check stays quiet on clean emulator
        }
    }
}

fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onSuccess: () -> Unit,
    onError: (String) -> Unit,
    onCancelled: () -> Unit
) {
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        onError("إعداد Google Sign-In غير متوفر (default_web_client_id)")
        return
    }
    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()
    scope.launch {
        try {
            val activity = context as? Activity
                ?: throw IllegalStateException("يتطلب تسجيل الدخول Activity ساري")
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onSuccess()
            } else {
                onError("نوع الاعتماد غير متوافق مع Google")
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w(AUTH_TAG, "Google Sign-In cancelled or dismissed: ${e.message}", e)
            onCancelled()
        } catch (e: NoCredentialException) {
            Log.w(AUTH_TAG, "No Google credentials found on device: ${e.message}", e)
            onError("لا يوجد حساب Google مضاف على الجهاز حالياً. أضف حساب Google من إعدادات الهاتف أو استخدم (طرق أخرى) بأكواد الأدوار.")
        } catch (e: Exception) {
            Log.e(AUTH_TAG, "Google Sign-In failed", e)
            onError(e.localizedMessage ?: "فشل تسجيل الدخول بحساب Google")
        }
    }
}
