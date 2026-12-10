package com.example.ui.screens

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
import androidx.compose.material.icons.automirrored.rounded.CallSplit
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Merge
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.example.domain.model.ChainageEngine
import com.example.domain.model.DualStageHandoverEngine
import com.example.domain.model.SectionStatus
import com.example.ui.components.KmzPlacemarkSelectorRow
import com.example.ui.theme.SiteProgressThemeTokens
import com.example.ui.viewmodel.MainUiState
import com.example.ui.viewmodel.MainViewModel
import com.example.ui.viewmodel.OverlapResolutionMode
import java.util.Locale

@Composable
fun AssetsAndSectionsTab(
    state: MainUiState,
    viewModel: MainViewModel,
    onOpenFilePicker: () -> Unit,
    onCreateProject: () -> Unit
) {
    val context = LocalContext.current
    val digitPref = state.settings.digitPreference
    val scheme = MaterialTheme.colorScheme
    val brand = SiteProgressThemeTokens.colors
    var showAddSectionDialog by remember { mutableStateOf(false) }
    var showWhatsAppPasteDialog by remember { mutableStateOf(false) }
    var showAddPointDialog by remember { mutableStateOf(false) }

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
                        Text("إدخال ذكي للقطاعات والأصول", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = {
                                    if (state.activeProject == null) onCreateProject() else showAddSectionDialog = true
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("add_section_button")
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("قطاع جديد", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(
                                onClick = { showWhatsAppPasteDialog = true },
                                modifier = Modifier.weight(1f).height(48.dp).testTag("paste_whatsapp_button")
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.Chat, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("لصق واتساب", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = onOpenFilePicker,
                                modifier = Modifier.weight(1f).height(48.dp).testTag("import_smart_file_button")
                            ) {
                                Icon(Icons.Rounded.FolderOpen, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("استيراد KMZ / DXF / TXT", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(
                                onClick = {
                                    if (state.activeProject == null) onCreateProject() else showAddPointDialog = true
                                },
                                modifier = Modifier.weight(1f).height(48.dp).testTag("add_survey_point_button")
                            ) {
                                Icon(Icons.Rounded.Place, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("نقطة مساحة", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }

            if (state.overlaps.isNotEmpty()) {
                item {
                    Text(
                        "تداخلات تحتاج قرار مهندس (${state.overlaps.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = brand.rejectedCrimson,
                        fontWeight = FontWeight.Bold
                    )
                }
                items(state.overlaps.take(8)) { conflict ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = brand.rejectedCrimson.copy(alpha = 0.08f)),
                        border = BorderStroke(1.dp, brand.rejectedCrimson),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                "${conflict.assetCode} | ${conflict.companyName} | ${conflict.workItemKey} (تداخل ${ChainageEngine.formatDigits(conflict.overlapMeters.toString(), digitPref)} م)",
                                fontWeight = FontWeight.Bold,
                                color = brand.rejectedCrimson
                            )
                            Text(
                                "أ: ${ChainageEngine.formatMetersToChainage(conflict.sectionA.fromM, digitPref)}→${ChainageEngine.formatMetersToChainage(conflict.sectionA.toM, digitPref)}   " +
                                    "ب: ${ChainageEngine.formatMetersToChainage(conflict.sectionB.fromM, digitPref)}→${ChainageEngine.formatMetersToChainage(conflict.sectionB.toM, digitPref)}"
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(onClick = { viewModel.resolveOverlap(conflict, OverlapResolutionMode.MERGE) }, modifier = Modifier.weight(1f)) {
                                    Icon(Icons.Rounded.Merge, contentDescription = null)
                                    Text("دمج")
                                }
                                OutlinedButton(onClick = { viewModel.resolveOverlap(conflict, OverlapResolutionMode.KEEP_NEWER) }, modifier = Modifier.weight(1f)) {
                                    Text("إبقاء ب")
                                }
                                OutlinedButton(onClick = { viewModel.resolveOverlap(conflict, OverlapResolutionMode.SPLIT) }, modifier = Modifier.weight(1f)) {
                                    Icon(Icons.AutoMirrored.Rounded.CallSplit, contentDescription = null)
                                    Text("تقسيم")
                                }
                            }
                        }
                    }
                }
            }

            item {
                Text("القطاعات المستلمة (${state.sections.size})", style = MaterialTheme.typography.titleLarge)
            }

            if (state.sections.isEmpty()) {
                item {
                    Surface(
                        color = scheme.surfaceVariant,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            "لا توجد قطاعات مسجلة بعد في هذا المشروع. استخدم زر (قطاع جديد) أو (لصق واتساب) أو استورد ملف.",
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(state.sections.take(80), key = { it.id }) { sec ->
                    val badgeColor = when (sec.workItemKey) {
                        "form" -> brand.subgradeBlue
                        "g1" -> brand.gravel1Amber
                        "g2" -> brand.gravel2Emerald
                        else -> brand.gold
                    }
                    val linkedOverlay = sec.kmzPlacemarkId?.let { pmId ->
                        state.mapOverlays.firstOrNull { it.placemarkId.equals(pmId, ignoreCase = true) }
                    } ?: DualStageHandoverEngine.findMatchingOverlay(sec.assetCode, state.mapOverlays)

                    Card(
                        colors = CardDefaults.cardColors(containerColor = scheme.surface),
                        border = BorderStroke(1.dp, scheme.outline),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Surface(color = badgeColor.copy(alpha = 0.16f), shape = RoundedCornerShape(6.dp)) {
                                        Text(sec.workItemKey.uppercase(), color = badgeColor, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                    }
                                    Text("${sec.assetCode} • ${sec.companyName}", fontWeight = FontWeight.Bold)
                                }
                                Text(
                                    "من ${ChainageEngine.formatMetersToChainage(sec.fromM, digitPref)} إلى ${ChainageEngine.formatMetersToChainage(sec.toM, digitPref)} (${ChainageEngine.formatDigits((sec.toM - sec.fromM).toString(), digitPref)} م) • ${SectionStatus.fromKey(sec.status).arabicLabel}",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                if (linkedOverlay != null || !sec.kmzPlacemarkId.isNullOrBlank()) {
                                    Text(
                                        "مرتبط بـ KMZ: ${linkedOverlay?.name ?: sec.kmzPlacemarkId}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = brand.gold,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                if (!sec.note.isNullOrBlank()) {
                                    Text("ملاحظة: ${sec.note}", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                                }
                            }
                            IconButton(onClick = { viewModel.deleteSection(sec) }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "حذف", tint = brand.rejectedCrimson)
                            }
                        }
                    }
                }
            }

            if (state.surveyPoints.isNotEmpty()) {
                item {
                    Text("نقاط المساحة CAD-Lite (${state.surveyPoints.size})", style = MaterialTheme.typography.titleLarge)
                }
                items(state.surveyPoints.take(30), key = { it.id }) { pt ->
                    Surface(
                        color = scheme.surface,
                        border = BorderStroke(1.dp, scheme.outline),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("${pt.pointNo} (${pt.code ?: "N/A"})", fontWeight = FontWeight.Bold)
                            Text("E=${"%.2f".format(Locale.US, pt.eastX)}  N=${"%.2f".format(Locale.US, pt.northY)}  Z=${"%.2f".format(Locale.US, pt.elevZ)}")
                        }
                    }
                }
            }
        }
    }

    if (showAddSectionDialog) {
        var road by remember { mutableStateOf(state.assets.firstOrNull()?.code ?: "SR1") }
        var company by remember { mutableStateOf(state.companies.firstOrNull()?.canonicalName ?: "") }
        var workItemKey by remember { mutableStateOf(state.workItems.firstOrNull()?.key ?: "form") }
        var fromCh by remember { mutableStateOf("0+000") }
        var toCh by remember { mutableStateOf("0+500") }
        var note by remember { mutableStateOf("") }
        var selectedPlacemarkId by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showAddSectionDialog = false },
            title = { Text("إضافة قطاع استلام", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                    OutlinedTextField(value = road, onValueChange = { road = it }, label = { Text("كود الطريق / الأصل (مثال SR10)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = company, onValueChange = { company = it }, label = { Text("اسم الشركة") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = workItemKey, onValueChange = { workItemKey = it }, label = { Text("البند (form / g1 / g2 / cut / fill)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = fromCh, onValueChange = { fromCh = it }, label = { Text("من محطة") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = toCh, onValueChange = { toCh = it }, label = { Text("إلى محطة") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    KmzPlacemarkSelectorRow(
                        overlays = state.mapOverlays,
                        selectedPlacemarkId = selectedPlacemarkId,
                        onSelect = { selectedPlacemarkId = it }
                    )
                    OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("ملاحظات الاستشاري") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.addOrUpdateSection(road, company, workItemKey, fromCh, toCh, SectionStatus.DONE, note, selectedPlacemarkId)
                        showAddSectionDialog = false
                    }
                ) { Text("حفظ ومزامنة") }
            },
            dismissButton = { TextButton(onClick = { showAddSectionDialog = false }) { Text("إلغاء") } }
        )
    }

    if (showWhatsAppPasteDialog) {
        var waText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showWhatsAppPasteDialog = false },
            title = { Text("تحليل رسائل واتساب الفوري", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("الصق نص رسالة أو محادثة واتساب كاملة وسيتعرف التطبيق على المحطات المقلوبة، الشركات، والأحواض:")
                    OutlinedTextField(
                        value = waText,
                        onValueChange = { waText = it },
                        placeholder = { Text("مثال: استلام قطاع زلطية أولي SR10 / من 500+0 ل 000+1 / الخليج") },
                        minLines = 5,
                        modifier = Modifier.fillMaxWidth().testTag("whatsapp_paste_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showWhatsAppPasteDialog = false
                        viewModel.inspectSharedContent(context, null, waText)
                    },
                    enabled = waText.isNotBlank(),
                    modifier = Modifier.testTag("parse_whatsapp_button")
                ) { Text("تحليل واستخراج") }
            },
            dismissButton = { TextButton(onClick = { showWhatsAppPasteDialog = false }) { Text("إلغاء") } }
        )
    }

    if (showAddPointDialog) {
        var ptNo by remember { mutableStateOf("P-${state.surveyPoints.size + 1}") }
        var east by remember { mutableStateOf("229500.0") }
        var north by remember { mutableStateOf("3104200.0") }
        var elev by remember { mutableStateOf("112.40") }
        var code by remember { mutableStateOf("CL") }

        AlertDialog(
            onDismissRequest = { showAddPointDialog = false },
            title = { Text("إدخال نقطة مساحة") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = ptNo, onValueChange = { ptNo = it }, label = { Text("رقم النقطة") }, singleLine = true)
                    OutlinedTextField(value = east, onValueChange = { east = it }, label = { Text("East X") }, singleLine = true)
                    OutlinedTextField(value = north, onValueChange = { north = it }, label = { Text("North Y") }, singleLine = true)
                    OutlinedTextField(value = elev, onValueChange = { elev = it }, label = { Text("Elevation Z") }, singleLine = true)
                    OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text("الكود (CL / Edge / BM)") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.addManualSurveyPoint(ptNo, east, north, elev, code)
                    showAddPointDialog = false
                }) { Text("حفظ") }
            },
            dismissButton = { TextButton(onClick = { showAddPointDialog = false }) { Text("إلغاء") } }
        )
    }
}
