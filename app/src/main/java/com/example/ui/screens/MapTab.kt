package com.example.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddRoad
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.SatelliteAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.BuildConfig
import com.example.domain.model.ChainageEngine
import com.example.domain.model.GeoPoint
import com.example.domain.model.MapOverlayRecord
import com.example.domain.model.SectionStatus
import com.example.domain.model.WorkSectionRecord
import com.example.domain.parser.GeoCoordinateConverter
import com.example.domain.parser.KmzAudienceMode
import com.example.domain.parser.RichKmzOverlayParser
import com.example.domain.parser.SmartFileImporter
import com.example.domain.security.Permissions
import com.example.ui.theme.SiteProgressThemeTokens
import com.example.ui.viewmodel.MainUiState
import com.example.ui.viewmodel.MainViewModel
import com.google.android.gms.location.LocationServices
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.LatLngBounds
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.GroundOverlay
import com.google.maps.android.compose.GroundOverlayPosition
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapType
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.MarkerState
import com.google.maps.android.compose.Polygon
import com.google.maps.android.compose.Polyline
import com.google.maps.android.compose.rememberCameraPositionState
import kotlinx.coroutines.launch
import java.util.Locale

private data class SelectedMapFeature(
    val title: String,
    val subtitle: String,
    val details: String
)

