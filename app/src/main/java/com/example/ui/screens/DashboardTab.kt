package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.ChainageEngine
import com.example.domain.model.RequestStatus
import com.example.ui.theme.CalligraphicBrandSeal
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.DeepSlate
import com.example.ui.theme.Gravel1Amber
import com.example.ui.theme.Gravel2Emerald
import com.example.ui.theme.MidnightSlate
import com.example.ui.theme.RejectedCrimson
import com.example.ui.theme.SoftGold
import com.example.ui.theme.SubgradeBlue
import com.example.ui.viewmodel.MainUiState
import java.util.Locale

@Composable
fun DashboardTab(
    state: MainUiState,
    onCreateProject: () -> Unit,
    onImportFile: () -> Unit,
    onOpenAi: () -> Unit,
    onGoToSections: () -> Unit,
    onGoToMap: () -> Unit
) {
    val digitPref = state.settings.digitPreference

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 860.dp)
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                CalligraphicBrandSeal(
                    title = state.settings.officeName,
                    subtitle = "${state.settings.clientName} • ${state.settings.engineerCredit}",
                    badgeTag = state.activeProject?.crsEpsg ?: "منصة متعددة المشاريع",
                    darkMode = false
                )
            }

            if (state.activeProject == null) {
                // Clean empty-first workspace matching user prompt ("مش عايز قوالب عايز التطبيق فاضى وانا املاه")
                item {
                    Card(
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = DeepSlate),
                        border = BorderStroke(1.5.dp, ChampagneGold),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column {
                            Image(
                                painter = painterResource(id = R.drawable.img_engineering_hero),
                                contentDescription = "مشروع هندسي جديد",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(180.dp)
                                    .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                            )
                            Column(
                                modifier = Modifier.padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "مساحة العمل جاهزة ومزامنة",
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = SoftGold,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = "التطبيق يبدأ فارغاً بالكامل بدون أي قوالب جاهزة. أنشئ مشروعك الأول يدوياً أو استورد ملف KMZ / KML / DXF / CSV / رسالة واتساب وسيقوم النظام بالتعرف التلقائي على الطرق والشركات والقطاعات ومزامنتها مع الموقع فوراً.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color(0xFFCBD5E1),
                                    textAlign = TextAlign.Center
                                )
                                Button(
                                    onClick = onCreateProject,
                                    colors = ButtonDefaults.buttonColors(containerColor = ChampagneGold, contentColor = DeepSlate),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("empty_create_project_button")
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("إنشاء مشروع جديد", fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = onImportFile,
                                    border = BorderStroke(1.dp, ChampagneGold),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = SoftGold),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("empty_import_file_button")
                                ) {
                                    Icon(Icons.Rounded.FolderOpen, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("استيراد ملف (KMZ / DXF / WhatsApp TXT)")
                                }
                            }
                        }
                    }
                }
            } else {
                val proj = state.activeProject
                val totalKm = state.assets.sumOf { it.targetLengthM }.coerceAtLeast(proj.totalTargetLengthM) / 1000.0
                val pendingReq = state.requests.count { it.status == RequestStatus.PENDING.key }

                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = DeepSlate),
                        border = BorderStroke(1.2.dp, ChampagneGold),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("نسبة التنفيذ الكلية الموزونة", color = Color(0xFFCBD5E1))
                                    Text(
                                        text = ChainageEngine.formatDigits("%.2f%%".format(Locale.US, state.overallWeightedPercent), digitPref),
                                        style = MaterialTheme.typography.displayMedium,
                                        color = SoftGold
                                    )
                                }
                                Surface(
                                    color = ChampagneGold.copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, ChampagneGold)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text("إجمالي الشبكة", style = MaterialTheme.typography.labelLarge, color = SoftGold)
                                        Text(
                                            text = ChainageEngine.formatDigits("%.2f كم".format(Locale.US, totalKm), digitPref),
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
                                        )
                                    }
                                }
                            }

                            LinearProgressIndicator(
                                progress = { (state.overallWeightedPercent / 100.0).toFloat().coerceIn(0f, 1f) },
                                color = ChampagneGold,
                                trackColor = MidnightSlate,
                                modifier = Modifier.fillMaxWidth().height(9.dp).clip(RoundedCornerShape(5.dp))
                            )

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                KpiMiniChip("الأصول/الطرق", ChainageEngine.formatDigits(state.assets.size.toString(), digitPref), Modifier.weight(1f))
                                KpiMiniChip("القطاعات", ChainageEngine.formatDigits(state.sections.size.toString(), digitPref), Modifier.weight(1f))
                                KpiMiniChip("طلبات معلقة", ChainageEngine.formatDigits(pendingReq.toString(), digitPref), Modifier.weight(1f))
                                KpiMiniChip("تداخلات", ChainageEngine.formatDigits(state.overlaps.size.toString(), digitPref), Modifier.weight(1f))
                            }
                        }
                    }
                }

                if (state.overlaps.isNotEmpty()) {
                    item {
                        Card(
                            onClick = onGoToSections,
                            colors = CardDefaults.cardColors(containerColor = RejectedCrimson.copy(alpha = 0.12f)),
                            border = BorderStroke(1.dp, RejectedCrimson),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = RejectedCrimson)
                                Text(
                                    "تنبيه هندسي: تم رصد ${state.overlaps.size} تداخل في المحطات. اضغط هنا لحلها بلمسة واحدة.",
                                    color = RejectedCrimson,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = onGoToMap,
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Icon(Icons.Rounded.Map, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("فتح الخريطة الحية")
                        }
                        Button(
                            onClick = onOpenAi,
                            colors = ButtonDefaults.buttonColors(containerColor = DeepSlate, contentColor = SoftGold),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("اسأل الذكاء الصناعي")
                        }
                    }
                }

                item {
                    Text(
                        "الموقف التنفيذي حسب الشركات (${state.companySummaries.size})",
                        style = MaterialTheme.typography.titleLarge
                    )
                }

                items(state.companySummaries) { co ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Rounded.Route, contentDescription = null, tint = SubgradeBlue)
                                    Text(co.companyName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                }
                                Text(
                                    text = ChainageEngine.formatDigits("%.2f%%".format(Locale.US, co.weightedPercent), digitPref),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Gravel2Emerald
                                )
                            }
                            LinearProgressIndicator(
                                progress = { (co.weightedPercent / 100.0).toFloat().coerceIn(0f, 1f) },
                                color = Gravel1Amber,
                                modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp))
                            )
                            val summaryText = state.workItems.take(4).joinToString("  •  ") { item ->
                                val m = co.coveredByWorkItemMeters[item.key] ?: 0L
                                "${item.labelAr.substringBefore(" (")}: ${ChainageEngine.formatDigits("${m}م", digitPref)}"
                            }
                            Text(summaryText, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KpiMiniChip(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        color = MidnightSlate,
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, fontWeight = FontWeight.Bold, color = SoftGold)
            Text(label, style = MaterialTheme.typography.bodyMedium, color = Color(0xFFCBD5E1), maxLines = 1)
        }
    }
}
