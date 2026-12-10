package com.example.domain.model

import com.example.domain.parser.GeoCoordinateConverter
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.util.Locale
import kotlin.math.abs

data class ElevationCheckResult(
    val hasPoints: Boolean,
    val matchedPointsCount: Int,
    val minElev: Double?,
    val maxElev: Double?,
    val deltaMeters: Double?,
    val withinTolerance: Boolean?,
    val summaryAr: String
)

data class ScannedFieldPayload(
    val raw: String,
    val assetCode: String? = null,
    val companyName: String? = null,
    val workItemKey: String? = null,
    val fromStation: String? = null,
    val toStation: String? = null,
    val placemarkId: String? = null
)

object DualStageHandoverEngine {

    private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    private val geoAdapter = moshi.adapter<List<GeoPoint>>(
        Types.newParameterizedType(List::class.java, GeoPoint::class.java)
    )

    fun stageLabelAr(stageStatus: String, isElevation: Boolean = false): String = when (stageStatus.lowercase(Locale.US)) {
        "approved" -> if (isElevation) "مطابق مساحياً" else "معتمد بصرياً"
        "rejected" -> "مرفوض"
        else -> "قيد الانتظار"
    }

    fun computeCombinedStatus(visualStatus: String, elevationStatus: String): String {
        val v = visualStatus.lowercase(Locale.US)
        val e = elevationStatus.lowercase(Locale.US)
        return when {
            v == "rejected" || e == "rejected" -> RequestStatus.NEEDS_FIX.key
            v == "approved" && e == "approved" -> RequestStatus.ACCEPTED.key
            else -> RequestStatus.PENDING.key
        }
    }

    fun applyVisualReview(
        request: InspectionRequestRecord,
        approved: Boolean,
        reviewerUid: String
    ): InspectionRequestRecord {
        val newVisual = if (approved) "approved" else "rejected"
        val newStatus = computeCombinedStatus(newVisual, request.elevationStatus)
        return request.copy(
            visualStatus = newVisual,
            status = newStatus,
            reviewedBy = reviewerUid
        )
    }

    fun applyElevationReview(
        request: InspectionRequestRecord,
        approved: Boolean,
        elevationPass: Boolean,
        reviewerUid: String
    ): InspectionRequestRecord {
        val newElevation = if (approved && elevationPass) "approved" else "rejected"
        val newStatus = computeCombinedStatus(request.visualStatus, newElevation)
        return request.copy(
            elevationStatus = newElevation,
            elevationPass = elevationPass,
            status = newStatus,
            reviewedBy = reviewerUid
        )
    }

    fun applyCombinedReview(
        request: InspectionRequestRecord,
        newStatus: RequestStatus,
        reviewerUid: String
    ): InspectionRequestRecord {
        return when (newStatus) {
            RequestStatus.ACCEPTED -> request.copy(
                visualStatus = "approved",
                elevationStatus = "approved",
                elevationPass = request.elevationPass ?: true,
                status = RequestStatus.ACCEPTED.key,
                reviewedBy = reviewerUid
            )
            RequestStatus.REJECTED -> request.copy(
                visualStatus = "rejected",
                status = RequestStatus.REJECTED.key,
                reviewedBy = reviewerUid
            )
            RequestStatus.NEEDS_FIX -> request.copy(
                visualStatus = "rejected",
                status = RequestStatus.NEEDS_FIX.key,
                reviewedBy = reviewerUid
            )
            RequestStatus.PENDING -> request.copy(
                visualStatus = "pending",
                elevationStatus = "pending",
                elevationPass = null,
                status = RequestStatus.PENDING.key,
                reviewedBy = reviewerUid
            )
        }
    }

