package com.example.domain.parser

import com.example.domain.model.AssetKind
import com.example.domain.model.AssetRecord
import com.example.domain.model.ChainageEngine
import com.example.domain.model.GeoPoint
import com.example.domain.model.InspectionRequestRecord
import com.example.domain.model.MapOverlayRecord
import com.example.domain.model.SectionStatus
import com.example.domain.model.SurveyPointRecord
import com.example.domain.model.WorkSectionRecord
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import org.w3c.dom.Element
import org.xml.sax.InputSource
import java.io.ByteArrayInputStream
import java.io.StringReader
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipInputStream
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.*

enum class DetectedFileType(val arabicLabel: String) {
    KMZ("أرشيف خريطة KMZ"),
    KML("خريطة KML"),
    DXF("ملف أوتوكاد DXF"),
    CSV_SECTIONS("جدول قطاعات CSV"),
    CSV_POINTS("نقاط مساحة CSV"),
    WHATSAPP_TXT("محادثة واتساب / تيليجرام TXT"),
    UNKNOWN("ملف نصي غير محدد")
}

data class SmartImportResult(
    val detectedType: DetectedFileType,
    val suggestedProjectName: String = "",
    val assets: List<AssetRecord> = emptyList(),
    val companies: List<String> = emptyList(),
    val sections: List<WorkSectionRecord> = emptyList(),
    val requests: List<InspectionRequestRecord> = emptyList(),
    val surveyPoints: List<SurveyPointRecord> = emptyList(),
    val overlays: List<MapOverlayRecord> = emptyList(),
    val embeddedImages: Map<String, ByteArray> = emptyMap(),
    val unsupportedOverlayCount: Int = 0,
    val warnings: List<String> = emptyList()
)

/**
 * Auto-detects file content (KMZ, KML, DXF C-ROAD polylines, CSV sections/points, WhatsApp .txt)
 * and extracts normalized roads, companies, executed intervals, and coordinates cleanly.
 */
object SmartFileImporter {

    private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    private val geoListType = Types.newParameterizedType(List::class.java, GeoPoint::class.java)
    private val geoAdapter = moshi.adapter<List<GeoPoint>>(geoListType)

    fun serializePoints(points: List<GeoPoint>): String = geoAdapter.toJson(points)

    fun deserializePoints(json: String): List<GeoPoint> =
        runCatching { geoAdapter.fromJson(json).orEmpty() }.getOrDefault(emptyList())

    fun importBytes(
        bytes: ByteArray,
        fileNameHint: String,
        projectId: String,
        memberUids: List<String>,
        actorUid: String,
        crsEpsg: String = "EPSG:32636"
    ): SmartImportResult {
        // 1. Sniff ZIP signature (KMZ)
        if (bytes.size >= 4 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()) {
            return parseKmzBytes(bytes, fileNameHint, projectId, memberUids, actorUid, crsEpsg)
        }
        val text = bytes.toString(Charsets.UTF_8).removePrefix("\uFEFF")
        return importText(text, fileNameHint, projectId, memberUids, actorUid, crsEpsg)
    }

    fun importText(
        text: String,
        fileNameHint: String,
        projectId: String,
        memberUids: List<String>,
        actorUid: String,
        crsEpsg: String = "EPSG:32636"
    ): SmartImportResult {
        val trimmed = text.trimStart()
        val utmZone = GeoCoordinateConverter.parseUtmZoneFromEpsg(crsEpsg)

        return when {
            trimmed.startsWith("<?xml", ignoreCase = true) || trimmed.contains("<kml", ignoreCase = true) ->
                parseKmlText(text, fileNameHint, projectId, memberUids, actorUid, utmZone, DetectedFileType.KML)

            trimmed.contains("SECTION") && trimmed.contains("LWPOLYLINE") ||
                fileNameHint.endsWith(".dxf", ignoreCase = true) ->
                parseDxfText(text, fileNameHint, projectId, memberUids, utmZone)

            looksLikeSectionsCsv(trimmed) ->
                parseSectionsCsv(text, projectId, memberUids, actorUid)

            looksLikePointsCsv(trimmed) ->
                parsePointsCsv(text, projectId, memberUids)

            else -> {
                val waEntries = WhatsAppChatParser.parseChatText(text)
                if (waEntries.isNotEmpty()) {
                    buildResultFromWhatsApp(waEntries, projectId, memberUids, actorUid)
                } else {
                    SmartImportResult(
                        detectedType = DetectedFileType.UNKNOWN,
                        warnings = listOf("لم يتم التعرف على صيغة الملف تلقائياً: $fileNameHint")
                    )
                }
            }
        }
    }

