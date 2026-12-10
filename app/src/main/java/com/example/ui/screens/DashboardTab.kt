package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.ChainageEngine
import com.example.domain.model.RequestStatus
import com.example.ui.theme.SiteProgressThemeTokens
import com.example.ui.viewmodel.MainUiState
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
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
    val scheme = MaterialTheme.colorScheme
    val brand = SiteProgressThemeTokens.colors
    val fontScale = LocalDensity.current.fontScale

    BoxWithConstraints(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val isCompactOrLargeFont = maxWidth < 430.dp || fontScale >= 1.2f

        LazyColumn(
            modifier = Modifier
                .widthIn(max = 860.dp)
                .fillMaxSize()
                .testTag("dashboard_list"),
            contentPadding = PaddingValues(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (state.activeProject == null) {
                item(key = "empty_workspace") {
                    Card(
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = brand.heroContainer),
                        border = BorderStroke(if (brand.isHighContrast) 2.dp else 1.5.dp, brand.gold),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column {
                            Image(
                                painter = painterResource(id = R.drawable.img_engineering_hero),
                                contentDescription = "مشروع هندسي جديد",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(172.dp)
                                    .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                            )
                            Column(
                                modifier = Modifier.padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "مساحة العمل جاهزة ومزامنة",
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = brand.onHeroContainer,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = "التطبيق يبدأ فارغاً بالكامل بدون أي قوالب جاهزة. أنشئ مشروعك الأول يدوياً أو استورد ملف KMZ / KML / DXF / CSV / رسالة واتساب وسيقوم النظام بالتعرف التلقائي على الطرق والشركات والقطاعات ومزامنتها فوراً.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = brand.heroSecondaryText,
                                    textAlign = TextAlign.Center
                                )
                                Button(
                                    onClick = onCreateProject,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = scheme.primary,
                                        contentColor = scheme.onPrimary
                                    ),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("empty_create_project_button")
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        "إنشاء مشروع جديد",
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                OutlinedButton(
                                    onClick = onImportFile,
                                    border = BorderStroke(1.dp, brand.gold),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = scheme.onSurface),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("empty_import_file_button")
                                ) {
                                    Icon(Icons.Rounded.FolderOpen, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        "استيراد ملف (KMZ / DXF / WhatsApp TXT)",
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                val proj = state.activeProject
                val totalKm = state.assets.sumOf { it.targetLengthM }.coerceAtLeast(proj.totalTargetLengthM) / 1000.0
                val pendingReq = state.requests.count { it.status == RequestStatus.PENDING.key }

                item(key = "hero_summary") {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = brand.heroContainer),
                        border = BorderStroke(if (brand.isHighContrast) 2.dp else 1.2.dp, brand.gold),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dashboard_hero_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f, fill = false).widthIn(min = 160.dp)
                                ) {
                                    Text(
                                        text = proj.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = brand.onHeroContainer,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "نسبة التنفيذ الكلية الموزونة",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = brand.heroSecondaryText,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = ChainageEngine.formatDigits("%.2f%%".format(Locale.US, state.overallWeightedPercent), digitPref),
                                        style = MaterialTheme.typography.displayMedium,
                                        color = brand.onHeroContainer,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Surface(
                                    color = brand.heroChipBg,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, brand.gold)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = "إجمالي الشبكة • ${proj.crsEpsg}",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = brand.warmAmber,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = ChainageEngine.formatDigits("%.2f كم".format(Locale.US, totalKm), digitPref),
                                            fontWeight = FontWeight.Bold,
                                            color = scheme.onSurface,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }

                            LinearProgressIndicator(
                                progress = { (state.overallWeightedPercent / 100.0).toFloat().coerceIn(0f, 1f) },
                                color = brand.gold,
                                trackColor = brand.heroChipBg,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(9.dp)
                                    .clip(RoundedCornerShape(5.dp))
                            )

                            val kpis = listOf(
                                "الأصول/الطرق" to ChainageEngine.formatDigits(state.assets.size.toString(), digitPref),
                                "القطاعات" to ChainageEngine.formatDigits(state.sections.size.toString(), digitPref),
                                "طلبات معلقة" to ChainageEngine.formatDigits(pendingReq.toString(), digitPref),
                                "تداخلات" to ChainageEngine.formatDigits(state.overlaps.size.toString(), digitPref)
                            )
                            Column(
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("dashboard_kpi_grid")
                            ) {
                                if (isCompactOrLargeFont) {
                                    kpis.chunked(2).forEach { pair ->
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            pair.forEach { (label, value) ->
                                                KpiMiniChip(label, value, Modifier.weight(1f))
                                            }
                                        }
                                    }
                                } else {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        kpis.forEach { (label, value) ->
                                            KpiMiniChip(label, value, Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (state.overlaps.isNotEmpty()) {
                    item(key = "overlap_alert") {
                        Card(
                            onClick = onGoToSections,
                            colors = CardDefaults.cardColors(containerColor = brand.rejectedCrimson.copy(alpha = 0.12f)),
                            border = BorderStroke(1.dp, brand.rejectedCrimson),
                            modifier = Modifier.fillMaxWidth().testTag("dashboard_overlap_banner")
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = brand.rejectedCrimson)
                                Text(
                                    text = "تنبيه هندسي: تم رصد ${ChainageEngine.formatDigits(state.overlaps.size.toString(), digitPref)} تداخل في المحطات. اضغط هنا لحلها بلمسة واحدة.",
                                    color = brand.rejectedCrimson,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                item(key = "quick_actions") {
                    if (isCompactOrLargeFont) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth().testTag("dashboard_actions_container")
                        ) {
                            OutlinedButton(
                                onClick = onGoToMap,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("dashboard_open_map_button")
                            ) {
                                Icon(Icons.Rounded.Map, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("فتح الخريطة الحية", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (state.modules.aiEnabled) {
                                Button(
                                    onClick = onOpenAi,
                                    colors = ButtonDefaults.buttonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("dashboard_open_ai_button")
                                ) {
                                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("اسأل الذكاء الصناعي", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    } else {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth().testTag("dashboard_actions_container")
                        ) {
                            OutlinedButton(
                                onClick = onGoToMap,
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("dashboard_open_map_button")
                            ) {
                                Icon(Icons.Rounded.Map, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("فتح الخريطة الحية", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (state.modules.aiEnabled) {
                                Button(
                                    onClick = onOpenAi,
                                    colors = ButtonDefaults.buttonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary),
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("dashboard_open_ai_button")
                                ) {
                                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("اسأل الذكاء الصناعي", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }

                item(key = "companies_header") {
                    Text(
                        text = "الموقف التنفيذي حسب الشركات (${ChainageEngine.formatDigits(state.companySummaries.size.toString(), digitPref)})",
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                items(state.companySummaries, key = { it.companyName }) { co ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = scheme.surface),
                        border = BorderStroke(1.dp, scheme.outline),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.Route, contentDescription = null, tint = brand.subgradeBlue)
                                    Text(
                                        text = co.companyName,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = ChainageEngine.formatDigits("%.2f%%".format(Locale.US, co.weightedPercent), digitPref),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = brand.gravel2Emerald,
                                    maxLines = 1
                                )
                            }
                            LinearProgressIndicator(
                                progress = { (co.weightedPercent / 100.0).toFloat().coerceIn(0f, 1f) },
                                color = brand.gravel1Amber,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(4.dp))
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                state.workItems.take(4).forEach { item ->
                                    val m = co.coveredByWorkItemMeters[item.key] ?: 0L
                                    Surface(
                                        color = scheme.surfaceVariant,
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text(
                                            text = "${item.labelAr.substringBefore(" (")}: ${ChainageEngine.formatDigits("${m}م", digitPref)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = scheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KpiMiniChip(label: String, value: String, modifier: Modifier = Modifier) {
    val brand = SiteProgressThemeTokens.colors
    val scheme = MaterialTheme.colorScheme
    Surface(
        color = brand.heroChipBg,
        shape = RoundedCornerShape(10.dp),
        border = if (brand.isHighContrast) BorderStroke(1.dp, scheme.outline) else null,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = brand.onHeroContainer,
                maxLines = 1
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = brand.heroSecondaryText,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}