    fun evaluateElevationTolerance(
        request: InspectionRequestRecord,
        asset: AssetRecord?,
        surveyPoints: List<SurveyPointRecord>,
        crsEpsg: String = "EPSG:32636",
        toleranceMeters: Double = 0.05
    ): ElevationCheckResult {
        if (surveyPoints.isEmpty()) {
            return ElevationCheckResult(
                hasPoints = false,
                matchedPointsCount = 0,
                minElev = null,
                maxElev = null,
                deltaMeters = null,
                withinTolerance = null,
                summaryAr = "لا توجد نقاط مساحة مسجلة لهذا القطاع بعد"
            )
        }

        val normReqAsset = ChainageEngine.normalizeRoadCode(request.assetCode)
        val utmZone = GeoCoordinateConverter.parseUtmZoneFromEpsg(crsEpsg)
        val corridorSegment = asset?.geometryWgs84Json
            ?.let { runCatching { geoAdapter.fromJson(it).orEmpty() }.getOrNull() }
            ?.takeIf { it.size >= 2 }
            ?.let { GeoCoordinateConverter.slicePolylineByMeters(it, request.fromM, request.toM) }
            .orEmpty()

        val matched = surveyPoints.filter { pt ->
            val byAsset = !pt.assetCode.isNullOrBlank() &&
                ChainageEngine.normalizeRoadCode(pt.assetCode) == normReqAsset
            if (byAsset) return@filter true

            val wgs = GeoCoordinateConverter.utmToLatLng(pt.eastX, pt.northY, zone = utmZone)
            val nearRequestGps = request.gpsLat != null && request.gpsLng != null &&
                GeoCoordinateConverter.haversineMeters(request.gpsLat, request.gpsLng, wgs.lat, wgs.lng) <= 120.0
            val nearSegment = corridorSegment.any { gp ->
                GeoCoordinateConverter.haversineMeters(gp.lat, gp.lng, wgs.lat, wgs.lng) <= 80.0
            }
            nearRequestGps || nearSegment
        }

        val candidatePoints = matched.ifEmpty {
            surveyPoints.filter { pt ->
                !pt.assetCode.isNullOrBlank() &&
                    ChainageEngine.normalizeRoadCode(pt.assetCode) == normReqAsset
            }
        }

        if (candidatePoints.isEmpty()) {
            return ElevationCheckResult(
                hasPoints = false,
                matchedPointsCount = 0,
                minElev = null,
                maxElev = null,
                deltaMeters = null,
                withinTolerance = null,
                summaryAr = "لم تُطابق أي نقاط مساحة مسار ${request.assetCode}"
            )
        }

        val benchmarks = candidatePoints.filter {
            val c = it.code.orEmpty().uppercase(Locale.US)
            c.contains("BM") || c.contains("DESIGN") || c.contains("DES")
        }
        val measured = candidatePoints.filterNot { it in benchmarks }.ifEmpty { candidatePoints }

        val minZ = measured.minOf { it.elevZ }
        val maxZ = measured.maxOf { it.elevZ }
        val delta = if (benchmarks.isNotEmpty()) {
            val refZ = benchmarks.map { it.elevZ }.average()
            measured.maxOf { abs(it.elevZ - refZ) }
        } else {
            val meanZ = measured.map { it.elevZ }.average()
            measured.maxOf { abs(it.elevZ - meanZ) }
        }
        val pass = delta <= toleranceMeters
        val statusTxt = if (pass) "مطابق للتسامح" else "يتجاوز التسامح"
        val summary = "فحص ${candidatePoints.size} نقطة • فرق المنسوب ±${"%.3f".format(Locale.US, delta)} م (حد ±${"%.2f".format(Locale.US, toleranceMeters)} م) • $statusTxt"
        return ElevationCheckResult(
            hasPoints = true,
            matchedPointsCount = candidatePoints.size,
            minElev = minZ,
            maxElev = maxZ,
            deltaMeters = delta,
            withinTolerance = pass,
            summaryAr = summary
        )
    }

    fun findMatchingOverlay(
        assetCode: String,
        overlays: List<MapOverlayRecord>
    ): MapOverlayRecord? {
        if (overlays.isEmpty() || assetCode.isBlank()) return null
        val norm = ChainageEngine.normalizeRoadCode(assetCode)
        return overlays.firstOrNull { ov ->
            ov.placemarkId.equals(assetCode, ignoreCase = true) ||
                ChainageEngine.normalizeRoadCode(ov.name) == norm ||
                ChainageEngine.normalizeRoadCode(ov.name).contains(norm)
        }
    }
}

