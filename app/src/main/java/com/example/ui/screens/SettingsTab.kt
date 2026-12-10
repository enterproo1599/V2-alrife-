package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.remote.AppCheckDiagnostics
import com.example.domain.model.AppLanguage
import com.example.domain.model.DigitPreference
import com.example.domain.model.ProjectRole
import com.example.domain.security.Permissions
import com.example.ui.theme.SiteProgressThemeTokens
import com.example.ui.theme.ThemeMode
import com.example.ui.viewmodel.MainUiState
import com.example.ui.viewmodel.MainViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsTab(
    state: MainUiState,
    viewModel: MainViewModel,
    onSignOut: () -> Unit,
    onLinkGoogle: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val s = state.settings
    val scheme = MaterialTheme.colorScheme
    val brand = SiteProgressThemeTokens.colors

    val canAdminSettings = Permissions.canManageAdminSettings(state.currentRole, viewModel.actorEmail)
    val canManageAccess = Permissions.canManageAccessAndInvites(state.currentRole, viewModel.actorEmail)
    val isContractor = Permissions.isContractorScoped(state.currentRole, viewModel.actorEmail)

    var appTitle by remember(s.appTitle) { mutableStateOf(s.appTitle) }
    var officeName by remember(s.officeName) { mutableStateOf(s.officeName) }
    var clientName by remember(s.clientName) { mutableStateOf(s.clientName) }
    var engineerCredit by remember(s.engineerCredit) { mutableStateOf(s.engineerCredit) }
    var contactPhone by remember(s.contactPhone) { mutableStateOf(s.contactPhone) }

    var geminiApiKey by remember(s.customGeminiApiKey) { mutableStateOf(s.customGeminiApiKey) }
    var useCustomApiKey by remember(s.useCustomApiKey) { mutableStateOf(s.useCustomApiKey) }
    var showApiKey by remember { mutableStateOf(false) }

    var webhookUrl by remember(s.webhookUrl) { mutableStateOf(s.webhookUrl) }
    var redeemCode by remember { mutableStateOf("") }
    var inviteLabel by remember { mutableStateOf("") }
    var inviteCompanyName by remember { mutableStateOf("") }
    var selectedInviteRole by remember { mutableStateOf(ProjectRole.SITE_ENG) }
    var pairedDevices by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var pdfNote by remember { mutableStateOf("") }

    val btPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        pairedDevices = viewModel.listBluetoothDevices()
    }

    fun copyToClipboard(label: String, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 860.dp)
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                SectionCard(title = "حساب المزامنة السحابية والصلاحية") {
                    Text(
                        text = "متصل بحساب Google: ${viewModel.actorDisplayName} (${viewModel.actorEmail})",
                        fontWeight = FontWeight.Bold,
                        color = brand.gravel2Emerald
                    )
                    val roleTag = buildString {
                        append("الصلاحية: ${state.currentRole.arabicLabel}")
                        if (state.isSuperAdmin) append(" (مشرف عام)")
                        val coLabel = Permissions.resolveScopedCompanyName(state.companies, state.scopedCompanyId)
                        if (isContractor && !coLabel.isNullOrBlank()) append(" • الشركة: $coLabel")
                    }
                    Surface(
                        color = scheme.primaryContainer,
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = roleTag,
                            color = scheme.onPrimaryContainer,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                    if (viewModel.cloudUid == null) {
                        Button(
                            onClick = onLinkGoogle,
                            colors = ButtonDefaults.buttonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary),
                            modifier = Modifier.fillMaxWidth().testTag("settings_link_google_button")
                        ) { Text("تسجيل / ربط حساب Google للمزامنة") }
                    }
                    OutlinedButton(onClick = onSignOut, modifier = Modifier.fillMaxWidth().testTag("sign_out_button")) {
                        Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("تبديل الحساب / تسجيل الخروج")
                    }
                }
            }

            if (canManageAccess && state.pendingAccessRequests.isNotEmpty()) {
                item {
                    SectionCard(title = "طلبات الوصول المعلقة (${state.pendingAccessRequests.size})") {
                        val targetProject = state.activeProject
                        if (targetProject == null) {
                            Text("أنشئ أو اختر مشروعاً لاعتماد الطلبات عليه.", color = scheme.error)
                        } else {
                            state.pendingAccessRequests.forEach { req ->
                                var assignedRole by remember(req.userId) {
                                    mutableStateOf(ProjectRole.fromKey(req.requestedRole))
                                }
                                var assignedCompany by remember(req.userId) {
                                    mutableStateOf(req.requestedCompanyName)
                                }
                                Surface(
                                    color = scheme.surfaceVariant,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text("${req.displayName} (${req.email})", fontWeight = FontWeight.Bold)
                                        Text(
                                            "الدور المطلوب: ${ProjectRole.fromKey(req.requestedRole).arabicLabel}" +
                                                if (req.requestedCompanyName.isNotBlank()) " • الشركة: ${req.requestedCompanyName}" else "",
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            listOf(
                                                ProjectRole.OWNER_ENGINEER,
                                                ProjectRole.CONSULTANT,
                                                ProjectRole.SITE_ENG,
                                                ProjectRole.SURVEYOR,
                                                ProjectRole.CONTRACTOR,
                                                ProjectRole.VIEWER
                                            ).forEach { r ->
                                                val chosen = assignedRole == r
                                                OutlinedButton(
                                                    onClick = { assignedRole = r },
                                                    border = BorderStroke(if (chosen) 2.dp else 1.dp, if (chosen) brand.gold else scheme.outline)
                                                ) { Text(r.arabicLabel) }
                                            }
                                        }
                                        if (assignedRole == ProjectRole.CONTRACTOR) {
                                            OutlinedTextField(
                                                value = assignedCompany,
                                                onValueChange = { assignedCompany = it },
                                                label = { Text("اسم الشركة المعزولة للمقاول") },
                                                singleLine = true,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                            Button(
                                                onClick = {
                                                    val scopeId = if (assignedRole == ProjectRole.CONTRACTOR && assignedCompany.isNotBlank()) {
                                                        state.companies.firstOrNull {
                                                            it.canonicalName.equals(assignedCompany.trim(), ignoreCase = true)
                                                        }?.id ?: Permissions.companyIdForName(assignedCompany)
                                                    } else null
                                                    viewModel.approveAccessRequest(req, targetProject.id, assignedRole, scopeId)
                                                },
                                                enabled = assignedRole != ProjectRole.CONTRACTOR || assignedCompany.isNotBlank(),
                                                modifier = Modifier.weight(1f).testTag("approve_access_${req.userId}")
                                            ) {
                                                Icon(Icons.Rounded.Check, contentDescription = null)
                                                Spacer(Modifier.width(4.dp))
                                                Text("موافقة (${targetProject.name})")
                                            }
                                            OutlinedButton(
                                                onClick = { viewModel.rejectAccessRequest(req.userId) },
                                                modifier = Modifier.weight(1f).testTag("reject_access_${req.userId}")
                                            ) {
                                                Icon(Icons.Rounded.Close, contentDescription = null)
                                                Spacer(Modifier.width(4.dp))
                                                Text("رفض")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                SectionCard(title = "المظهر والإضاءة الميدانية (ThemeMode)") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth().testTag("theme_mode_selector")
                    ) {
                        ThemeMode.entries.forEach { mode ->
                            val active = s.themeMode == mode
                            OutlinedButton(
                                onClick = { viewModel.setThemeMode(mode) },
                                border = BorderStroke(if (active) 2.dp else 1.dp, if (active) brand.gold else scheme.outline),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = if (active) scheme.primaryContainer else scheme.surface,
                                    contentColor = if (active) scheme.onPrimaryContainer else scheme.onSurface
                                ),
                                modifier = Modifier.testTag("theme_mode_${mode.key}")
                            ) {
                                Text(mode.arabicLabel, fontWeight = if (active) FontWeight.Bold else FontWeight.Normal)
                            }
                        }
                    }
                }
            }

            item {
                SectionCard(title = "اللغة والأرقام") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { viewModel.setLanguage(AppLanguage.AR) },
                            border = BorderStroke(1.dp, if (s.language == AppLanguage.AR) brand.gold else scheme.outline),
                            modifier = Modifier.weight(1f)
                        ) { Text("العربية RTL") }
                        OutlinedButton(
                            onClick = { viewModel.setLanguage(AppLanguage.EN) },
                            border = BorderStroke(1.dp, if (s.language == AppLanguage.EN) brand.gold else scheme.outline),
                            modifier = Modifier.weight(1f)
                        ) { Text("English") }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { viewModel.setDigitPreference(DigitPreference.WESTERN) },
                            border = BorderStroke(1.dp, if (s.digitPreference == DigitPreference.WESTERN) brand.gold else scheme.outline),
                            modifier = Modifier.weight(1f)
                        ) { Text("أرقام 123") }
                        OutlinedButton(
                            onClick = { viewModel.setDigitPreference(DigitPreference.ARABIC_INDIC) },
                            border = BorderStroke(1.dp, if (s.digitPreference == DigitPreference.ARABIC_INDIC) brand.gold else scheme.outline),
                            modifier = Modifier.weight(1f)
                        ) { Text("أرقام ١٢٣") }
                    }
                }
            }

            if (canAdminSettings) {
                item {
                    SectionCard(title = "الذكاء الاصطناعي ومفتاح Gemini API") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("تفعيل مفتاح API مخصص", fontWeight = FontWeight.Bold)
                                Text("يعمل الذكاء السحابي مجاناً تلقائياً، أو يمكنك إضافة مفتاحك هنا:")
                            }
                            Switch(
                                checked = useCustomApiKey,
                                onCheckedChange = { useCustomApiKey = it }
                            )
                        }
                        OutlinedTextField(
                            value = geminiApiKey,
                            onValueChange = { geminiApiKey = it },
                            label = { Text("مفتاح Google Gemini API Key (اختياري)") },
                            visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                TextButton(onClick = { showApiKey = !showApiKey }) {
                                    Text(if (showApiKey) "إخفاء" else "إظهار")
                                }
                            },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("settings_gemini_key_input")
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = { viewModel.setCustomGeminiKey(geminiApiKey, useCustomApiKey) },
                                modifier = Modifier.weight(1f).testTag("save_gemini_key_button")
                            ) { Text("حفظ إعداد AI") }
                            OutlinedButton(
                                onClick = { viewModel.askAi("اختبر الاتصال ولخص حالة المشروع الحالي") },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("اختبار")
                            }
                        }
                    }
                }

                item {
                    SectionCard(title = "موقعك المتصل (لوحة ويب حية / بلوج)") {
                        Text(
                            "انسخ كود HTML المتكامل وضعه في أي صفحة بلوجر أو استضافة وسيتصل فوراً بنفس قاعدة بيانات التطبيق:",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = {
                                    val html = viewModel.buildLivePortalHtml(context)
                                    copyToClipboard("SiteProgressPortalHTML", html)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary),
                                modifier = Modifier.weight(1f).testTag("copy_web_html_button")
                            ) {
                                Icon(Icons.Rounded.Code, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("نسخ كود الموقع", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        val uri = viewModel.exportLivePortalHtmlUri(context)
                                        val share = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/html"
                                            putExtra(Intent.EXTRA_STREAM, uri)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(Intent.createChooser(share, "مشاركة ملف الموقع"))
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("تصدير HTML", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        OutlinedTextField(
                            value = webhookUrl,
                            onValueChange = { webhookUrl = it },
                            label = { Text("رابط Webhook إضافي للموقع (اختياري https://...)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedButton(
                            onClick = { viewModel.setWebhookUrl(webhookUrl) },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("حفظ رابط Webhook") }
                    }
                }
            }

            if (canManageAccess) {
                item {
                    SectionCard(title = "أكواد دخول الفريق لكل الصلاحيات") {
                        Text("ولّد أكواد دخول خاصة بمهندس المالك أو الاستشاري أو الموقع أو المساحة أو المقاول:")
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
                                ProjectRole.CONTRACTOR
                            ).forEach { r ->
                                OutlinedButton(
                                    onClick = { selectedInviteRole = r },
                                    border = BorderStroke(1.dp, if (selectedInviteRole == r) brand.gold else scheme.outline)
                                ) { Text(r.arabicLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            }
                        }
                        OutlinedTextField(
                            value = inviteLabel,
                            onValueChange = { inviteLabel = it },
                            label = { Text("وصف الكود (مثال: كود م. كريم)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (selectedInviteRole == ProjectRole.CONTRACTOR) {
                            OutlinedTextField(
                                value = inviteCompanyName,
                                onValueChange = { inviteCompanyName = it },
                                label = { Text("اسم الشركة المقاولة (إلزامي لعزل بيانات المقاول)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            if (state.companies.isNotEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    state.companies.forEach { co ->
                                        OutlinedButton(onClick = { inviteCompanyName = co.canonicalName }) {
                                            Text(co.canonicalName)
                                        }
                                    }
                                }
                            }
                        }
                        Button(
                            onClick = {
                                val scopedId = if (selectedInviteRole == ProjectRole.CONTRACTOR && inviteCompanyName.isNotBlank()) {
                                    state.companies.firstOrNull {
                                        it.canonicalName.equals(inviteCompanyName.trim(), ignoreCase = true)
                                    }?.id ?: Permissions.companyIdForName(inviteCompanyName)
                                } else null
                                viewModel.generateInviteCode(selectedInviteRole, inviteLabel, scopedId)
                            },
                            enabled = selectedInviteRole != ProjectRole.CONTRACTOR || inviteCompanyName.isNotBlank(),
                            modifier = Modifier.fillMaxWidth().testTag("generate_invite_code_button")
                        ) {
                            Icon(Icons.Rounded.Key, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("توليد كود جديد")
                        }

                        state.inviteCodes.forEach { inv ->
                            Surface(
                                color = scheme.surfaceVariant,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("${inv.id} — ${ProjectRole.fromKey(inv.role).arabicLabel}", fontWeight = FontWeight.Bold)
                                        Text("${inv.projectName} • ${inv.label}", style = MaterialTheme.typography.bodyMedium)
                                    }
                                    OutlinedButton(onClick = { copyToClipboard("InviteCode", inv.id) }) {
                                        Icon(Icons.Rounded.ContentCopy, contentDescription = "نسخ الكود")
                                    }
                                }
                            }
                        }

                        OutlinedTextField(
                            value = redeemCode,
                            onValueChange = { redeemCode = it.uppercase() },
                            label = { Text("تفعيل كود دعوة سحابي للانضمام لمشروع") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedButton(
                            onClick = { viewModel.redeemCloudInviteCode(redeemCode) },
                            enabled = redeemCode.isNotBlank(),
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("انضمام بالكود") }
                    }
                }
            } else {
                item {
                    SectionCard(title = "الانضمام لمشروع بكود دعوة") {
                        OutlinedTextField(
                            value = redeemCode,
                            onValueChange = { redeemCode = it.uppercase() },
                            label = { Text("أدخل كود الدعوة") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedButton(
                            onClick = { viewModel.redeemCloudInviteCode(redeemCode) },
                            enabled = redeemCode.isNotBlank(),
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("انضمام بالكود") }
                    }
                }
            }

            if (canAdminSettings) {
                item {
                    SectionCard(title = "تخصيص الهوية وإعدادات المكتب") {
                        OutlinedTextField(value = appTitle, onValueChange = { appTitle = it }, label = { Text("اسم التطبيق") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = officeName, onValueChange = { officeName = it }, label = { Text("اسم المكتب الاستشاري") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = clientName, onValueChange = { clientName = it }, label = { Text("اسم العميل / الجهة") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = engineerCredit, onValueChange = { engineerCredit = it }, label = { Text("اسم المهندس المنفذ") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = contactPhone, onValueChange = { contactPhone = it }, label = { Text("رقم التواصل") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Button(
                            onClick = { viewModel.saveBranding(appTitle, officeName, clientName, engineerCredit, contactPhone) },
                            modifier = Modifier.fillMaxWidth().testTag("save_branding_button")
                        ) { Text("حفظ الهوية الهندسية") }
                    }
                }

                item {
                    SectionCard(title = "تشخيص النظام و App Check") {
                        Text("مزود الحماية: ${AppCheckDiagnostics.providerName}", style = MaterialTheme.typography.bodyMedium)
                        Text("الحالة: ${AppCheckDiagnostics.statusNote}", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "قاعدة Firestore: ${AppCheckDiagnostics.firestoreDatabaseId.ifBlank { "غير محددة" }}",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            "طابور المزامنة: ${state.syncStatus.pendingOps} معلق • ${state.syncStatus.blockedOps} محظور",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (state.syncStatus.blockedOps > 0) scheme.error else scheme.onSurface
                        )
                        state.syncStatus.lastError?.takeIf { it.isNotBlank() }?.let { err ->
                            Text("آخر خطأ: $err", style = MaterialTheme.typography.bodySmall, color = scheme.error)
                        }
                        if (state.syncStatus.blockedOps > 0) {
                            OutlinedButton(
                                onClick = { viewModel.retryBlockedSyncOps() },
                                modifier = Modifier.fillMaxWidth().testTag("retry_blocked_sync_button")
                            ) {
                                Text("إعادة محاولة العمليات المحظورة (${state.syncStatus.blockedOps})")
                            }
                        }
                    }
                }
            }

            item {
                SectionCard(title = "التقارير PDF وجهاز المساحة GNSS NMEA") {
                    OutlinedTextField(
                        value = pdfNote,
                        onValueChange = { pdfNote = it },
                        label = { Text("ملاحظة مخصصة في أسفل تقرير PDF") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            scope.launch {
                                val uri = viewModel.exportPdfUri(context, pdfNote)
                                if (uri != null) {
                                    val share = Intent(Intent.ACTION_SEND).apply {
                                        type = "application/pdf"
                                        putExtra(Intent.EXTRA_STREAM, uri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(share, "تقرير الموقف التنفيذي PDF"))
                                }
                            }
                        },
                        enabled = state.activeProject != null,
                        colors = ButtonDefaults.buttonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary),
                        modifier = Modifier.fillMaxWidth().testTag("export_pdf_button")
                    ) {
                        Icon(Icons.Rounded.PictureAsPdf, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("توليد تقرير PDF أفقى A4 ومشاركته")
                    }

                    if (!isContractor) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("وضع محاكاة المعايرة GNSS (للاختبار المكتبي)", modifier = Modifier.weight(1f))
                            Switch(
                                checked = state.gnssFix.isSimulationMode,
                                onCheckedChange = { viewModel.toggleGnssSimulation(it) }
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    btPermLauncher.launch(
                                        arrayOf(
                                            Manifest.permission.BLUETOOTH_CONNECT,
                                            Manifest.permission.BLUETOOTH_SCAN
                                        )
                                    )
                                } else {
                                    pairedDevices = viewModel.listBluetoothDevices()
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Bluetooth, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("البحث عن أجهزة GNSS NMEA المقترنة بالبلوتوث")
                        }

                        pairedDevices.forEach { (name, mac) ->
                            OutlinedButton(onClick = { viewModel.connectGnssDevice(mac) }, modifier = Modifier.fillMaxWidth()) {
                                Text("اتصال بـ $name ($mac)")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Card(
        colors = CardDefaults.cardColors(containerColor = scheme.surface),
        border = BorderStroke(1.dp, scheme.outline),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = scheme.onSurface)
            content()
        }
    }
}
