package com.example.ui.auth

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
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
import com.example.domain.model.BrandConstants
import com.example.domain.security.InviteCodeAttemptLimiter
import com.example.ui.theme.CalligraphicBrandSeal
import com.example.ui.theme.SiteProgressThemeTokens
import com.example.ui.theme.VectorLetterALogo
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

private const val AUTH_TAG = "AuthScreen"

@Composable
fun AuthScreen(
    settings: AppUserSettings,
    limiter: InviteCodeAttemptLimiter = remember { InviteCodeAttemptLimiter() },
    onToggleQuickTheme: () -> Unit = {},
    onGoogleAuthSuccess: (pendingCode: String?) -> Unit,
    onDirectSuperAdminAuth: () -> Unit = {},
    onDirectCodeAuth: (code: String) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var showCodeEntry by remember { mutableStateOf(false) }
    var inviteCode by remember { mutableStateOf("") }
    var lockoutRemainingSec by remember { mutableIntStateOf(limiter.remainingLockoutSeconds()) }

    val scheme = MaterialTheme.colorScheme
    val brand = SiteProgressThemeTokens.colors

    LaunchedEffect(Unit) {
        attemptAutoSignIn(context, credentialManager, scope) {
            onGoogleAuthSuccess(null)
        }
    }

    LaunchedEffect(lockoutRemainingSec) {
        if (lockoutRemainingSec > 0) {
            delay(1000L)
            lockoutRemainingSec = limiter.remainingLockoutSeconds()
        }
    }

    val bgBrush = if (brand.isDark) {
        Brush.verticalGradient(listOf(brand.deepSlate, brand.midnightSlate, brand.abyssSlate))
    } else {
        Brush.verticalGradient(listOf(scheme.background, scheme.surface, scheme.background))
    }

    Scaffold { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(bgBrush)
                .padding(innerPadding)
        ) {
            IconButton(
                onClick = onToggleQuickTheme,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(12.dp)
                    .testTag("auth_theme_toggle_button")
            ) {
                Icon(
                    imageVector = when (settings.themeMode) {
                        com.example.ui.theme.ThemeMode.DARK -> Icons.Rounded.Tune
                        com.example.ui.theme.ThemeMode.HIGH_CONTRAST -> Icons.Rounded.LightMode
                        com.example.ui.theme.ThemeMode.SYSTEM, com.example.ui.theme.ThemeMode.LIGHT -> Icons.Rounded.DarkMode
                    },
                    contentDescription = "تبديل المظهر: مضيء / مظلم / تباين عالي",
                    tint = scheme.primary
                )
            }

            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .widthIn(max = 540.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                VectorLetterALogo(size = 86.dp, animated = false)

                Text(
                    text = settings.appTitle,
                    style = MaterialTheme.typography.displayLarge,
                    color = brand.onHeroContainer,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = settings.clientName,
                    style = MaterialTheme.typography.titleMedium,
                    color = brand.warmAmber,
                    textAlign = TextAlign.Center
                )

                CalligraphicBrandSeal(
                    title = settings.officeName,
                    subtitle = "${BrandConstants.CREATED_BY_LABEL} • ${settings.engineerCredit} • ${settings.contactPhone}",
                    badgeTag = "الاستشاري والمنفذ"
                )

                Card(
                    colors = CardDefaults.cardColors(containerColor = scheme.surface),
                    border = BorderStroke(if (brand.isHighContrast) 2.dp else 1.dp, brand.gold.copy(alpha = 0.55f)),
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
                                        val codeToBind = inviteCode.trim().takeIf { showCodeEntry && it.isNotBlank() }
                                        onGoogleAuthSuccess(codeToBind)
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
                                containerColor = scheme.primary,
                                contentColor = scheme.onPrimary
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
                                    color = scheme.onPrimary,
                                    strokeWidth = 2.5.dp
                                )
                            } else {
                                Icon(Icons.AutoMirrored.Rounded.Login, contentDescription = "Google Sign In")
                                Spacer(Modifier.size(8.dp))
                                Text("تسجيل الدخول بحساب Google", fontWeight = FontWeight.Bold)
                            }
                        }

                        Button(
                            onClick = onDirectSuperAdminAuth,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = brand.gold,
                                contentColor = brand.slateDeep
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("direct_admin_signin_button")
                        ) {
                            Icon(Icons.Rounded.Shield, contentDescription = null, tint = brand.slateDeep)
                            Spacer(Modifier.size(8.dp))
                            Text("دخول فوري كمدير النظام (amerhussine9@gmail.com)", fontWeight = FontWeight.Bold)
                        }

                        OutlinedButton(
                            onClick = { showCodeEntry = !showCodeEntry },
                            border = BorderStroke(1.2.dp, scheme.outline),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = scheme.onSurface),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("other_auth_methods_button")
                        ) {
                            Icon(Icons.Rounded.Tune, contentDescription = "الدخول بالكود")
                            Spacer(Modifier.size(8.dp))
                            Text("الدخول بالكود", fontWeight = FontWeight.SemiBold)
                        }

                        AnimatedVisibility(visible = showCodeEntry) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "أدخل كود الدعوة الممنوح لك من مدير المشروع (مثال: ALRIFE-2026 أو ENG-2026).",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = scheme.onSurfaceVariant
                                )
                                OutlinedTextField(
                                    value = inviteCode,
                                    onValueChange = { inviteCode = it.uppercase().trim() },
                                    label = { Text("كود الدعوة (مثال: ALRIFE-2026)") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("auth_invite_code_input")
                                )
                                if (lockoutRemainingSec > 0) {
                                    Text(
                                        text = "تم تجاوز الحد الأقصى للمحاولات. يرجى الانتظار $lockoutRemainingSec ثانية.",
                                        color = scheme.error,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                                Button(
                                    onClick = {
                                        val clean = inviteCode.trim()
                                        if (clean.isBlank()) {
                                            errorMsg = "أدخل كود الدعوة أولاً"
                                            return@Button
                                        }
                                        onDirectCodeAuth(clean)
                                    },
                                    enabled = inviteCode.isNotBlank(),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = scheme.secondary,
                                        contentColor = scheme.onSecondary
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("direct_code_enter_button")
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.Login, contentDescription = null)
                                    Spacer(Modifier.size(8.dp))
                                    Text("دخول فوري بالكود (للمعاينة والموقع)", fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = {
                                        val clean = inviteCode.trim()
                                        if (clean.isBlank()) {
                                            errorMsg = "أدخل كود الدعوة أولاً"
                                            return@OutlinedButton
                                        }
                                        lockoutRemainingSec = limiter.remainingLockoutSeconds()
                                        if (lockoutRemainingSec > 0) {
                                            errorMsg = "المحاولات مؤجلة لمدة $lockoutRemainingSec ثانية"
                                            return@OutlinedButton
                                        }
                                        isLoading = true
                                        errorMsg = null
                                        onGoogleSignInClicked(
                                            context = context,
                                            credentialManager = credentialManager,
                                            scope = scope,
                                            onSuccess = {
                                                isLoading = false
                                                onGoogleAuthSuccess(clean)
                                            },
                                            onError = {
                                                isLoading = false
                                                errorMsg = it
                                            },
                                            onCancelled = { isLoading = false }
                                        )
                                    },
                                    enabled = !isLoading && inviteCode.isNotBlank() && lockoutRemainingSec == 0,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("enter_with_code_button")
                                ) {
                                    Icon(Icons.Rounded.Key, contentDescription = null)
                                    Spacer(Modifier.size(8.dp))
                                    Text("ربط وتفعيل الكود عبر Google", fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        if (!errorMsg.isNullOrBlank()) {
                            Surface(
                                color = scheme.error.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = errorMsg!!,
                                    color = scheme.error,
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
            onError("لم يُعثر على حساب Google مضاف على هذا الجهاز/المحاكي. يمكنك الضغط على 'دخول فوري كمدير النظام' للمعاينة المباشرة فوراً.")
        } catch (e: Exception) {
            Log.e(AUTH_TAG, "Google Sign-In failed", e)
            onError(e.localizedMessage ?: "فشل تسجيل الدخول بحساب Google")
        }
    }
}
