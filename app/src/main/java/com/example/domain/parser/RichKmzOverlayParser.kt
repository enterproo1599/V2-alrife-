package com.example.domain.parser

import com.example.domain.model.GeoPoint
import com.example.domain.model.MapOverlayRecord
import org.w3c.dom.Document
import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xml.sax.InputSource
import java.io.ByteArrayInputStream
import java.io.File
import java.io.StringReader
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipInputStream
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max

data class RichKmzParseOutput(
    val overlays: List<MapOverlayRecord> = emptyList(),
    val embeddedImages: Map<String, ByteArray> = emptyMap(),
    val unsupportedCount: Int = 0,
    val warnings: List<String> = emptyList()
)

private data class KmlStyleSpec(
    val lineColorArgb: Long = 0xFF2563EB,
    val lineWidth: Float = 4f,
    val polyColorArgb: Long = 0x442563EB,
    val polyFill: Boolean = true,
    val polyOutline: Boolean = true
)

object RichKmzOverlayParser {

    fun kmlColorToArgb(raw: String?, defaultColor: Long = 0xFF2563EB): Long {
        val hex = raw?.trim()?.removePrefix("#")?.lowercase(Locale.US) ?: return defaultColor
        if (hex.length != 8) return defaultColor
        val parsed = hex.toLongOrNull(16) ?: return defaultColor
        val aa = (parsed shr 24) and 0xFF
        val bb = (parsed shr 16) and 0xFF
        val gg = (parsed shr 8) and 0xFF
        val rr = parsed and 0xFF
        return (aa shl 24) or (rr shl 16) or (gg shl 8) or bb
    }