    private fun parseKmzBytes(
        bytes: ByteArray,
        fileNameHint: String,
        projectId: String,
        memberUids: List<String>,
        actorUid: String,
        crsEpsg: String
    ): SmartImportResult {
        val utmZone = GeoCoordinateConverter.parseUtmZoneFromEpsg(crsEpsg)
        val richOut = RichKmzOverlayParser.parseKmzBytes(bytes, projectId, crsEpsg)
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (entry.name.endsWith(".kml", ignoreCase = true)) {
                    val kmlText = zis.readBytes().toString(Charsets.UTF_8)
                    val base = parseKmlText(kmlText, fileNameHint, projectId, memberUids, actorUid, utmZone, DetectedFileType.KMZ)
                    val combinedWarnings = (base.warnings + richOut.warnings).distinct()
                    val filteredWarnings = if (base.assets.isEmpty() && richOut.overlays.isNotEmpty()) {
                        combinedWarnings.filterNot { it.contains("لم يتم العثور على مسارات خطوط") }
                    } else combinedWarnings
                    return base.copy(
                        overlays = richOut.overlays,
                        embeddedImages = richOut.embeddedImages,
                        unsupportedOverlayCount = richOut.unsupportedCount,
                        warnings = filteredWarnings
                    )
                }
                entry = zis.nextEntry
            }
        }
        return SmartImportResult(DetectedFileType.KMZ, warnings = listOf("لم يتم العثور على ملف doc.kml داخل أرشيف KMZ"))
    }

    private fun parseKmlText(
        kmlText: String,
        fileNameHint: String,
        projectId: String,
        memberUids: List<String>,
        actorUid: String,
        utmZone: Int,
        type: DetectedFileType
    ): SmartImportResult {
        val assetsMap = linkedMapOf<String, MutableList<GeoPoint>>()
        val sections = mutableListOf<WorkSectionRecord>()
        val companies = linkedSetOf<String>()
        var docName = fileNameHint.substringBeforeLast(".")

        val dbf = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
            isExpandEntityReferences = false
            runCatching { setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true) }
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        }
        val doc = runCatching {
            dbf.newDocumentBuilder().parse(InputSource(StringReader(kmlText)))
        }.getOrElse { err ->
            return SmartImportResult(
                detectedType = type,
                suggestedProjectName = docName,
                warnings = listOf("تعذر قراءة ملف KML/KMZ: ${err.localizedMessage ?: "صيغة XML غير صالحة"}")
            )
        }
        doc.documentElement.normalize()

        val docNodes = doc.getElementsByTagName("Document")
        if (docNodes.length > 0) {
            val docEl = docNodes.item(0) as? Element
            val children = docEl?.childNodes
            if (children != null) {
                for (i in 0 until children.length) {
                    val ch = children.item(i) as? Element
                    if (ch?.tagName == "name" && !ch.textContent.isNullOrBlank()) {
                        docName = ch.textContent.trim()
                        break
                    }
                }
            }
        }

        val placemarks = doc.getElementsByTagName("Placemark")
        for (i in 0 until placemarks.length) {
            val pm = placemarks.item(i) as? Element ?: continue
            val pmName = (pm.getElementsByTagName("name").item(0) as? Element)?.textContent?.trim().orEmpty()

            val extData = mutableMapOf<String, String>()
            val dataNodes = pm.getElementsByTagName("Data")
            for (d in 0 until dataNodes.length) {
                val el = dataNodes.item(d) as? Element ?: continue
                val key = el.getAttribute("name")
                val v = (el.getElementsByTagName("value").item(0) as? Element)?.textContent?.trim().orEmpty()
                if (key.isNotBlank()) extData[key] = v
            }
            val simpleNodes = pm.getElementsByTagName("SimpleData")
            for (d in 0 until simpleNodes.length) {
                val el = simpleNodes.item(d) as? Element ?: continue
                val key = el.getAttribute("name")
                if (key.isNotBlank()) extData[key] = el.textContent.orEmpty().trim()
            }

            val lineEls = pm.getElementsByTagName("LineString")
            val lineCoords = buildString {
                for (l in 0 until lineEls.length) {
                    val ls = lineEls.item(l) as? Element ?: continue
                    val coordEl = ls.getElementsByTagName("coordinates").item(0) as? Element
                    if (coordEl != null) append(" ").append(coordEl.textContent.orEmpty())
                }
            }

            val pts = parseKmlCoordString(lineCoords, utmZone)
            val extRoad = extData["road"].orEmpty()
            val extCompany = extData["company"].orEmpty()
            val extLayer = extData["layer"].orEmpty()
            val extFrom = extData["from"].orEmpty()
            val extTo = extData["to"].orEmpty()
            val extDate = extData["date"].orEmpty()

            if (extRoad.isNotBlank() && extFrom.isNotBlank() && extTo.isNotBlank()) {
                val roadCode = ChainageEngine.normalizeRoadCode(extRoad)
                val comp = ChainageEngine.normalizeCompanyName(extCompany)
                companies.add(comp)
                val fromM = ChainageEngine.parseChainageToMeters(extFrom) ?: 0L
                val toM = ChainageEngine.parseChainageToMeters(extTo) ?: 0L
                if (toM > fromM) {
                    sections.add(
                        WorkSectionRecord(
                            projectId = projectId,
                            memberUids = memberUids,
                            assetId = ChainageEngine.assetIdFor(roadCode),
                            assetCode = roadCode,
                            companyName = comp,
                            workItemKey = extLayer.ifBlank { "form" },
                            fromM = fromM,
                            toM = toM,
                            status = SectionStatus.DONE.key,
                            workDate = extDate.ifBlank { "2026-11-01" },
                            dedupHash = ChainageEngine.computeDedupHash(projectId, comp, roadCode, extLayer.ifBlank { "form" }, fromM, toM, extDate),
                            updatedBy = actorUid
                        )
                    )
                }
                if (pts.isNotEmpty() && !assetsMap.containsKey(roadCode)) {
                    assetsMap[roadCode] = pts.toMutableList()
                }
            } else if (pts.size >= 2) {
                val roadCode = ChainageEngine.normalizeRoadCode(pmName.ifBlank { "ROAD-${assetsMap.size + 1}" })
                val existing = assetsMap.getOrPut(roadCode) { mutableListOf() }
                existing.addAll(pts)
            }
        }

        val assetRecords = assetsMap.map { (code, pts) ->
            val len = GeoCoordinateConverter.polylineLengthMeters(pts).coerceAtLeast(100L)
            AssetRecord(
                id = ChainageEngine.assetIdFor(code),
                projectId = projectId,
                memberUids = memberUids,
                code = code,
                assetKind = AssetKind.ROAD.key,
                targetLengthM = len,
                geometryWgs84Json = serializePoints(pts)
            )
        }

        val richKml = if (type == DetectedFileType.KML) {
            RichKmzOverlayParser.parseKmlText(kmlText, projectId, utmZone)
        } else RichKmzParseOutput()

        val warningsList = buildList {
            if (assetRecords.isEmpty() && richKml.overlays.isEmpty()) {
                add("لم يتم العثور على مسارات خطوط LineString في الملف")
            }
            addAll(richKml.warnings)
        }

        return SmartImportResult(
            detectedType = type,
            suggestedProjectName = docName,
            assets = assetRecords,
            companies = companies.toList(),
            sections = sections,
            overlays = richKml.overlays,
            unsupportedOverlayCount = richKml.unsupportedCount,
            warnings = warningsList
        )
    }

    private fun parseKmlCoordString(raw: String, utmZone: Int): List<GeoPoint> {
        return raw.trim().split(Regex("\\s+")).mapNotNull { token ->
            val parts = token.split(",")
            if (parts.size < 2) return@mapNotNull null
            val lon = parts[0].toDoubleOrNull() ?: return@mapNotNull null
            val lat = parts[1].toDoubleOrNull() ?: return@mapNotNull null
            val utm = GeoCoordinateConverter.latLngToUtm(lat, lon, utmZone)
            GeoPoint(lat = lat, lng = lon, easting = utm.easting, northing = utm.northing)
        }
    }

    private fun parseDxfText(
        dxfText: String,
        fileNameHint: String,
        projectId: String,
        memberUids: List<String>,
        utmZone: Int
    ): SmartImportResult {
        val lines = dxfText.lines()
        val polylines = mutableListOf<Pair<String, List<DoubleArray>>>() // layer to list of [x, y, bulge]

        var sec: String? = null
        var nextSec = false
        var curType: String? = null
        var curLayer = ""
        var curClosed = false
        var curPts = mutableListOf<DoubleArray>()

        fun flush() {
            if (curType == "LWPOLYLINE" && curPts.size >= 2) {
                polylines.add(curLayer to curPts.toList())
            }
            curType = null
            curLayer = ""
            curClosed = false
            curPts = mutableListOf()
        }

        var idx = 0
        while (idx + 1 < lines.size) {
            val code = lines[idx].trim().toIntOrNull()
            val value = lines[idx + 1].trim()
            idx += 2
            if (code == null) continue
            when {
                code == 0 -> {
                    flush()
                    when (value) {
                        "SECTION" -> nextSec = true
                        "ENDSEC" -> sec = null
                        else -> if (sec == "ENTITIES") curType = value
                    }
                }
                nextSec && code == 2 -> {
                    sec = value
                    nextSec = false
                }
                curType == "LWPOLYLINE" -> when (code) {
                    8 -> curLayer = value
                    70 -> curClosed = ((value.toIntOrNull() ?: 0) and 1) == 1
                    10 -> curPts.add(doubleArrayOf(value.toDoubleOrNull() ?: 0.0, 0.0, 0.0))
                    20 -> if (curPts.isNotEmpty()) curPts.last()[1] = value.toDoubleOrNull() ?: 0.0
                    42 -> if (curPts.isNotEmpty()) curPts.last()[2] = value.toDoubleOrNull() ?: 0.0
                }
            }
        }
        flush()

        val roadLines = polylines.filter { it.first.equals("C-ROAD", ignoreCase = true) }
            .ifEmpty { polylines }

        val assets = roadLines.mapIndexed { i, (layer, rawPts) ->
            val sampledUtm = sampleDxfBulges(rawPts)
            val wgsPoints = sampledUtm.map { (ex, ny) ->
                if (ex in -180.0..180.0 && ny in -90.0..90.0) {
                    GeoCoordinateConverter.latLngToUtm(ny, ex, utmZone)
                } else {
                    GeoCoordinateConverter.utmToLatLng(ex, ny, utmZone)
                }
            }
            val code = "DXF-${i + 1}"
            val len = GeoCoordinateConverter.polylineLengthMeters(wgsPoints).coerceAtLeast(10L)
            AssetRecord(
                id = "asset_dxf_${i + 1}",
                projectId = projectId,
                memberUids = memberUids,
                code = code,
                assetKind = AssetKind.ROAD.key,
                targetLengthM = len,
                zone = layer,
                geometryWgs84Json = serializePoints(wgsPoints)
            )
        }

        return SmartImportResult(
            detectedType = DetectedFileType.DXF,
            suggestedProjectName = fileNameHint.substringBeforeLast("."),
            assets = assets,
            warnings = if (assets.isEmpty()) listOf("لم يتم العثور على مسارات LWPOLYLINE في ملف DXF") else emptyList()
        )
    }

    private fun sampleDxfBulges(pts: List<DoubleArray>, stepMeters: Double = 5.0): List<Pair<Double, Double>> {
        val out = mutableListOf<Pair<Double, Double>>()
        for (i in 0 until pts.size - 1) {
            val (x1, y1, b) = pts[i]
            val (x2, y2, _) = pts[i + 1]
            if (i == 0) out.add(x1 to y1)
            if (abs(b) < 1e-6) {
                out.add(x2 to y2)
                continue
            }
            val d = hypot(x2 - x1, y2 - y1).coerceAtLeast(1e-6)
            val th = 4.0 * atan(b)
            val r = d / (2.0 * sin(th / 2.0))
            val mx = (x1 + x2) / 2.0
            val my = (y1 + y2) / 2.0
            val h = r * cos(th / 2.0)
            val nx = -(y2 - y1) / d
            val ny = (x2 - x1) / d
            val cx = mx - nx * h
            val cy = my - ny * h
            val a1 = atan2(y1 - cy, x1 - cx)
            val k = max(2, (abs(r * th) / stepMeters).toInt())
            for (j in 1..k) {
                val a = a1 + th * j / k
                out.add((cx + abs(r) * cos(a)) to (cy + abs(r) * sin(a)))
            }
            out[out.lastIndex] = x2 to y2
        }
        return out
    }

    private fun looksLikeSectionsCsv(trimmed: String): Boolean {
        val firstLine = trimmed.lineSequence().firstOrNull().orEmpty().lowercase(Locale.US)
        return firstLine.contains("company") && firstLine.contains("road") && firstLine.contains("from")
    }

    private fun looksLikePointsCsv(trimmed: String): Boolean {
        val firstLine = trimmed.lineSequence().firstOrNull().orEmpty().lowercase(Locale.US)
        return (firstLine.contains("east") || firstLine.contains("x")) &&
            (firstLine.contains("north") || firstLine.contains("y"))
    }

    private fun parseSectionsCsv(
        csvText: String,
        projectId: String,
        memberUids: List<String>,
        actorUid: String
    ): SmartImportResult {
        val lines = csvText.lines().filter { it.isNotBlank() }
        if (lines.size < 2) return SmartImportResult(DetectedFileType.CSV_SECTIONS, warnings = listOf("الملف فارغ"))

        val header = lines.first().split(",").map { it.trim().lowercase(Locale.US) }
        val idxCo = header.indexOfFirst { it.contains("company") }.coerceAtLeast(0)
        val idxRoad = header.indexOfFirst { it.contains("road") || it.contains("asset") }.coerceAtLeast(1)
        val idxLayer = header.indexOfFirst { it.contains("layer") || it.contains("item") }.coerceAtLeast(2)
        val idxFrom = header.indexOfFirst { it == "from" }.coerceAtLeast(3)
        val idxTo = header.indexOfFirst { it == "to" }.coerceAtLeast(4)
        val idxDate = header.indexOfFirst { it.contains("date") }.coerceAtLeast(5)
        val idxNote = header.indexOfFirst { it.contains("note") }

        val companies = linkedSetOf<String>()
        val roadMaxM = linkedMapOf<String, Long>()
        val sections = mutableListOf<WorkSectionRecord>()
        val warnings = mutableListOf<String>()

        for (lineNo in 1 until lines.size) {
            val cols = lines[lineNo].split(",")
            if (cols.size <= idxTo) continue
            val comp = ChainageEngine.normalizeCompanyName(cols.getOrElse(idxCo) { "" })
            val road = ChainageEngine.normalizeRoadCode(cols.getOrElse(idxRoad) { "" })
            val layer = cols.getOrElse(idxLayer) { "form" }.trim().lowercase(Locale.US)
            val fromM = ChainageEngine.parseChainageToMeters(cols.getOrElse(idxFrom) { "" })
            val toM = ChainageEngine.parseChainageToMeters(cols.getOrElse(idxTo) { "" })
            val date = cols.getOrElse(idxDate) { "2026-11-01" }.trim()
            val note = if (idxNote >= 0) cols.getOrElse(idxNote) { "" }.trim() else ""

            if (road.isBlank() || fromM == null || toM == null) {
                warnings.add("سطر ${lineNo + 1}: بيانات محطة غير مكتملة")
                continue
            }
            val lo = minOf(fromM, toM)
            val hi = maxOf(fromM, toM)
            companies.add(comp)
            roadMaxM[road] = maxOf(roadMaxM[road] ?: 0L, hi)

            val normNote = ChainageEngine.normalizeArabicText(note)
            val status = when {
                normNote.contains("صيانه") -> SectionStatus.MAINTENANCE.key
                normNote.contains("تعديل") || normNote.contains("رفض") -> SectionStatus.NEEDS_FIX.key
                normNote.contains("تشوين") || normNote.contains("توريد") -> SectionStatus.DELIVERED_ONLY.key
                else -> SectionStatus.DONE.key
            }

            sections.add(
                WorkSectionRecord(
                    projectId = projectId,
                    memberUids = memberUids,
                    assetId = ChainageEngine.assetIdFor(road),
                    assetCode = road,
                    companyName = comp,
                    workItemKey = layer,
                    fromM = lo,
                    toM = hi,
                    status = status,
                    workDate = date,
                    dedupHash = ChainageEngine.computeDedupHash(projectId, comp, road, layer, lo, hi, date),
                    confidence = if (note.contains("تأكيد")) "needs_confirmation" else "high",
                    note = note.ifBlank { null },
                    updatedBy = actorUid
                )
            )
        }

        val assets = roadMaxM.map { (code, maxEnd) ->
            AssetRecord(
                id = ChainageEngine.assetIdFor(code),
                projectId = projectId,
                memberUids = memberUids,
                code = code,
                assetKind = AssetKind.ROAD.key,
                targetLengthM = maxEnd.coerceAtLeast(1000L)
            )
        }

        return SmartImportResult(
            detectedType = DetectedFileType.CSV_SECTIONS,
            assets = assets,
            companies = companies.toList(),
            sections = sections,
            warnings = warnings.take(10)
        )
    }

    private fun parsePointsCsv(
        csvText: String,
        projectId: String,
        memberUids: List<String>
    ): SmartImportResult {
        val lines = csvText.lines().filter { it.isNotBlank() }
        val points = mutableListOf<SurveyPointRecord>()
        for (i in 1 until lines.size) {
            val c = lines[i].split(",").map { it.trim() }
            if (c.size < 4) continue
            val e = c[1].toDoubleOrNull() ?: continue
            val n = c[2].toDoubleOrNull() ?: continue
            val z = c.getOrNull(3)?.toDoubleOrNull() ?: 0.0
            points.add(
                SurveyPointRecord(
                    projectId = projectId,
                    memberUids = memberUids,
                    pointNo = c[0].ifBlank { "P$i" },
                    eastX = e,
                    northY = n,
                    elevZ = z,
                    code = c.getOrNull(4)?.ifBlank { null },
                    source = "csv"
                )
            )
        }
        return SmartImportResult(DetectedFileType.CSV_POINTS, surveyPoints = points)
    }

    private fun buildResultFromWhatsApp(
        entries: List<ParsedWhatsAppEntry>,
        projectId: String,
        memberUids: List<String>,
        actorUid: String
    ): SmartImportResult {
        val companies = entries.map { it.companyName }.filter { it.isNotBlank() }.distinct()
        val roadMaxM = linkedMapOf<String, Pair<Long, Boolean>>()
        val sections = mutableListOf<WorkSectionRecord>()
        val requests = mutableListOf<InspectionRequestRecord>()

        for ((index, e) in entries.withIndex()) {
            val assetId = ChainageEngine.assetIdFor(e.assetCode)
            val prev = roadMaxM[e.assetCode]
            roadMaxM[e.assetCode] = maxOf(prev?.first ?: 0L, e.toM) to e.isBasin

            val sec = WorkSectionRecord(
                id = "wa_sec_${index}_${UUID.randomUUID().toString().take(8)}",
                projectId = projectId,
                memberUids = memberUids,
                assetId = assetId,
                assetCode = e.assetCode,
                companyName = e.companyName,
                workItemKey = e.workItemKey,
                fromM = e.fromM,
                toM = e.toM,
                volumeOrCount = if (e.isBasin) e.basinNumbers.size.toDouble() else null,
                status = e.status,
                workDate = e.workDate,
                dedupHash = ChainageEngine.computeDedupHash(projectId, e.companyName, e.assetCode, e.workItemKey, e.fromM, e.toM, e.workDate),
                confidence = e.confidence,
                note = e.note.ifBlank { null },
                updatedBy = actorUid
            )
            sections.add(sec)

            requests.add(
                InspectionRequestRecord(
                    id = "wa_req_${index}_${UUID.randomUUID().toString().take(8)}",
                    projectId = projectId,
                    memberUids = memberUids,
                    assetId = assetId,
                    assetCode = e.assetCode,
                    companyName = e.companyName,
                    workItemKey = e.workItemKey,
                    fromM = e.fromM,
                    toM = e.toM,
                    status = e.requestStatus,
                    notes = e.note.ifBlank { e.rawMessage.take(180) },
                    requestedBy = actorUid,
                    reviewedBy = actorUid
                )
            )
        }

        val assets = roadMaxM.map { (code, pair) ->
            AssetRecord(
                id = ChainageEngine.assetIdFor(code),
                projectId = projectId,
                memberUids = memberUids,
                code = code,
                assetKind = if (pair.second) AssetKind.BASIN.key else AssetKind.ROAD.key,
                targetLengthM = pair.first.coerceAtLeast(100L)
            )
        }

        return SmartImportResult(
            detectedType = DetectedFileType.WHATSAPP_TXT,
            assets = assets,
            companies = companies,
            sections = sections,
            requests = requests
        )
    }
}
