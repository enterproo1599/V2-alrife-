package com.example.ui.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Refresh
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.local.AppUserSettings
import com.example.domain.model.AccessRequestRecord
import com.example.domain.model.ProjectRole
import com.example.domain.security.InviteCodeAttemptLimiter
import com.example.ui.theme.SiteProgressThemeTokens
import com.example.ui.theme.VectorLetterALogo
import kotlinx.coroutines.delay

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PendingApprovalScreen(
    settings: AppUserSettings,
    userDisplayName: String,
    userEmail: String,
    accessRequest: AccessRequestRecord?,
    isChecking: Boolean,
    statusMessage: String?,
    limiter: InviteCodeAttemptLimiter,
    onToggleQuickTheme: () -> Unit,
    onSubmitOrUpdateRequest: (roleKey: String, companyName: String) -> Unit,
    onRedeemCode: (String) -> Unit,
    onRefreshStatus: () -> Unit,
    onSignOut: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val brand = SiteProgressThemeTokens.colors

    var selectedRole by remember(accessRequest?.requestedRole) {
        mutableStateOf(ProjectRole.fromKey(accessRequest?.requestedRole ?: ProjectRole.SITE_ENG.key))
    }
    var companyName by remember(accessRequest?.requestedCompanyName) {
        mutableStateOf(accessRequest?.requestedCompanyName.orEmpty())
    }
    var inviteCode by remember { mutableStateOf("") }
    var lockoutRemainingSec by remember { mutableIntStateOf(limiter.remainingLockoutSeconds()) }

    LaunchedEffect(statusMessage) {
        lockoutRemainingSec = limiter.remainingLockoutSeconds()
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

    val isRejected = accessRequest?.status == "rejected"
    val requestStatusLabel = when (accessRequest?.status) {
        "rejected" -> "تم رفض طلب الانضمام — تواصل مع إدارة المشروع أو فعّل كود دعوة"
        "approved" -> "تمت الموافقة — جاري تحميل مساحة العمل..."
        else -> "طلبك قيد مراجعة مدير المشروع / المشرف العام"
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
                    .testTag("pending_theme_toggle_button")
            ) {
                Icon(
                    imageVector = if (brand.isDark) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                    contentDescription = "تبديل المظهر",
                    tint = scheme.primary
                )
            }

            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                VectorLetterALogo(size = 72.dp, animated = false)

                Text(
                    text = settings.appTitle,
                    style = MaterialTheme.typography.titleLarge,
                    color = brand.onHeroContainer,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "${userDisplayName.ifBlank { "مستخدم Google" }} • $userEmail",
                    style = MaterialTheme.typography.bodyMedium,
                    color = brand.warmAmber,
                    textAlign = TextAlign.Center
                )

                Card(
                    colors = CardDefaults.cardColors(containerColor = scheme.surface),
                    border = BorderStroke(1.dp, if (isRejected) scheme.error else brand.gold.copy(alpha = 0.6f)),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (isChecking) {
                                CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.HourglassTop,
                                    contentDescription = null,
                                    tint = if (isRejected) scheme.error else brand.gold
                                )
                            }
                            Text(
                                text = requestStatusLabel,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (isRejected) scheme.error else scheme.onSurface
                            )
                        }

                        if (!statusMessage.isNullOrBlank()) {
                            Surface(
                                color = scheme.error.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = statusMessage,
                                    color = scheme.error,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        Text("الدور المطلوب:", fontWeight = FontWeight.SemiBold, color = scheme.onSurface)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            listOf(
                                ProjectRole.OWNER_ENGINEER,
                                ProjectRole.CONSULTANT,
                                ProjectRole.SITE_ENG,
                                ProjectRole.SURVEYOR,
                                ProjectRole.CONTRACTOR,
                                ProjectRole.VIEWER
                            ).forEach { role ->
                                val selected = selectedRole == role
                                OutlinedButton(
                                    onClick = { selectedRole = role },
                                    border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) brand.gold else scheme.outline),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = if (selected) scheme.primaryContainer else scheme.surface,
                                        contentColor = if (selected) scheme.onPrimaryContainer else scheme.onSurface
                                    )
                                ) {
                                    Text(role.arabicLabel)
                                }
                            }
                        }

                        OutlinedTextField(
                            value = companyName,
                            onValueChange = { companyName = it },
                            label = {
                                Text(
                                    if (selectedRole == ProjectRole.CONTRACTOR) "اسم الشركة المقاولة (مطلوب للمقاول)"
                                    else "اسم الشركة / الجهة (اختياري)"
                                )
                            },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("pending_company_input")
                        )

                        Button(
                            onClick = { onSubmitOrUpdateRequest(selectedRole.key, companyName.trim()) },
                            enabled = !isChecking && (selectedRole != ProjectRole.CONTRACTOR || companyName.isNotBlank()),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("submit_access_request_button")
                        ) {
                            Text("إرسال / تحديث طلب الوصول")
                        }
                    }
                }

                Card(
                    colors = CardDefaults.cardColors(containerColor = scheme.surface),
                    border = BorderStroke(1.dp, scheme.outline),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("لديك كود دعوة؟", fontWeight = FontWeight.Bold, color = scheme.onSurface)
                        OutlinedTextField(
                            value = inviteCode,
                            onValueChange = { inviteCode = it.uppercase().trim() },
                            label = { Text("تفعيل كود دعوة") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("pending_invite_code_input")
                        )
                        if (lockoutRemainingSec > 0) {
                            Text(
                                text = "محاولات التفعيل موقوفة مؤقتاً. انتظر $lockoutRemainingSec ثانية.",
                                color = scheme.error,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                        Button(
                            onClick = {
                                lockoutRemainingSec = limiter.remainingLockoutSeconds()
                                if (lockoutRemainingSec == 0 && inviteCode.isNotBlank()) {
                                    onRedeemCode(inviteCode.trim())
                                }
                            },
                            enabled = !isChecking && inviteCode.isNotBlank() && lockoutRemainingSec == 0,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("pending_redeem_code_button")
                        ) {
                            Icon(Icons.Rounded.Key, contentDescription = null)
                            Spacer(Modifier.size(8.dp))
                            Text("تفعيل الكود الآن")
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onRefreshStatus,
                        enabled = !isChecking,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("refresh_membership_button")
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null)
                        Spacer(Modifier.size(6.dp))
                        Text("تحديث")
                    }
                    OutlinedButton(
                        onClick = onSignOut,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("pending_sign_out_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null)
                        Spacer(Modifier.size(6.dp))
                        Text("تسجيل الخروج")
                    }
                }
            }
        }
    }
}
