package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddTask
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.domain.model.AttachmentRecord
import com.example.domain.model.BarcodeScanParser
import com.example.domain.model.ChainageEngine
import com.example.domain.security.Permissions
import com.example.ui.components.AttachmentPreviewStrip
import com.example.ui.components.DualStageInspectionRequestCard
import com.example.ui.components.FieldCameraScannerDialog
import com.example.ui.components.FieldCaptureMode
import com.example.ui.components.KmzPlacemarkSelectorRow
import com.example.ui.viewmodel.MainUiState
import com.example.ui.viewmodel.MainViewModel

@Composable
fun RequestsAndCameraTab(
    state: MainUiState,
    viewModel: MainViewModel,
    onCreateProject: () -> Unit
) {
    val context = LocalContext.current
    val digitPref = state.settings.digitPreference
    val scheme = MaterialTheme.colorScheme

    var showCreateRequestDialog by remember { mutableStateOf(false) }
    var activeCaptureMode by remember { mutableStateOf<FieldCaptureMode?>(null) }
    var pendingCaptureMode by remember { mutableStateOf<FieldCaptureMode?>(null) }
    var draftAttachment by remember { mutableStateOf<AttachmentRecord?>(null) }

    // Pre-fill states (populated either manually or from Barcode / QR scan)
    var draftRoad by remember(state.assets) { mutableStateOf(state.assets.firstOrNull()?.code ?: "SR1") }
    var draftCompany by remember(state.companies) { mutableStateOf(state.companies.firstOrNull()?.canonicalName ?: "") }
    var draftWorkItem by remember(state.workItems) { mutableStateOf(state.workItems.firstOrNull()?.key ?: "form") }
    var draftFromCh by remember { mutableStateOf("0+000") }
    var draftToCh by remember { mutableStateOf("0+400") }
    var draftNotes by remember { mutableStateOf("") }
    var draftPlacemarkId by remember { mutableStateOf<String?>(null) }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            activeCaptureMode = pendingCaptureMode
        } else {
            viewModel.showToast("يرجى منح صلاحية الكاميرا لمسح الباركود أو التقاط الصور المختومة")
        }
        pendingCaptureMode = null
    }

    fun launchCameraWithPermission(mode: FieldCaptureMode) {
        if (state.activeProject == null) {
            onCreateProject()
            return
        }
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            activeCaptureMode = mode
        } else {
            pendingCaptureMode = mode
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.processAndAttachSitePhoto(
                context = context,
                sourceUri = uri,
                parentType = "request",
                parentId = "draft",
                assetCode = draftRoad
            ) { saved ->
                draftAttachment = saved
            }
        }
    }

    val canSubmit = Permissions.canSubmitRequest(state.currentRole, viewModel.actorEmail)

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 860.dp)
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = scheme.surface),
                    border = BorderStroke(1.dp, scheme.outline),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "الاستلام على مرحلتين، مسح الباركود، والتصوير المختوم",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = {
                                    if (state.activeProject == null) onCreateProject()
                                    else showCreateRequestDialog = true
                                },
                                enabled = canSubmit,
                                colors = ButtonDefaults.buttonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("new_request_button")
                            ) {
                                Icon(Icons.Rounded.AddTask, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("طلب استلام", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(
                                onClick = { launchCameraWithPermission(FieldCaptureMode.BARCODE) },
                                enabled = canSubmit,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("scan_barcode_button")
                            ) {
                                Icon(Icons.Rounded.QrCodeScanner, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("مسح كود", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = { launchCameraWithPermission(FieldCaptureMode.PHOTO) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("field_camera_button")
                            ) {
                                Icon(Icons.Rounded.CameraAlt, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("كاميرا مختومة", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(
                                onClick = {
                                    if (state.activeProject == null) onCreateProject()
                                    else photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("pick_gallery_photo_button")
                            ) {
                                Icon(Icons.Rounded.PhotoLibrary, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("من المعرض", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }

                        draftAttachment?.let { att ->
                            AttachmentPreviewStrip(
                                attachment = att,
                                onRetryUpload = { viewModel.retryAttachmentUpload(it) }
                            )
                        }
                    }
                }
            }

            item {
                Text("سجل الطلبات (${state.requests.size})", style = MaterialTheme.typography.titleLarge)
            }

            if (state.requests.isEmpty()) {
                item {
                    Surface(
                        color = scheme.surfaceVariant,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            "لا توجد طلبات استلام حالياً. قدّم طلباً أو امسح باركود القطاع ليتم اعتماده على مرحلتين (معاينة بصرية + مراجعة مناسيب).",
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(state.requests, key = { it.id }) { req ->
                    val normCode = ChainageEngine.normalizeRoadCode(req.assetCode)
                    val linkedAsset = state.assets.firstOrNull { ChainageEngine.normalizeRoadCode(it.code) == normCode }
                    val linkedOverlay = req.kmzPlacemarkId?.let { pmId ->
                        state.mapOverlays.firstOrNull { it.placemarkId.equals(pmId, ignoreCase = true) }
                    }
                    val linkedAttachments = state.attachments.filter {
                        it.parentType == "request" && it.parentId == req.id
                    }

                    DualStageInspectionRequestCard(
                        req = req,
                        linkedAsset = linkedAsset,
                        linkedOverlay = linkedOverlay,
                        linkedAttachments = linkedAttachments,
                        surveyPoints = state.surveyPoints,
                        crsEpsg = state.activeProject?.crsEpsg ?: "EPSG:32636",
                        digitPref = digitPref,
                        role = state.currentRole,
                        actorEmail = viewModel.actorEmail,
                        onReviewVisual = { approved -> viewModel.reviewRequestVisual(req, approved) },
                        onReviewElevation = { approved, pass -> viewModel.reviewRequestElevation(req, approved, pass) },
                        onRetryUpload = { att -> viewModel.retryAttachmentUpload(att) }
                    )
                }
            }
        }
    }

    activeCaptureMode?.let { mode ->
        FieldCameraScannerDialog(
            mode = mode,
            onDismiss = { activeCaptureMode = null },
            onBarcodeScanned = { raw ->
                activeCaptureMode = null
                val parsed = BarcodeScanParser.parse(raw, state.mapOverlays, state.assets)
                parsed.assetCode?.takeIf { it.isNotBlank() }?.let { draftRoad = it }
                parsed.companyName?.takeIf { it.isNotBlank() }?.let { draftCompany = it }
                parsed.workItemKey?.takeIf { it.isNotBlank() }?.let { draftWorkItem = it }
                parsed.fromStation?.takeIf { it.isNotBlank() }?.let { draftFromCh = it }
                parsed.toStation?.takeIf { it.isNotBlank() }?.let { draftToCh = it }
                parsed.placemarkId?.takeIf { it.isNotBlank() }?.let { draftPlacemarkId = it }
                viewModel.showToast("تمت قراءة الكود: ${parsed.assetCode ?: parsed.raw.take(24)}")
                showCreateRequestDialog = true
            },
            onPhotoCaptured = { capturedFile ->
                activeCaptureMode = null
                viewModel.processAndAttachSitePhoto(
                    context = context,
                    sourceFile = capturedFile,
                    parentType = "request",
                    parentId = "draft",
                    assetCode = draftRoad
                ) { saved ->
                    draftAttachment = saved
                }
            },
            onError = { errMsg ->
                viewModel.showToast(errMsg)
            }
        )
    }

    if (showCreateRequestDialog) {
        var chkCompaction by remember { mutableStateOf(true) }
        var chkLevel by remember { mutableStateOf(true) }
        var chkWidth by remember { mutableStateOf(true) }

        AlertDialog(
            onDismissRequest = { showCreateRequestDialog = false },
            title = { Text("تقديم طلب فحص واستلام", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                    OutlinedTextField(value = draftRoad, onValueChange = { draftRoad = it }, label = { Text("الطريق / الأصل") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = draftCompany, onValueChange = { draftCompany = it }, label = { Text("الشركة") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = draftWorkItem, onValueChange = { draftWorkItem = it }, label = { Text("البند") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = draftFromCh, onValueChange = { draftFromCh = it }, label = { Text("من") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = draftToCh, onValueChange = { draftToCh = it }, label = { Text("إلى") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    KmzPlacemarkSelectorRow(
                        overlays = state.mapOverlays,
                        selectedPlacemarkId = draftPlacemarkId,
                        onSelect = { draftPlacemarkId = it }
                    )
                    draftAttachment?.let { att ->
                        AttachmentPreviewStrip(attachment = att)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = chkCompaction, onCheckedChange = { chkCompaction = it })
                        Text("اجتياز الدمك / القرص الدوار")
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = chkLevel, onCheckedChange = { chkLevel = it })
                        Text("مراجعة المناسيب والميول")
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = chkWidth, onCheckedChange = { chkWidth = it })
                        Text("مراجعة العرض التصميمي")
                    }
                    OutlinedTextField(value = draftNotes, onValueChange = { draftNotes = it }, label = { Text("ملاحظات") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val checks = buildList {
                            if (chkCompaction) add("دمك")
                            if (chkLevel) add("مناسيب")
                            if (chkWidth) add("عرض")
                        }.joinToString(" + ")
                        viewModel.submitInspectionRequest(
                            assetCode = draftRoad,
                            companyName = draftCompany,
                            workItemKey = draftWorkItem,
                            fromStr = draftFromCh,
                            toStr = draftToCh,
                            notes = draftNotes,
                            checklistSummary = checks,
                            photoSummary = draftAttachment?.let { "EXIF GPS • SHA256:${it.sha256.take(8)}" },
                            kmzPlacemarkId = draftPlacemarkId,
                            attachment = draftAttachment
                        )
                        draftAttachment = null
                        draftNotes = ""
                        showCreateRequestDialog = false
                    },
                    modifier = Modifier.testTag("submit_request_confirm_button")
                ) { Text("إرسال الطلب") }
            },
            dismissButton = { TextButton(onClick = { showCreateRequestDialog = false }) { Text("إلغاء") } }
        )
    }
}