    fun parseKmzBytes(
        bytes: ByteArray,
        projectId: String,
        crsEpsg: String = "EPSG:32636"
    ): RichKmzParseOutput {
        val utmZone = GeoCoordinateConverter.parseUtmZoneFromEpsg(crsEpsg)
        var kmlText: String? = null
        val images = linkedMapOf<String, ByteArray>()

        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    val cleanName = entry.name.replace('\\', '/').trimStart('/')
                    if (cleanName.endsWith(".kml", ignoreCase = true) && kmlText == null) {
                        kmlText = zis.readBytes().toString(Charsets.UTF_8)
                    } else if (isImagePath(cleanName)) {
                        val imgBytes = zis.readBytes()
                        if (imgBytes.size <= 15_000_000) {
                            images[cleanName] = imgBytes
                        }
                    }
                }
                entry = zis.nextEntry
            }
        }
        val xml = kmlText ?: return RichKmzParseOutput(
            warnings = listOf("لم يتم العثور على ملف KML داخل الأرشيف")
        )
        return parseKmlText(xml, projectId, utmZone, images)
    }

    fun parseKmlText(
        kmlText: String,
        projectId: String,
        utmZone: Int = 36,
        embeddedImages: Map<String, ByteArray> = emptyMap()
    ): RichKmzParseOutput {
        val dbf = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
            isExpandEntityReferences = false
            runCatching { setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true) }
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        }
        val doc = runCatching {
            dbf.newDocumentBuilder().parse(InputSource(StringReader(kmlText)))
        }.getOrElse { err ->
            return RichKmzParseOutput(warnings = listOf("تعذر تحليل طبقات KML: ${err.localizedMessage}"))
        }
        doc.documentElement.normalize()
        return parseKmlDocument(doc, projectId, utmZone, embeddedImages)
    }

    internal fun parseKmlDocument(
        doc: Document,
        projectId: String,
        utmZone: Int,
        embeddedImages: Map<String, ByteArray> = emptyMap()
    ): RichKmzParseOutput {
        val styles = mutableMapOf<String, KmlStyleSpec>()
        val styleNodes = doc.getElementsByTagName("Style")
        for (i in 0 until styleNodes.length) {
            val el = styleNodes.item(i) as? Element ?: continue
            val id = el.getAttribute("id").trim()
            if (id.isNotBlank()) {
                styles["#$id"] = parseStyleElement(el)
            }
        }

        val styleMapNodes = doc.getElementsByTagName("StyleMap")
        for (i in 0 until styleMapNodes.length) {
            val sm = styleMapNodes.item(i) as? Element ?: continue
            val id = sm.getAttribute("id").trim()
            if (id.isBlank()) continue
            val pairs = directChildrenByTag(sm, "Pair")
            var resolvedStyle: KmlStyleSpec? = null
            for (pair in pairs) {
                val key = firstChildText(pair, "key").orEmpty().trim()
                val styleUrl = firstChildText(pair, "styleUrl").orEmpty().trim()
                if (key == "normal" && styleUrl.isNotBlank()) {
                    resolvedStyle = styles[styleUrl] ?: styles["#${styleUrl.removePrefix("#")}"]
                    break
                }
            }
            if (resolvedStyle != null) {
                styles["#$id"] = resolvedStyle
            }
        }

        val overlays = mutableListOf<MapOverlayRecord>()
        var unsupported = 0

        unsupported += doc.getElementsByTagName("NetworkLink").length
        unsupported += doc.getElementsByTagName("Model").length
        unsupported += doc.getElementsByTagName("Track").length
        unsupported += doc.getElementsByTagName("MultiTrack").length

        val placemarks = doc.getElementsByTagName("Placemark")
        for (i in 0 until placemarks.length) {
            val pm = placemarks.item(i) as? Element ?: continue
            val pmId = pm.getAttribute("id").ifBlank { "pm_${i}_${UUID.randomUUID().toString().take(6)}" }
            val name = firstChildText(pm, "name")?.trim().orEmpty().ifBlank { "معلم #${i + 1}" }
            val desc = firstChildText(pm, "description")?.trim()?.takeIf { it.isNotBlank() }

            val styleUrl = firstChildText(pm, "styleUrl")?.trim().orEmpty()
            val inlineStyleEl = directChildrenByTag(pm, "Style").firstOrNull()
            val style = when {
                inlineStyleEl != null -> parseStyleElement(inlineStyleEl)
                styleUrl.isNotBlank() -> styles[styleUrl] ?: styles["#${styleUrl.removePrefix("#")}"] ?: KmlStyleSpec()
                else -> KmlStyleSpec()
            }

            extractGeometries(pm, pmId, name, desc, style, projectId, utmZone, overlays)
        }

        val groundOverlays = doc.getElementsByTagName("GroundOverlay")
        for (i in 0 until groundOverlays.length) {
            val go = groundOverlays.item(i) as? Element ?: continue
            val goId = go.getAttribute("id").ifBlank { "go_${i}_${UUID.randomUUID().toString().take(6)}" }
            val name = firstChildText(go, "name")?.trim().orEmpty().ifBlank { "خلفية صورة #${i + 1}" }
            val iconEl = directChildrenByTag(go, "Icon").firstOrNull()
            val href = iconEl?.let { firstChildText(it, "href")?.trim()?.replace('\\', '/')?.trimStart('/') }
            val boxEl = directChildrenByTag(go, "LatLonBox").firstOrNull() ?: continue
            val north = firstChildText(boxEl, "north")?.toDoubleOrNull() ?: continue
            val south = firstChildText(boxEl, "south")?.toDoubleOrNull() ?: continue
            val east = firstChildText(boxEl, "east")?.toDoubleOrNull() ?: continue
            val west = firstChildText(boxEl, "west")?.toDoubleOrNull() ?: continue

            overlays.add(
                MapOverlayRecord(
                    id = "ov_${goId}",
                    projectId = projectId,
                    placemarkId = goId,
                    name = name,
                    geometryType = "ground_overlay",
                    groundImagePath = href,
                    north = north,
                    south = south,
                    east = east,
                    west = west
                )
            )
        }

        val warnings = mutableListOf<String>()
        if (unsupported > 0) {
            warnings.add("تم رصد $unsupported عنصر KML غير مدعوم مثل NetworkLink/Track وتم تخطيه بأمان.")
        }

        return RichKmzParseOutput(
            overlays = overlays,
            embeddedImages = embeddedImages,
            unsupportedCount = unsupported,
            warnings = warnings
        )
    }

    fun materializeGroundOverlayImages(
        targetDir: File,
        overlays: List<MapOverlayRecord>,
        embeddedImages: Map<String, ByteArray>
    ): List<MapOverlayRecord> {
        if (embeddedImages.isEmpty()) return overlays
        if (!targetDir.exists()) targetDir.mkdirs()

        return overlays.map { ov ->
            if (ov.geometryType != "ground_overlay" || ov.groundImagePath.isNullOrBlank()) {
                ov
            } else {
                val rel = ov.groundImagePath.trimStart('/')
                val bytes = embeddedImages[rel]
                    ?: embeddedImages.entries.firstOrNull { it.key.endsWith("/$rel", ignoreCase = true) || it.key.equals(rel, ignoreCase = true) }?.value
                if (bytes != null) {
                    val safeName = rel.replace("/", "_").replace(Regex("[^a-zA-Z0-9._-]"), "_")
                    val outFile = File(targetDir, "${ov.id}_$safeName")
                    outFile.writeBytes(bytes)
                    ov.copy(groundImagePath = outFile.absolutePath)
                } else {
                    ov
                }
            }
        }
    }

    fun simplifyForZoom(points: List<GeoPoint>, zoom: Float, isClosedPolygon: Boolean = false): List<GeoPoint> {
        if (points.size <= 3) return points
        val toleranceMeters = when {
            zoom < 9f -> 45.0
            zoom < 12f -> 15.0
            zoom < 14f -> 5.0
            zoom < 16f -> 1.5
            else -> 0.0
        }
        if (toleranceMeters <= 0.0) return points
        val simplified = simplifyDouglasPeucker(points, toleranceMeters)
        return if (isClosedPolygon && simplified.size < 3) points.take(3) else simplified
    }

    fun simplifyDouglasPeucker(points: List<GeoPoint>, toleranceMeters: Double): List<GeoPoint> {
        if (points.size <= 2 || toleranceMeters <= 0.0) return points
        val keep = BooleanArray(points.size)
        keep[0] = true
        keep[points.lastIndex] = true

        val refLatRad = Math.toRadians(points.first().lat)
        val metersPerLat = 111_320.0
        val metersPerLng = (111_320.0 * cos(refLatRad)).coerceAtLeast(1_000.0)

        fun toMeters(p: GeoPoint): Pair<Double, Double> =
            (p.lng * metersPerLng) to (p.lat * metersPerLat)

        fun perpDist(p: GeoPoint, a: GeoPoint, b: GeoPoint): Double {
            val (px, py) = toMeters(p)
            val (ax, ay) = toMeters(a)
            val (bx, by) = toMeters(b)
            val dx = bx - ax
            val dy = by - ay
            val len = hypot(dx, dy)
            if (len < 1e-6) return hypot(px - ax, py - ay)
            return kotlin.math.abs(dy * px - dx * py + bx * ay - by * ax) / len
        }

        fun recurse(start: Int, end: Int) {
            if (end <= start + 1) return
            var maxDist = -1.0
            var maxIdx = -1
            for (i in (start + 1) until end) {
                val d = perpDist(points[i], points[start], points[end])
                if (d > maxDist) {
                    maxDist = d
                    maxIdx = i
                }
            }
            if (maxDist > toleranceMeters && maxIdx != -1) {
                keep[maxIdx] = true
                recurse(start, maxIdx)
                recurse(maxIdx, end)
            }
        }

        recurse(0, points.lastIndex)
        return buildList {
            for (i in points.indices) {
                if (keep[i]) add(points[i])
            }
        }
    }

    private fun extractGeometries(
        container: Element,
        pmId: String,
        name: String,
        desc: String?,
        style: KmlStyleSpec,
        projectId: String,
        utmZone: Int,
        out: MutableList<MapOverlayRecord>
    ) {
        val children = container.childNodes
        for (i in 0 until children.length) {
            val el = children.item(i) as? Element ?: continue
            when (el.tagName) {
                "MultiGeometry" -> extractGeometries(el, pmId, name, desc, style, projectId, utmZone, out)
                "LineString" -> {
                    val coordRaw = firstChildText(el, "coordinates").orEmpty()
                    val pts = parseCoords(coordRaw, utmZone)
                    if (pts.size >= 2) {
                        out.add(
                            MapOverlayRecord(
                                id = "ov_${pmId}_${out.size}",
                                projectId = projectId,
                                placemarkId = pmId,
                                name = name,
                                geometryType = "polyline",
                                outerRing = pts,
                                strokeColorArgb = style.lineColorArgb,
                                strokeWidthPx = max(2f, style.lineWidth),
                                description = desc
                            )
                        )
                    }
                }
                "Polygon" -> {
                    val outerEl = directChildrenByTag(el, "outerBoundaryIs").firstOrNull()
                        ?.let { directChildrenByTag(it, "LinearRing").firstOrNull() }
                    val outerPts = outerEl?.let { parseCoords(firstChildText(it, "coordinates").orEmpty(), utmZone) }.orEmpty()
                    if (outerPts.size >= 3) {
                        val holes = directChildrenByTag(el, "innerBoundaryIs").mapNotNull { inner ->
                            val ringEl = directChildrenByTag(inner, "LinearRing").firstOrNull()
                            val holePts = ringEl?.let { parseCoords(firstChildText(it, "coordinates").orEmpty(), utmZone) }.orEmpty()
                            if (holePts.size >= 3) holePts else null
                        }
                        out.add(
                            MapOverlayRecord(
                                id = "ov_${pmId}_${out.size}",
                                projectId = projectId,
                                placemarkId = pmId,
                                name = name,
                                geometryType = "polygon",
                                outerRing = outerPts,
                                holes = holes,
                                strokeColorArgb = if (style.polyOutline) style.lineColorArgb else 0x00000000L,
                                fillColorArgb = if (style.polyFill) style.polyColorArgb else 0x00000000L,
                                strokeWidthPx = max(1.5f, style.lineWidth),
                                description = desc
                            )
                        )
                    }
                }
                "Point" -> {
                    val coordRaw = firstChildText(el, "coordinates").orEmpty()
                    val pts = parseCoords(coordRaw, utmZone)
                    if (pts.isNotEmpty()) {
                        out.add(
                            MapOverlayRecord(
                                id = "ov_${pmId}_${out.size}",
                                projectId = projectId,
                                placemarkId = pmId,
                                name = name,
                                geometryType = "point",
                                outerRing = listOf(pts.first()),
                                strokeColorArgb = style.lineColorArgb,
                                description = desc
                            )
                        )
                    }
                }
            }
        }
    }

    private fun parseStyleElement(el: Element): KmlStyleSpec {
        val lineStyle = directChildrenByTag(el, "LineStyle").firstOrNull()
        val polyStyle = directChildrenByTag(el, "PolyStyle").firstOrNull()
        val lineColor = kmlColorToArgb(lineStyle?.let { firstChildText(it, "color") }, 0xFF2563EB)
        val lineWidth = lineStyle?.let { firstChildText(it, "width")?.toFloatOrNull() } ?: 4f
        val polyColor = kmlColorToArgb(polyStyle?.let { firstChildText(it, "color") }, 0x442563EB)
        val fill = polyStyle?.let { firstChildText(it, "fill")?.trim() != "0" } ?: true
        val outline = polyStyle?.let { firstChildText(it, "outline")?.trim() != "0" } ?: true
        return KmlStyleSpec(lineColor, lineWidth, polyColor, fill, outline)
    }

    private fun parseCoords(raw: String, utmZone: Int): List<GeoPoint> =
        raw.trim().split(Regex("\\s+")).mapNotNull { token ->
            val parts = token.split(",")
            if (parts.size < 2) return@mapNotNull null
            val lon = parts[0].toDoubleOrNull() ?: return@mapNotNull null
            val lat = parts[1].toDoubleOrNull() ?: return@mapNotNull null
            val utm = GeoCoordinateConverter.latLngToUtm(lat, lon, utmZone)
            GeoPoint(lat = lat, lng = lon, easting = utm.easting, northing = utm.northing)
        }

    private fun directChildrenByTag(parent: Element, tagName: String): List<Element> {
        val out = mutableListOf<Element>()
        val children = parent.childNodes
        for (i in 0 until children.length) {
            val n = children.item(i)
            if (n.nodeType == Node.ELEMENT_NODE && n is Element && n.tagName == tagName) {
                out.add(n)
            }
        }
        return out
    }

    private fun firstChildText(parent: Element, tagName: String): String? =
        directChildrenByTag(parent, tagName).firstOrNull()?.textContent

    private fun isImagePath(name: String): Boolean {
        val l = name.lowercase(Locale.US)
        return l.endsWith(".png") || l.endsWith(".jpg") || l.endsWith(".jpeg") || l.endsWith(".webp")
    }
}
