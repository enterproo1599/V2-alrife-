package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Terrain
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.domain.model.AssetRecord
import com.example.domain.model.AttachmentRecord
import com.example.domain.model.ChainageEngine
import com.example.domain.model.DigitPreference
import com.example.domain.model.DualStageHandoverEngine
import com.example.domain.model.InspectionRequestRecord
import com.example.domain.model.MapOverlayRecord
import com.example.domain.model.ProjectRole
import com.example.domain.model.RequestStatus
import com.example.domain.model.SurveyPointRecord
import com.example.domain.security.Permissions
import com.example.ui.theme.SiteProgressThemeTokens
import java.io.File

@Composable
fun AttachmentPreviewStrip(
    attachment: AttachmentRecord,
    onRetryUpload: ((AttachmentRecord) -> Unit)? = null
) {
    val scheme = MaterialTheme.colorScheme
    val brand = SiteProgressThemeTokens.colors
    val localFile = File(attachment.localPath)
    val model: Any? = when {
        localFile.exists() -> localFile
        !attachment.remoteUrl.isNullOrBlank() -> attachment.remoteUrl
        else -> null
    }

    Surface(
        color = if (attachment.uploaded) brand.gravel2Emerald.copy(alpha = 0.09f) else brand.gravel1Amber.copy(alpha = 0.10f),
        border = BorderStroke(1.dp, if (attachment.uploaded) brand.gravel2Emerald else brand.gravel1Amber),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (model != null) {
                AsyncImage(
                    model = model,
                    contentDescription = "صورة المعاينة المختومة",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(8.dp))
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = if (attachment.uploaded) "مرفق مرفوع سحابياً" else "غير مرفوعة (محفوظة محلياً)",
                    fontWeight = FontWeight.Bold,
                    color = if (attachment.uploaded) brand.gravel2Emerald else brand.gravel1Amber,
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = "SHA-256: ${attachment.sha256.take(12)}…",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (attachment.uploaded) {
                Icon(
                    imageVector = Icons.Rounded.CloudDone,
                    contentDescription = "مرفوعة",
                    tint = brand.gravel2Emerald
                )
            } else if (onRetryUpload != null) {
                IconButton(
                    onClick = { onRetryUpload(attachment) },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("retry_upload_${attachment.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CloudUpload,
                        contentDescription = "إعادة الرفع للسحابة",
                        tint = brand.gravel1Amber
                    )
                }
            }
        }
    }
}