object BarcodeScanParser {

    private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    private val mapAdapter = moshi.adapter<Map<String, Any?>>(
        Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
    )

    fun parse(
        rawValue: String,
        knownOverlays: List<MapOverlayRecord> = emptyList(),
        knownAssets: List<AssetRecord> = emptyList()
    ): ScannedFieldPayload {
        val raw = rawValue.trim()
        if (raw.isBlank()) return ScannedFieldPayload(raw = raw)

        if (raw.startsWith("{") && raw.endsWith("}")) {
            runCatching {
                val obj = mapAdapter.fromJson(raw).orEmpty()
                fun str(vararg keys: String): String? = keys
                    .firstNotNullOfOrNull { k -> obj[k]?.toString()?.trim()?.takeIf { it.isNotBlank() } }
                val asset = str("asset", "road")
                val company = str("company")
                val item = str("item", "workItem")
                val from = str("from")
                val to = str("to")
                val pm = str("placemark", "placemarkId")
                return ScannedFieldPayload(
                    raw = raw,
                    assetCode = asset?.let { ChainageEngine.normalizeRoadCode(it) },
                    companyName = company?.let { ChainageEngine.normalizeCompanyName(it) },
                    workItemKey = item,
                    fromStation = from,
                    toStation = to,
                    placemarkId = pm
                )
            }
        }

        if ("|" in raw) {
            val parts = raw.split("|").map { it.trim() }
            return ScannedFieldPayload(
                raw = raw,
                assetCode = parts.getOrNull(0)?.takeIf { it.isNotBlank() }?.let { ChainageEngine.normalizeRoadCode(it) },
                companyName = parts.getOrNull(1)?.takeIf { it.isNotBlank() }?.let { ChainageEngine.normalizeCompanyName(it) },
                workItemKey = parts.getOrNull(2)?.takeIf { it.isNotBlank() },
                fromStation = parts.getOrNull(3)?.takeIf { it.isNotBlank() },
                toStation = parts.getOrNull(4)?.takeIf { it.isNotBlank() },
                placemarkId = parts.getOrNull(5)?.takeIf { it.isNotBlank() }
            )
        }

        if ("=" in raw && ";" in raw) {
            val map = raw.split(";")
                .mapNotNull { kv ->
                    val idx = kv.indexOf('=')
                    if (idx > 0) kv.substring(0, idx).trim().uppercase(Locale.US) to kv.substring(idx + 1).trim() else null
                }
                .toMap()
            return ScannedFieldPayload(
                raw = raw,
                assetCode = (map["ASSET"] ?: map["ROAD"])?.let { ChainageEngine.normalizeRoadCode(it) },
                companyName = (map["CO"] ?: map["COMPANY"])?.let { ChainageEngine.normalizeCompanyName(it) },
                workItemKey = map["ITEM"] ?: map["WORK_ITEM"],
                fromStation = map["FROM"],
                toStation = map["TO"],
                placemarkId = map["PM"] ?: map["PLACEMARK"]
            )
        }

        val overlayMatch = knownOverlays.firstOrNull {
            it.placemarkId.equals(raw, ignoreCase = true) ||
                it.name.equals(raw, ignoreCase = true)
        }
        val assetMatch = knownAssets.firstOrNull {
            it.kmzPlacemarkId.equals(raw, ignoreCase = true) ||
                it.code.equals(raw, ignoreCase = true)
        }
        return ScannedFieldPayload(
            raw = raw,
            assetCode = assetMatch?.code ?: overlayMatch?.name?.let { ChainageEngine.normalizeRoadCode(it) } ?: ChainageEngine.normalizeRoadCode(raw),
            placemarkId = overlayMatch?.placemarkId ?: assetMatch?.kmzPlacemarkId
        )
    }
}