private data class QuickAddDraft(
    val assetCode: String,
    val fromStationM: Long
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@SuppressLint("MissingPermission")
@Composable
fun MapTab(
    state: MainUiState,
    viewModel: MainViewModel,
    isFullscreen: Boolean = false,
    onToggleFullscreen: (Boolean) -> Unit = {},
    onNavigateToSections: () -> Unit = {},
    onCreateProject: () -> Unit
) {
    BackHandler(enabled = isFullscreen) {
        onToggleFullscreen(false)
    }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    val brand = SiteProgressThemeTokens.colors
    val digitPref = state.settings.digitPreference
    val canEdit = Permissions.canEditSections(state.currentRole, viewModel.actorEmail)

    var mapLayer by remember { mutableStateOf(MapType.HYBRID) }
    var canvasZoom by remember { mutableFloatStateOf(1f) }
    var canvasPanX by remember { mutableFloatStateOf(0f) }
    var canvasPanY by remember { mutableFloatStateOf(0f) }
    var deviceLatLng by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    var showKmzDialog by remember { mutableStateOf(false) }
    var selectedFeature by remember { mutableStateOf<SelectedMapFeature?>(null) }
    var quickAddDraft by remember { mutableStateOf<QuickAddDraft?>(null) }

    val hasLocationPermission = remember(context) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    }
    var locationGranted by remember { mutableStateOf(hasLocationPermission) }

    val locPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        val granted = perms[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            perms[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        locationGranted = granted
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

    val allPoints = remember(allRoadPolylines, state.mapOverlays, state.surveyPoints, state.gnssFix, deviceLatLng) {
        val pts = mutableListOf<Pair<Double, Double>>()
        allRoadPolylines.values.flatten().forEach { pts.add(it.lat to it.lng) }
        state.mapOverlays.forEach { ov ->
            ov.outerRing.forEach { pts.add(it.lat to it.lng) }
            if (ov.north != null && ov.south != null && ov.east != null && ov.west != null) {
                pts.add(ov.north to ov.west)
                pts.add(ov.south to ov.east)
            }
        }
        val zone = GeoCoordinateConverter.parseUtmZoneFromEpsg(state.activeProject.crsEpsg)
        state.surveyPoints.forEach { sp ->
            val g = GeoCoordinateConverter.utmToLatLng(sp.eastX, sp.northY, zone)
            pts.add(g.lat to g.lng)
        }
        if (state.gnssFix.isConnected && state.gnssFix.lat != 0.0) pts.add(state.gnssFix.lat to state.gnssFix.lng)
        deviceLatLng?.let { pts.add(it) }
        pts
    }

    val rawMapsKey = BuildConfig.MAPS_API_KEY.trim()
    val hasMapsApiKey = rawMapsKey.isNotBlank() &&
        !rawMapsKey.equals("UNSET", ignoreCase = true) &&
        !rawMapsKey.startsWith("YOUR_", ignoreCase = true)
    val useGoogleMaps = hasMapsApiKey && state.syncStatus.isOnline

    val defaultTarget = remember(allPoints) {
        if (allPoints.isNotEmpty()) {
            LatLng(allPoints.map { it.first }.average(), allPoints.map { it.second }.average())
        } else {
            LatLng(28.1099, 30.7503) // Western Desert / Minya region center
        }
    }
    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(defaultTarget, if (allPoints.isNotEmpty()) 13f else 6f)
    }

    LaunchedEffect(state.activeProject.id, allPoints.size) {
        if (useGoogleMaps && allPoints.size >= 2) {
            runCatching {
                val builder = LatLngBounds.builder()
                allPoints.take(400).forEach { (lat, lng) -> builder.include(LatLng(lat, lng)) }
                cameraPositionState.move(CameraUpdateFactory.newLatLngBounds(builder.build(), 80))
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Compact Top Legend & Quick Tools Bar
        Surface(color = brand.topBarContainer, modifier = Modifier.fillMaxWidth()) {
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    LegendDot("فرمة", brand.subgradeBlue, brand.onTopBarContainer)
                    LegendDot("G1", brand.gravel1Amber, brand.onTopBarContainer)
                    LegendDot("G2", brand.gravel2Emerald, brand.onTopBarContainer)
                    LegendDot("أخرى", brand.materialViolet, brand.onTopBarContainer)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(
                        onClick = {
                            locPermLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                )
                            )
                        },
                        border = BorderStroke(1.dp, brand.gold),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = brand.onTopBarContainer),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 40.dp)
                            .testTag("map_locate_me_button")
                    ) {
                        Icon(Icons.Rounded.MyLocation, contentDescription = "موقعي", modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("GPS")
                    }
                    if (state.modules.kmzExportEnabled) {
                        Button(
                            onClick = { showKmzDialog = true },
                            colors = ButtonDefaults.buttonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 40.dp)
                                .testTag("map_export_kmz_button")
                        ) {
                            Icon(Icons.Rounded.FileDownload, contentDescription = "تصدير KMZ", modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("KMZ")
                        }
                    }
                }
            }
        }

        if (!useGoogleMaps) {
            Surface(
                color = brand.syncAmber.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, brand.syncAmber),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("map_fallback_banner")
            ) {
                Text(
                    text = if (!hasMapsApiKey) {
                        "خريطة احتياطية — أضف MAPS_API_KEY لعرض خرائط Google والقمر الصناعي."
                    } else {
                        "خريطة احتياطية — وضع أوفلاين (سيعمل القمر الصناعي تلقائياً عند توفر الإنترنت)."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurface,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (useGoogleMaps) {
                val googleZoom = cameraPositionState.position.zoom
                GoogleMap(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("google_map_view"),
                    cameraPositionState = cameraPositionState,
                    properties = MapProperties(
                        mapType = mapLayer,
                        isMyLocationEnabled = locationGranted
                    ),
                    uiSettings = MapUiSettings(
                        compassEnabled = true,
                        zoomControlsEnabled = false,
                        myLocationButtonEnabled = false
                    ),
                    onMapLongClick = { latLng ->
                        if (canEdit) {
                            val nearest = GeoCoordinateConverter.nearestChainageOnPolylines(
                                latLng.latitude,
                                latLng.longitude,
                                allRoadPolylines
                            )
                            quickAddDraft = QuickAddDraft(
                                assetCode = nearest?.first ?: state.assets.firstOrNull()?.code ?: "SR1",
                                fromStationM = nearest?.second ?: 0L
                            )
                        }
                    }
                ) {
                    // Ground Overlays (embedded KMZ bitmaps)
                    state.mapOverlays.filter { it.geometryType == "ground_overlay" }.forEach { ov ->
                        val path = ov.groundImagePath
                        val n = ov.north
                        val s = ov.south
                        val e = ov.east
                        val w = ov.west
                        if (!path.isNullOrBlank() && n != null && s != null && e != null && w != null) {
                            val bmp = remember(path) { runCatching { BitmapFactory.decodeFile(path) }.getOrNull() }
                            if (bmp != null) {
                                GroundOverlay(
                                    position = GroundOverlayPosition.create(LatLngBounds(LatLng(s, w), LatLng(n, e))),
                                    image = BitmapDescriptorFactory.fromBitmap(bmp),
                                    clickable = true,
                                    onClick = {
                                        selectedFeature = SelectedMapFeature(
                                            title = ov.name,
                                            subtitle = "طبقة صورة KMZ",
                                            details = ov.description ?: "الحدود: N=${"%.4f".format(Locale.US, n)}, S=${"%.4f".format(Locale.US, s)}"
                                        )
                                    }
                                )
                            }
                        }
                    }

                    // Rich KMZ Polylines & Polygons (with Holes)
                    state.mapOverlays.forEach { ov ->
                        when (ov.geometryType) {
                            "polyline" -> {
                                val simplified = remember(ov.id, googleZoom.toInt()) {
                                    RichKmzOverlayParser.simplifyForZoom(ov.outerRing, googleZoom)
                                }
                                if (simplified.size >= 2) {
                                    Polyline(
                                        points = simplified.map { LatLng(it.lat, it.lng) },
                                        color = Color(ov.strokeColorArgb.toInt()),
                                        width = ov.strokeWidthPx.coerceIn(2f, 14f),
                                        clickable = true,
                                        onClick = {
                                            selectedFeature = SelectedMapFeature(
                                                title = ov.name,
                                                subtitle = "مسار KMZ (${ov.placemarkId})",
                                                details = ov.description ?: "عدد النقاط: ${ov.outerRing.size}"
                                            )
                                        }
                                    )
                                }
                            }
                            "polygon" -> {
                                val simplifiedOuter = remember(ov.id, googleZoom.toInt()) {
                                    RichKmzOverlayParser.simplifyForZoom(ov.outerRing, googleZoom, isClosedPolygon = true)
                                }
                                if (simplifiedOuter.size >= 3) {
                                    val holeLatLngs = ov.holes.mapNotNull { h ->
                                        val sHole = RichKmzOverlayParser.simplifyForZoom(h, googleZoom, isClosedPolygon = true)
                                        if (sHole.size >= 3) sHole.map { LatLng(it.lat, it.lng) } else null
                                    }
                                    Polygon(
                                        points = simplifiedOuter.map { LatLng(it.lat, it.lng) },
                                        holes = holeLatLngs,
                                        fillColor = Color(ov.fillColorArgb.toInt()),
                                        strokeColor = Color(ov.strokeColorArgb.toInt()),
                                        strokeWidth = ov.strokeWidthPx.coerceIn(1.5f, 10f),
                                        clickable = true,
                                        onClick = {
                                            selectedFeature = SelectedMapFeature(
                                                title = ov.name,
                                                subtitle = "مضلع KMZ (${ov.holes.size} فجوات داخلية)",
                                                details = ov.description ?: "معرف KMZ: ${ov.placemarkId}"
                                            )
                                        }
                                    )
                                }
                            }
                            "point" -> {
                                val pt = ov.outerRing.firstOrNull()
                                if (pt != null) {
                                    val mState = remember(ov.id, pt) { MarkerState(position = LatLng(pt.lat, pt.lng)) }
                                    Marker(
                                        state = mState,
                                        title = ov.name,
                                        snippet = ov.description ?: ov.placemarkId,
                                        onClick = {
                                            selectedFeature = SelectedMapFeature(
                                                title = ov.name,
                                                subtitle = "نقطة KMZ",
                                                details = ov.description ?: "${pt.lat}, ${pt.lng}"
                                            )
                                            true
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // Road Centerlines
                    allRoadPolylines.forEach { (code, pts) ->
                        val simp = remember(code, pts.size, googleZoom.toInt()) {
                            RichKmzOverlayParser.simplifyForZoom(pts, googleZoom)
                        }
                        if (simp.size >= 2) {
                            Polyline(
                                points = simp.map { LatLng(it.lat, it.lng) },
                                color = brand.mapBaseStroke,
                                width = 6f,
                                clickable = true,
                                onClick = {
                                    val lenM = state.assets.firstOrNull { it.code == code }?.targetLengthM ?: 0L
                                    selectedFeature = SelectedMapFeature(
                                        title = "طريق $code",
                                        subtitle = "المحور التصميمي",
                                        details = "الطول المستهدف: ${ChainageEngine.formatDigits("${lenM}م", digitPref)}"
                                    )
                                }
                            )
                        }
                    }

                    // Work Sections Color-Coded
                    state.sections.forEach { sec ->
                        val roadPts = allRoadPolylines[sec.assetCode] ?: return@forEach
                        val sliced = GeoCoordinateConverter.slicePolylineByMeters(roadPts, sec.fromM, sec.toM)
                        if (sliced.size >= 2) {
                            val col = workItemColor(sec.workItemKey, brand)
                            Polyline(
                                points = sliced.map { LatLng(it.lat, it.lng) },
                                color = col,
                                width = 12f,
                                clickable = true,
                                onClick = {
                                    selectedFeature = sectionFeature(sec, state, digitPref)
                                }
                            )
                        }
                    }

                    // Survey Points
                    val zone = GeoCoordinateConverter.parseUtmZoneFromEpsg(state.activeProject.crsEpsg)
                    state.surveyPoints.take(150).forEach { sp ->
                        val g = GeoCoordinateConverter.utmToLatLng(sp.eastX, sp.northY, zone)
                        val mState = remember(sp.id, g.lat, g.lng) { MarkerState(position = LatLng(g.lat, g.lng)) }
                        Marker(
                            state = mState,
                            title = "نقطة ${sp.pointNo}",
                            snippet = "منسوب Z=${sp.elevZ}"
                        )
                    }
                }
            } else {
                // Canvas Vector Fallback Map
                val simulatedMapZoom = (10f + canvasZoom * 1.4f).coerceIn(8f, 18f)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(brand.mapCanvasBg)
                        .testTag("canvas_fallback_map")
                        .pointerInput(Unit) {
                            detectTransformGestures { _, pan, gestureZoom, _ ->
                                canvasZoom = (canvasZoom * gestureZoom).coerceIn(0.6f, 12f)
                                canvasPanX += pan.x
                                canvasPanY += pan.y
                            }
                        }
                        .pointerInput(allRoadPolylines, state.sections, state.mapOverlays, canvasZoom, canvasPanX, canvasPanY) {
                            detectTapGestures(
                                onTap = { tap ->
                                    if (allPoints.isEmpty()) return@detectTapGestures
                                    val latLng = unprojectCanvasPoint(
                                        tap = tap,
                                        width = size.width.toFloat(),
                                        height = size.height.toFloat(),
                                        allPoints = allPoints,
                                        zoom = canvasZoom,
                                        panX = canvasPanX,
                                        panY = canvasPanY
                                    )
                                    val nearest = GeoCoordinateConverter.nearestChainageOnPolylines(
                                        latLng.first,
                                        latLng.second,
                                        allRoadPolylines
                                    )
                                    if (nearest != null) {
                                        val (code, stationM) = nearest
                                        val matchingSec = state.sections.firstOrNull {
                                            it.assetCode == code && stationM in it.fromM..it.toM
                                        }
                                        selectedFeature = if (matchingSec != null) {
                                            sectionFeature(matchingSec, state, digitPref)
                                        } else {
                                            SelectedMapFeature(
                                                title = "طريق $code",
                                                subtitle = "المحطة: ${ChainageEngine.formatMetersToChainage(stationM, digitPref)}",
                                                details = "انقر \"فتح التفاصيل\" لعرض القطاعات أو الضغط المطول لإضافة قطاع عند هذه المحطة."
                                            )
                                        }
                                    } else if (state.mapOverlays.isNotEmpty()) {
                                        val ov = state.mapOverlays.first()
                                        selectedFeature = SelectedMapFeature(
                                            title = ov.name,
                                            subtitle = "طبقة KMZ (${ov.geometryType})",
                                            details = ov.description ?: "معرف: ${ov.placemarkId}"
                                        )
                                    }
                                },
                                onLongPress = { press ->
                                    if (!canEdit) return@detectTapGestures
                                    val (lat, lng) = unprojectCanvasPoint(
                                        tap = press,
                                        width = size.width.toFloat(),
                                        height = size.height.toFloat(),
                                        allPoints = allPoints,
                                        zoom = canvasZoom,
                                        panX = canvasPanX,
                                        panY = canvasPanY
                                    )
                                    val nearest = GeoCoordinateConverter.nearestChainageOnPolylines(lat, lng, allRoadPolylines)
                                    quickAddDraft = QuickAddDraft(
                                        assetCode = nearest?.first ?: state.assets.firstOrNull()?.code ?: "SR1",
                                        fromStationM = nearest?.second ?: 0L
                                    )
                                }
                            )
                        }
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val w = size.width
                        val h = size.height

                        val gridStep = 70f
                        var gx = 0f
                        while (gx < w) {
                            drawLine(brand.mapGridLine, Offset(gx, 0f), Offset(gx, h), 1f)
                            gx += gridStep
                        }
                        var gy = 0f
                        while (gy < h) {
                            drawLine(brand.mapGridLine, Offset(0f, gy), Offset(w, gy), 1f)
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
                                x = (baseX - w / 2f) * canvasZoom + w / 2f + canvasPanX,
                                y = (baseY - h / 2f) * canvasZoom + h / 2f + canvasPanY
                            )
                        }

                        // Rich KMZ Overlays
                        state.mapOverlays.forEach { ov ->
                            when (ov.geometryType) {
                                "polygon" -> {
                                    val outer = RichKmzOverlayParser.simplifyForZoom(ov.outerRing, simulatedMapZoom, isClosedPolygon = true)
                                    if (outer.size >= 3) {
                                        val path = Path().apply {
                                            fillType = PathFillType.EvenOdd
                                            outer.forEachIndexed { idx, p ->
                                                val o = project(p.lat, p.lng)
                                                if (idx == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y)
                                            }
                                            close()
                                            ov.holes.forEach { hole ->
                                                val simpHole = RichKmzOverlayParser.simplifyForZoom(hole, simulatedMapZoom, isClosedPolygon = true)
                                                if (simpHole.size >= 3) {
                                                    simpHole.forEachIndexed { idx, p ->
                                                        val o = project(p.lat, p.lng)
                                                        if (idx == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y)
                                                    }
                                                    close()
                                                }
                                            }
                                        }
                                        drawPath(path, color = Color(ov.fillColorArgb.toInt()))
                                        drawPath(path, color = Color(ov.strokeColorArgb.toInt()), style = Stroke(width = ov.strokeWidthPx))
                                    }
                                }
                                "polyline" -> {
                                    val linePts = RichKmzOverlayParser.simplifyForZoom(ov.outerRing, simulatedMapZoom)
                                    if (linePts.size >= 2) {
                                        val path = Path().apply {
                                            linePts.forEachIndexed { idx, p ->
                                                val o = project(p.lat, p.lng)
                                                if (idx == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y)
                                            }
                                        }
                                        drawPath(path, color = Color(ov.strokeColorArgb.toInt()), style = Stroke(width = ov.strokeWidthPx, cap = StrokeCap.Round))
                                    }
                                }
                                "point" -> {
                                    ov.outerRing.firstOrNull()?.let { p ->
                                        drawCircle(Color(ov.strokeColorArgb.toInt()), radius = 7f, center = project(p.lat, p.lng))
                                    }
                                }
                            }
                        }

                        // Asset Centerlines
                        for ((_, pts) in allRoadPolylines) {
                            val simp = RichKmzOverlayParser.simplifyForZoom(pts, simulatedMapZoom)
                            val path = Path().apply {
                                simp.forEachIndexed { idx, p ->
                                    val o = project(p.lat, p.lng)
                                    if (idx == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y)
                                }
                            }
                            drawPath(path, color = brand.mapBaseStroke, style = Stroke(width = 4f * canvasZoom.coerceAtMost(2.5f), cap = StrokeCap.Round))
                        }

                        // Work Sections
                        for (sec in state.sections) {
                            val roadPts = allRoadPolylines[sec.assetCode] ?: continue
                            val sliced = GeoCoordinateConverter.slicePolylineByMeters(roadPts, sec.fromM, sec.toM)
                            if (sliced.size < 2) continue
                            val col = workItemColor(sec.workItemKey, brand)
                            val path = Path().apply {
                                sliced.forEachIndexed { idx, p ->
                                    val o = project(p.lat, p.lng)
                                    if (idx == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y)
                                }
                            }
                            drawPath(path, color = col, style = Stroke(width = 8f * canvasZoom.coerceAtMost(2.5f), cap = StrokeCap.Round))
                        }

                        val zone = GeoCoordinateConverter.parseUtmZoneFromEpsg(state.activeProject.crsEpsg)
                        state.surveyPoints.take(250).forEach { sp ->
                            val g = GeoCoordinateConverter.utmToLatLng(sp.eastX, sp.northY, zone)
                            drawCircle(brand.gold, radius = 5f, center = project(g.lat, g.lng))
                        }

                        val activeLoc = if (state.gnssFix.isConnected && state.gnssFix.lat != 0.0) {
                            state.gnssFix.lat to state.gnssFix.lng
                        } else deviceLatLng
                        activeLoc?.let { (lat, lng) ->
                            val c = project(lat, lng)
                            drawCircle(brand.gpsSkyBlue.copy(alpha = 0.25f), radius = 22f, center = c)
                            drawCircle(brand.gpsSkyBlue, radius = 9f, center = c)
                            drawCircle(brand.pureWhite, radius = 4f, center = c)
                        }
                    }

                    if (allPoints.isEmpty()) {
                        Surface(
                            color = scheme.surface.copy(alpha = 0.94f),
                            border = BorderStroke(1.dp, scheme.outline),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.align(Alignment.Center).padding(24.dp)
                        ) {
                            Text(
                                "لم يتم ربط إحداثيات خطوط للطرق بعد. استورد ملف KMZ أو KML أو DXF لعرض مسارات المشروع هنا.",
                                color = scheme.onSurface,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                }
            }

            // Floating Map Controls: Layer Switcher, Compass Reset, Fullscreen Toggle
            Column(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.End
            ) {
                if (useGoogleMaps) {
                    SmallFloatingActionButton(
                        onClick = {
                            mapLayer = when (mapLayer) {
                                MapType.HYBRID -> MapType.SATELLITE
                                MapType.SATELLITE -> MapType.NORMAL
                                else -> MapType.HYBRID
                            }
                        },
                        shape = CircleShape,
                        containerColor = scheme.surface,
                        contentColor = scheme.onSurface,
                        elevation = FloatingActionButtonDefaults.elevation(4.dp),
                        modifier = Modifier.testTag("map_layer_toggle_button")
                    ) {
                        Icon(Icons.Rounded.Layers, contentDescription = "تبديل طبقة الخريطة")
                    }
                }
                SmallFloatingActionButton(
                    onClick = {
                        if (useGoogleMaps) {
                            scope.launch {
                                cameraPositionState.animate(
                                    CameraUpdateFactory.newCameraPosition(
                                        CameraPosition.Builder(cameraPositionState.position)
                                            .bearing(0f)
                                            .tilt(0f)
                                            .build()
                                    )
                                )
                            }
                        } else {
                            canvasZoom = 1f
                            canvasPanX = 0f
                            canvasPanY = 0f
                        }
                    },
                    shape = CircleShape,
                    containerColor = scheme.surface,
                    contentColor = brand.gold,
                    elevation = FloatingActionButtonDefaults.elevation(4.dp),
                    modifier = Modifier.testTag("map_compass_button")
                ) {
                    Icon(Icons.Rounded.Explore, contentDescription = "إعادة ضبط البوصلة والشمال")
                }
                SmallFloatingActionButton(
                    onClick = { onToggleFullscreen(!isFullscreen) },
                    shape = CircleShape,
                    containerColor = scheme.surface,
                    contentColor = scheme.onSurface,
                    elevation = FloatingActionButtonDefaults.elevation(4.dp),
                    modifier = Modifier.testTag("map_fullscreen_button")
                ) {
                    Icon(
                        imageVector = if (isFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                        contentDescription = if (isFullscreen) "إنهاء ملء الشاشة" else "ملء الشاشة"
                    )
                }
                if (canEdit) {
                    SmallFloatingActionButton(
                        onClick = {
                            quickAddDraft = QuickAddDraft(
                                assetCode = state.assets.firstOrNull()?.code ?: "SR1",
                                fromStationM = 0L
                            )
                        },
                        shape = CircleShape,
                        containerColor = scheme.primary,
                        contentColor = scheme.onPrimary,
                        elevation = FloatingActionButtonDefaults.elevation(4.dp),
                        modifier = Modifier.testTag("map_quick_add_section_button")
                    ) {
                        Icon(Icons.Rounded.AddRoad, contentDescription = "إضافة قطاع هنا")
                    }
                }
            }

            if (state.gnssFix.isConnected || state.gnssFix.isSimulationMode) {
                Surface(
                    color = scheme.surface.copy(alpha = 0.95f),
                    border = BorderStroke(1.dp, brand.gold),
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
                        Icon(Icons.Rounded.SatelliteAlt, contentDescription = null, tint = brand.gold)
                        Column {
                            Text(
                                text = state.gnssFix.connectedDeviceName + " (${state.gnssFix.fixQualityLabel})",
                                fontWeight = FontWeight.Bold,
                                color = scheme.onSurface
                            )
                            val ch = state.gnssFix.matchedChainageM?.let {
                                "${state.gnssFix.matchedAssetCode} • ${ChainageEngine.formatMetersToChainage(it, digitPref)}"
                            } ?: "خارج نطاق المحطات المسجلة"
                            Text(
                                text = "E=${"%.1f".format(Locale.US, state.gnssFix.easting)}  N=${"%.1f".format(Locale.US, state.gnssFix.northing)}  |  $ch",
                                color = scheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            }
        }
    }

    selectedFeature?.let { feat ->
        ModalBottomSheet(onDismissRequest = { selectedFeature = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(feat.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(feat.subtitle, style = MaterialTheme.typography.titleSmall, color = scheme.primary)
                Text(feat.details, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            selectedFeature = null
                            onNavigateToSections()
                        },
                        modifier = Modifier.weight(1f).testTag("map_feature_open_details_button")
                    ) {
                        Text("فتح التفاصيل")
                    }
                    OutlinedButton(
                        onClick = { selectedFeature = null },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("إغلاق")
                    }
                }
                Spacer(Modifier.height(14.dp))
            }
        }
    }

    quickAddDraft?.let { draft ->
        var roadCode by remember(draft) { mutableStateOf(draft.assetCode) }
        var companyName by remember(draft) { mutableStateOf(state.companies.firstOrNull()?.canonicalName ?: "عام") }
        var workItemKey by remember(draft) { mutableStateOf(state.workItems.firstOrNull()?.key ?: "form") }
        var fromStr by remember(draft) { mutableStateOf(draft.fromStationM.toString()) }
        var toStr by remember(draft) { mutableStateOf((draft.fromStationM + 100L).toString()) }
        var note by remember(draft) { mutableStateOf("أُضيف من الخريطة") }

        AlertDialog(
            onDismissRequest = { quickAddDraft = null },
            title = { Text("إضافة قطاع هنا", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = roadCode,
                        onValueChange = { roadCode = it },
                        label = { Text("كود الطريق / المحور") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = companyName,
                        onValueChange = { companyName = it },
                        label = { Text("الشركة المنفذة") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        state.workItems.take(4).forEach { wi ->
                            OutlinedButton(
                                onClick = { workItemKey = wi.key },
                                border = BorderStroke(1.dp, if (workItemKey == wi.key) brand.gold else scheme.outline)
                            ) {
                                Text(wi.labelAr.substringBefore(" ("))
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = fromStr,
                            onValueChange = { fromStr = it },
                            label = { Text("من محطة (م)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = toStr,
                            onValueChange = { toStr = it },
                            label = { Text("إلى محطة (م)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("ملاحظة") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.addOrUpdateSection(
                            assetCode = roadCode,
                            companyName = companyName,
                            workItemKey = workItemKey,
                            fromStr = fromStr,
                            toStr = toStr,
                            status = SectionStatus.DONE,
                            note = note
                        )
                        quickAddDraft = null
                    },
                    modifier = Modifier.testTag("map_confirm_add_section_button")
                ) { Text("حفظ القطاع") }
            },
            dismissButton = {
                TextButton(onClick = { quickAddDraft = null }) { Text("إلغاء") }
            }
        )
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
                            border = BorderStroke(1.dp, if (active) brand.gold else scheme.outline),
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

private fun unprojectCanvasPoint(
    tap: Offset,
    width: Float,
    height: Float,
    allPoints: List<Pair<Double, Double>>,
    zoom: Float,
    panX: Float,
    panY: Float
): Pair<Double, Double> {
    val minLat = allPoints.minOf { it.first }
    val maxLat = allPoints.maxOf { it.first }.coerceAtLeast(minLat + 0.002)
    val minLng = allPoints.minOf { it.second }
    val maxLng = allPoints.maxOf { it.second }.coerceAtLeast(minLng + 0.002)
    val pad = 48f
    val baseX = ((tap.x - panX - width / 2f) / zoom) + width / 2f
    val baseY = ((tap.y - panY - height / 2f) / zoom) + height / 2f
    val nx = ((baseX - pad) / (width - pad * 2f).coerceAtLeast(1f)).toDouble().coerceIn(0.0, 1.0)
    val ny = ((baseY - pad) / (height - pad * 2f).coerceAtLeast(1f)).toDouble().coerceIn(0.0, 1.0)
    val lng = minLng + nx * (maxLng - minLng)
    val lat = maxLat - ny * (maxLat - minLat)
    return lat to lng
}

private fun sectionFeature(
    sec: WorkSectionRecord,
    state: MainUiState,
    digitPref: com.example.domain.model.DigitPreference
): SelectedMapFeature {
    val itemLabel = state.workItems.firstOrNull { it.key == sec.workItemKey }?.labelAr ?: sec.workItemKey
    val rangeStr = "${ChainageEngine.formatMetersToChainage(sec.fromM, digitPref)} → ${ChainageEngine.formatMetersToChainage(sec.toM, digitPref)}"
    return SelectedMapFeature(
        title = "${sec.assetCode} • $itemLabel",
        subtitle = "الشركة: ${sec.companyName} (${SectionStatus.fromKey(sec.status).arabicLabel})",
        details = "المحطات: $rangeStr • التاريخ: ${sec.workDate}" + (sec.note?.let { "\nملاحظة: $it" } ?: "")
    )
}

private fun workItemColor(workItemKey: String, brand: com.example.ui.theme.BrandColors): Color =
    when (workItemKey) {
        "form" -> brand.subgradeBlue
        "g1" -> brand.gravel1Amber
        "g2" -> brand.gravel2Emerald
        else -> brand.materialViolet
    }

@Composable
private fun LegendDot(label: String, color: Color, textColor: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(modifier = Modifier.size(10.dp).background(color, RoundedCornerShape(3.dp)))
        Text(label, color = textColor, style = MaterialTheme.typography.bodySmall)
    }
}