@Composable
fun KmzPlacemarkSelectorRow(
    overlays: List<MapOverlayRecord>,
    selectedPlacemarkId: String?,
    onSelect: (String?) -> Unit
) {
    if (overlays.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("ربط بطبقة KMZ (اختياري)", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = selectedPlacemarkId == null,
                onClick = { onSelect(null) },
                label = { Text("تلقائي") }
            )
            overlays.take(20).forEach { ov ->
                FilterChip(
                    selected = selectedPlacemarkId == ov.placemarkId,
                    onClick = { onSelect(ov.placemarkId) },
                    label = { Text(ov.name.ifBlank { ov.placemarkId }, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                )
            }
        }
    }
}

@Composable
fun DualStageInspectionRequestCard(
    req: InspectionRequestRecord,
    linkedAsset: AssetRecord?,
    linkedOverlay: MapOverlayRecord?,
    linkedAttachments: List<AttachmentRecord>,
    surveyPoints: List<SurveyPointRecord>,
    crsEpsg: String,
    digitPref: DigitPreference,
    role: ProjectRole,
    actorEmail: String,
    onReviewVisual: (Boolean) -> Unit,
    onReviewElevation: (Boolean, Boolean) -> Unit,
    onRetryUpload: (AttachmentRecord) -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val brand = SiteProgressThemeTokens.colors
    val statusEnum = RequestStatus.fromKey(req.status)
    val sColor = when (statusEnum) {
        RequestStatus.ACCEPTED -> brand.gravel2Emerald
        RequestStatus.REJECTED -> brand.rejectedCrimson
        RequestStatus.NEEDS_FIX -> brand.gravel1Amber
        RequestStatus.PENDING -> brand.gold
    }

    val canReviewVisual = Permissions.canReviewVisual(role, actorEmail)
    val canReviewElevation = Permissions.canReviewElevation(role, actorEmail)
    val elevEval = if (Permissions.canViewSurveyPoints(role, actorEmail)) {
        DualStageHandoverEngine.evaluateElevationTolerance(
            request = req,
            asset = linkedAsset,
            surveyPoints = surveyPoints,
            crsEpsg = crsEpsg
        )
    } else null

    Card(
        colors = CardDefaults.cardColors(containerColor = scheme.surface),
        border = BorderStroke(1.dp, scheme.outline),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("request_card_${req.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "${req.assetCode} • ${req.companyName}",
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Surface(color = sColor.copy(alpha = 0.16f), shape = RoundedCornerShape(6.dp)) {
                    Text(
                        statusEnum.arabicLabel,
                        color = sColor,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Text(
                "البند: ${req.workItemKey} | من ${ChainageEngine.formatMetersToChainage(req.fromM, digitPref)} إلى ${ChainageEngine.formatMetersToChainage(req.toM, digitPref)}"
            )

            // Dual-Stage Status Badges
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                StageChip(
                    label = "البصري: ${DualStageHandoverEngine.stageLabelAr(req.visualStatus, isElevation = false)}",
                    stageStatus = req.visualStatus,
                    modifier = Modifier.weight(1f)
                )
                StageChip(
                    label = "المناسيب: ${DualStageHandoverEngine.stageLabelAr(req.elevationStatus, isElevation = true)}",
                    stageStatus = req.elevationStatus,
                    modifier = Modifier.weight(1f)
                )
            }

            if (!req.kmzPlacemarkId.isNullOrBlank()) {
                Surface(
                    color = brand.gold.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Rounded.Layers, contentDescription = null, modifier = Modifier.size(16.dp), tint = brand.gold)
                        Text(
                            "مرتبط بطبقة KMZ: ${linkedOverlay?.name ?: req.kmzPlacemarkId}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            if (!req.checklistJson.isNullOrBlank()) {
                Text("فحص: ${req.checklistJson}", style = MaterialTheme.typography.bodyMedium)
            }
            if (!req.notes.isNullOrBlank()) {
                Text("ملاحظات: ${req.notes}", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            }

            if (elevEval != null && elevEval.hasPoints) {
                val passColor = if (elevEval.withinTolerance == true) brand.gravel2Emerald else brand.rejectedCrimson
                Surface(
                    color = passColor.copy(alpha = 0.10f),
                    border = BorderStroke(1.dp, passColor.copy(alpha = 0.6f)),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.Terrain, contentDescription = null, tint = passColor, modifier = Modifier.size(18.dp))
                        Text(elevEval.summaryAr, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = passColor)
                    }
                }
            }

            linkedAttachments.forEach { att ->
                AttachmentPreviewStrip(attachment = att, onRetryUpload = onRetryUpload)
            }

            if (!req.photoSummary.isNullOrBlank() && linkedAttachments.isEmpty()) {
                Text("مرفق مصور: ${req.photoSummary}", style = MaterialTheme.typography.bodyMedium, color = brand.gravel2Emerald)
            }

            if (statusEnum != RequestStatus.ACCEPTED) {
                if (canReviewVisual) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { onReviewVisual(true) },
                            colors = ButtonDefaults.buttonColors(containerColor = brand.gravel2Emerald, contentColor = scheme.onTertiary),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("visual_approve_${req.id}")
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("اعتماد بصري", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = { onReviewVisual(false) },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("visual_reject_${req.id}")
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = null, tint = brand.rejectedCrimson)
                            Spacer(Modifier.width(4.dp))
                            Text("ملاحظة بصرية", color = brand.rejectedCrimson, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                if (canReviewElevation) {
                    val autoPass = elevEval?.withinTolerance ?: true
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { onReviewElevation(true, autoPass) },
                            colors = ButtonDefaults.buttonColors(containerColor = brand.subgradeBlue, contentColor = Color.White),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("elev_approve_${req.id}")
                        ) {
                            Icon(Icons.Rounded.Terrain, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("اعتماد مناسيب", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = { onReviewElevation(false, false) },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("elev_reject_${req.id}")
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = null, tint = brand.rejectedCrimson)
                            Spacer(Modifier.width(4.dp))
                            Text("رفض مناسيب", color = brand.rejectedCrimson, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StageChip(
    label: String,
    stageStatus: String,
    modifier: Modifier = Modifier
) {
    val brand = SiteProgressThemeTokens.colors
    val color = when (stageStatus.lowercase()) {
        "approved" -> brand.gravel2Emerald
        "rejected" -> brand.rejectedCrimson
        else -> brand.gravel1Amber
    }
    Surface(
        color = color.copy(alpha = 0.13f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.45f)),
        shape = RoundedCornerShape(8.dp),
        modifier = modifier
    ) {
        Text(
            text = label,
            color = color,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
        )
    }
}
