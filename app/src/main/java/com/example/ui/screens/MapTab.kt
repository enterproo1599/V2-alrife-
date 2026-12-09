package com.example.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.SatelliteAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.model.ChainageEngine
import com.example.domain.model.GeoPoint
import com.example.domain.parser.GeoCoordinateConverter
import com.example.domain.parser.KmzAudienceMode
import com.example.domain.parser.SmartFileImporter
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.DeepSlate
import com.example.ui.theme.Gravel1Amber
import com.example.ui.theme.Gravel2Emerald
import com.example.ui.theme.MaterialViolet
import com.example.ui.theme.MidnightSlate
import com.example.ui.theme.SoftGold
import com.example.ui.theme.SubgradeBlue
import com.example.ui.viewmodel.MainUiState
import com.example.ui.viewmodel.MainViewModel
import com.google.android.gms.location.LocationServices
import kotlinx.coroutines.launch
import java.util.Locale

@SuppressLint("MissingPermission")
@Composable
fun MapTab(
    state: MainUiState,
    viewModel: MainViewModel,
    onCreateProject: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var zoom by remember { mutableFloatStateOf(1f) }
    var panX by remember { mutableFloatStateOf(0f) }
    var panY by remember { mutableFloatStateOf(0f) }
    var deviceLatLng by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    var showKmzDialog by remember { mutableStateOf(false) }

    val locPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        val granted = perms[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            perms[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            val client = LocationServices.getFusedLocationProviderClient(context)
            client.lastLocation.addOnSuccessListener { loc ->
                if (loc != null) deviceLatLng = loc.latitude to loc.longitude
            }
        } else {
            viewModel.showToast("يرجى تفعيل صلاحية الموقع لتحديد موقعك على الخريطة")
        }
    }

    if (state.activeProject == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("أنشئ مشروعاً أو استورد ملف KMZ / DXF لعرض الخريطة التفاعلية")
                Button(onClick = onCreateProject) { Text("إنشاء مشروع") }
            }
        }
        return
    }

    val allRoadPolylines = remember(state.assets) {
        state.assets.associate { asset ->
            asset.code to SmartFileImporter.deserializePoints(asset.geometryWgs84Json)
        }.filterValues { it.size >= 2 }
    }

    val allPoints = remember(allRoadPolylines, state.surveyPoints, state.gnssFix, deviceLatLng) {
        val pts = mutableListOf<Pair<Double, Double>>()
        allRoadPolylines.values.flatten().forEach { pts.add(it.lat to it.lng) }
        val zone = GeoCoordinateConverter.parseUtmZoneFromEpsg(state.activeProject.crsEpsg)
        state.surveyPoints.forEach { sp ->
            val g = GeoCoordinateConverter.utmToLatLng(sp.eastX, sp.northY, zone)
            pts.add(g.lat to g.lng)
        }
        if (state.gnssFix.isConnected && state.gnssFix.lat != 0.0) pts.add(state.gnssFix.lat to state.gnssFix.lng)
        deviceLatLng?.let { pts.add(it) }
        pts
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Top Map Controls
        Surface(color = DeepSlate, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    LegendDot("فرمة", SubgradeBlue)
                    LegendDot("G1", Gravel1Amber)
                    LegendDot("G2", Gravel2Emerald)
                    LegendDot("أخرى", MaterialViolet)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = {
                            locPermLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                )
                            )
                        },
                        border = BorderStroke(1.dp, ChampagneGold),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = SoftGold),
                        modifier = Modifier.testTag("map_locate_me_button")
                    ) {
                        Icon(Icons.Rounded.MyLocation, contentDescription = "موقعي", modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("GPS")
                    }
                    Button(
                        onClick = { showKmzDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = ChampagneGold, contentColor = DeepSlate),
                        modifier = Modifier.testTag("map_export_kmz_button")
                    ) {
                        Icon(Icons.Rounded.FileDownload, contentDescription = "تصدير KMZ", modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("KMZ")
                    }
                }
            }
        }

        // Vector Canvas Map with Pan & Pinch Zoom
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(Color(0xFF0B1324))
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, gestureZoom, _ ->
                        zoom = (zoom * gestureZoom).coerceIn(0.6f, 12f)
                        panX += pan.x
                        panY += pan.y
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height

                // Grid coordinate mesh
                val gridStep = 70f
                var gx = 0f
                while (gx < w) {
                    drawLine(Color.White.copy(alpha = 0.05f), Offset(gx, 0f), Offset(gx, h), 1f)
                    gx += gridStep
                }
                var gy = 0f
                while (gy < h) {
                    drawLine(Color.White.copy(alpha = 0.05f), Offset(0f, gy), Offset(w, gy), 1f)
                    gy += gridStep
                }

                if (allPoints.isEmpty()) return@Canvas

                val minLat = allPoints.minOf { it.first }
                val maxLat = allPoints.maxOf { it.first }.coerceAtLeast(minLat + 0.002)
                val minLng = allPoints.minOf { it.second }
                val maxLng = allPoints.maxOf { it.second }.coerceAtLeast(minLng + 0.002)

                val pad = 48f
                fun project(lat: Double, lng: Double): Offset {
                    val nx = ((lng - minLng) / (maxLng - minLng)).toFloat()
                    val ny = (1.0 - (lat - minLat) / (maxLat - minLat)).toFloat()
                    val baseX = pad + nx * (w - pad * 2f)
                    val baseY = pad + ny * (h - pad * 2f)
                    return Offset(
                        x = (baseX - w / 2f) * zoom + w / 2f + panX,
                        y = (baseY - h / 2f) * zoom + h / 2f + panY
                    )
                }

                // Draw base asset centerlines
                for ((_, pts) in allRoadPolylines) {
                    val path = Path().apply {
                        pts.forEachIndexed { idx, p ->
                            val o = project(p.lat, p.lng)
                            if (idx == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y)
                        }
                    }
                    drawPath(path, color = Color(0xFF64748B), style = Stroke(width = 4f * zoom.coerceAtMost(2.5f), cap = StrokeCap.Round))
                }

                // Overlay executed work sections colored by work layer
                for (sec in state.sections) {
                    val roadPts = allRoadPolylines[sec.assetCode] ?: continue
                    val sliced = GeoCoordinateConverter.slicePolylineByMeters(roadPts, sec.fromM, sec.toM)
                    if (sliced.size < 2) continue
                    val col = when (sec.workItemKey) {
                        "form" -> SubgradeBlue
                        "g1" -> Gravel1Amber
                        "g2" -> Gravel2Emerald
                        else -> MaterialViolet
                    }
                    val path = Path().apply {
                        sliced.forEachIndexed { idx, p ->
                            val o = project(p.lat, p.lng)
                            if (idx == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y)
                        }
                    }
                    drawPath(path, color = col, style = Stroke(width = 8f * zoom.coerceAtMost(2.5f), cap = StrokeCap.Round))
                }

                // Survey points markers
                val zone = GeoCoordinateConverter.parseUtmZoneFromEpsg(state.activeProject.crsEpsg)
                state.surveyPoints.take(250).forEach { sp ->
                    val g = GeoCoordinateConverter.utmToLatLng(sp.eastX, sp.northY, zone)
                    drawCircle(SoftGold, radius = 5f, center = project(g.lat, g.lng))
                }

                // Live GNSS or GPS position marker
                val activeLoc = if (state.gnssFix.isConnected && state.gnssFix.lat != 0.0) {
                    state.gnssFix.lat to state.gnssFix.lng
                } else deviceLatLng
                activeLoc?.let { (lat, lng) ->
                    val c = project(lat, lng)
                    drawCircle(Color(0xFF38BDF8).copy(alpha = 0.25f), radius = 22f, center = c)
                    drawCircle(Color(0xFF38BDF8), radius = 9f, center = c)
                    drawCircle(Color.White, radius = 4f, center = c)
                }
            }

            if (allRoadPolylines.isEmpty()) {
                Surface(
                    color = MidnightSlate.copy(alpha = 0.92f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.align(Alignment.Center).padding(24.dp)
                ) {
                    Text(
                        "لم يتم ربط إحداثيات خطوط للطرق بعد. استورد ملف KMZ أو KML أو DXF لعرض مسارات المشروع هنا.",
                        color = Color.White,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }

            if (state.gnssFix.isConnected || state.gnssFix.isSimulationMode) {
                Surface(
                    color = MidnightSlate.copy(alpha = 0.94f),
                    border = BorderStroke(1.dp, ChampagneGold),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(12.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.SatelliteAlt, contentDescription = null, tint = ChampagneGold)
                        Column {
                            Text(
                                text = state.gnssFix.connectedDeviceName + " (${state.gnssFix.fixQualityLabel})",
                                fontWeight = FontWeight.Bold,
                                color = SoftGold
                            )
                            val ch = state.gnssFix.matchedChainageM?.let {
                                "${state.gnssFix.matchedAssetCode} • ${ChainageEngine.formatMetersToChainage(it, state.settings.digitPreference)}"
                            } ?: "خارج نطاق المحطات المسجلة"
                            Text(
                                text = "E=${"%.1f".format(Locale.US, state.gnssFix.easting)}  N=${"%.1f".format(Locale.US, state.gnssFix.northing)}  |  $ch",
                                color = Color.White,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            }
        }
    }

    if (showKmzDialog) {
        var audience by remember { mutableStateOf(KmzAudienceMode.OFFICE_FULL) }
        var selectedCompany by remember { mutableStateOf(state.companies.firstOrNull()?.canonicalName.orEmpty()) }

        AlertDialog(
            onDismissRequest = { showKmzDialog = false },
            title = { Text("تصدير ملف KMZ (Google Earth)", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("اختر مستوى التصدير والمجلدات:")
                    KmzAudienceMode.entries.forEach { mode ->
                        val active = audience == mode
                        OutlinedButton(
                            onClick = { audience = mode },
                            border = BorderStroke(1.dp, if (active) ChampagneGold else MaterialTheme.colorScheme.outline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(mode.arabicLabel, fontWeight = if (active) FontWeight.Bold else FontWeight.Normal)
                        }
                    }
                    if (audience == KmzAudienceMode.SINGLE_COMPANY && state.companies.isNotEmpty()) {
                        Text("اختر الشركة:")
                        state.companies.take(5).forEach { co ->
                            TextButton(onClick = { selectedCompany = co.canonicalName }) {
                                Text(if (selectedCompany == co.canonicalName) "✓ ${co.canonicalName}" else co.canonicalName)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showKmzDialog = false
                        scope.launch {
                            val uri = viewModel.exportKmzFileUri(context, audience, selectedCompany)
                            if (uri != null) {
                                val share = Intent(Intent.ACTION_SEND).apply {
                                    type = "application/vnd.google-earth.kmz"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(share, "مشاركة ملف KMZ"))
                            }
                        }
                    }
                ) { Text("توليد ومشاركة KMZ") }
            },
            dismissButton = {
                TextButton(onClick = { showKmzDialog = false }) { Text("إلغاء") }
            }
        )
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(modifier = Modifier.size(10.dp).background(color, RoundedCornerShape(3.dp)))
        Text(label, color = Color.White, style = MaterialTheme.typography.bodyMedium)
    }
}
