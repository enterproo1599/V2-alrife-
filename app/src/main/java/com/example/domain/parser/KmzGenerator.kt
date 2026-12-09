package com.example.domain.parser

import com.example.domain.model.AssetRecord
import com.example.domain.model.ChainageEngine
import com.example.domain.model.DigitPreference
import com.example.domain.model.ProjectRecord
import com.example.domain.model.SectionStatus
import com.example.domain.model.WorkItemSpec
import com.example.domain.model.WorkSectionRecord
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

enum class KmzAudienceMode(val arabicLabel: String) {
    OFFICE_FULL("المكتب الاستشاري الكامل (كل الشركات والمحطات)"),
    FIELD_ENGINEER("مهندس الموقع (الشبكة + المحطات + المتبقي)"),
    SINGLE_COMPANY("شركة مقاولات محددة فقط")
}

/**
 * Generates Google Earth compatible .kmz files mirroring build_kmz.py:
 * - radioFolder per company
 * - KML LineStyles per work layer (form blue, g1 amber, g2 green, base grey)
 * - Station placemarks with RTL balloon tables & ExtendedData
 */
object KmzGenerator {

    fun generateKmzBytes(
        project: ProjectRecord,
        assets: List<AssetRecord>,
        sections: List<WorkSectionRecord>,
        workItems: List<WorkItemSpec>,
        audienceMode: KmzAudienceMode = KmzAudienceMode.OFFICE_FULL,
        filterCompany: String? = null
    ): ByteArray {
        val kml = buildKmlString(project, assets, sections, workItems, audienceMode, filterCompany)
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry("doc.kml"))
            zos.write(kml.toByteArray(Charsets.UTF_8))
            zos.closeEntry()
        }
        return baos.toByteArray()
    }

    private fun buildKmlString(
        project: ProjectRecord,
        assets: List<AssetRecord>,
        sections: List<WorkSectionRecord>,
        workItems: List<WorkItemSpec>,
        audienceMode: KmzAudienceMode,
        filterCompany: String?
    ): String {
        val sb = StringBuilder()
        val today = SimpleDateFormat("dd/MM/yyyy", Locale.US).format(Date())
        val items = workItems.ifEmpty { ChainageEngine.DEFAULT_ROAD_WORK_ITEMS }
        val filteredSections = when {
            audienceMode == KmzAudienceMode.SINGLE_COMPANY && !filterCompany.isNullOrBlank() ->
                sections.filter { it.companyName == filterCompany }
            else -> sections
        }.filter { it.status == SectionStatus.DONE.key }

        val companies = filteredSections.map { it.companyName }.distinct().ifEmpty { listOf("عام") }

        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        sb.append("<kml xmlns=\"http://www.opengis.net/kml/2.2\"><Document>\n")
        sb.append("<name>${esc(project.name)}</name><open>1</open>\n")

        // Layer styles (aabbggrr)
        sb.append("<Style id=\"L_base\"><LineStyle><color>99aaaaaa</color><width>3</width></LineStyle></Style>\n")
        sb.append("<Style id=\"L_form\"><LineStyle><color>ffeb6325</color><width>5</width></LineStyle></Style>\n")
        sb.append("<Style id=\"L_g1\"><LineStyle><color>ff0677d9</color><width>5</width></LineStyle></Style>\n")
        sb.append("<Style id=\"L_g2\"><LineStyle><color>ff699605</color><width>6</width></LineStyle></Style>\n")
        sb.append("<Style id=\"L_other\"><LineStyle><color>ff269bd9</color><width>5</width></LineStyle></Style>\n")
        sb.append("<Style id=\"folder_radio\"><ListStyle><listItemType>radioFolder</listItemType></ListStyle></Style>\n")

        // Project info placemark
        val firstCoord = assets.firstOrNull()?.let { SmartFileImporter.deserializePoints(it.geometryWgs84Json).firstOrNull() }
        val centerLon = firstCoord?.lng ?: 30.25
        val centerLat = firstCoord?.lat ?: 28.05
        val totalKm = assets.sumOf { it.targetLengthM } / 1000.0
        val infoBody = buildString {
            append("<div dir='rtl' style='font-family:Tahoma,Arial;min-width:280px'>")
            append("<h3>${esc(project.name)}</h3>")
            append("<b>العميل:</b> ${esc(project.clientName)}<br/>")
            append("<b>الاستشاري:</b> ${esc(project.consultantName)}<br/>")
            append("<b>المهندس:</b> ${esc(project.engineerCredit)} (${esc(project.contactPhone)})<br/>")
            append("<b>إجمالي الأطوال:</b> ${"%.2f".format(Locale.US, totalKm)} كم | <b>تاريخ التوليد:</b> $today")
            append("</div>")
        }
        sb.append("<Folder><name>معلومات المشروع</name><Placemark><name>${esc(project.name)}</name>")
        sb.append("<description><![CDATA[$infoBody]]></description>")
        sb.append("<Point><coordinates>$centerLon,$centerLat,0</coordinates></Point></Placemark></Folder>\n")

        // Base Reference Network
        sb.append("<Folder><name>الشبكة المرجعية (${assets.size})</name><open>0</open>\n")
        val assetPointsMap = mutableMapOf<String, List<com.example.domain.model.GeoPoint>>()
        for (asset in assets) {
            val pts = SmartFileImporter.deserializePoints(asset.geometryWgs84Json)
            assetPointsMap[asset.code] = pts
            if (pts.size >= 2) {
                val coordStr = pts.joinToString(" ") { "%.7f,%.7f,0".format(Locale.US, it.lng, it.lat) }
                sb.append("<Placemark><name>${esc(asset.code)}</name><styleUrl>#L_base</styleUrl>")
                sb.append("<LineString><tessellate>1</tessellate><coordinates>$coordStr</coordinates></LineString></Placemark>\n")
            }
        }
        sb.append("</Folder>\n")

        // Companies Folder (radioFolder)
        sb.append("<Folder><name>الشركات والقطاعات</name><open>1</open><styleUrl>#folder_radio</styleUrl>\n")
        for ((cIdx, co) in companies.withIndex()) {
            val coSecs = filteredSections.filter { it.companyName == co }
            val coRoads = coSecs.map { it.assetCode }.distinct()
            val vis = if (cIdx == 0) 1 else 0
            sb.append("<Folder><name>${esc(co)} (${coRoads.size})</name><visibility>$vis</visibility>\n")
            for (rid in coRoads) {
                sb.append("<Folder><name>${esc(rid)}</name><visibility>1</visibility>\n")
                val roadPts = assetPointsMap[rid].orEmpty()
                val roadSecs = coSecs.filter { it.assetCode == rid }.sortedBy { it.fromM }
                for (sec in roadSecs) {
                    val sliced = GeoCoordinateConverter.slicePolylineByMeters(roadPts, sec.fromM, sec.toM)
                    if (sliced.size < 2) continue
                    val style = when (sec.workItemKey) {
                        "form" -> "#L_form"
                        "g1" -> "#L_g1"
                        "g2" -> "#L_g2"
                        else -> "#L_other"
                    }
                    val itemLabel = items.firstOrNull { it.key == sec.workItemKey }?.labelAr ?: sec.workItemKey
                    val fromStr = ChainageEngine.formatMetersToChainage(sec.fromM, DigitPreference.WESTERN)
                    val toStr = ChainageEngine.formatMetersToChainage(sec.toM, DigitPreference.WESTERN)
                    val coordStr = sliced.joinToString(" ") { "%.7f,%.7f,0".format(Locale.US, it.lng, it.lat) }
                    sb.append("<Placemark><name>$fromStr → $toStr</name><styleUrl>$style</styleUrl>")
                    sb.append("<description><![CDATA[<div dir='rtl'><b>$rid | ${esc(itemLabel)}</b><br/>الشركة: ${esc(co)}<br/>من: $fromStr إلى: $toStr<br/>التاريخ: ${esc(sec.workDate)}</div>]]></description>")
                    sb.append("<ExtendedData>")
                    sb.append("<Data name='company'><value>${esc(co)}</value></Data>")
                    sb.append("<Data name='road'><value>${esc(rid)}</value></Data>")
                    sb.append("<Data name='layer'><value>${esc(sec.workItemKey)}</value></Data>")
                    sb.append("<Data name='from'><value>$fromStr</value></Data>")
                    sb.append("<Data name='to'><value>$toStr</value></Data>")
                    sb.append("<Data name='date'><value>${esc(sec.workDate)}</value></Data>")
                    sb.append("</ExtendedData>")
                    sb.append("<LineString><tessellate>1</tessellate><coordinates>$coordStr</coordinates></LineString></Placemark>\n")
                }
                sb.append("</Folder>\n")
            }
            sb.append("</Folder>\n")
        }
        sb.append("</Folder>\n")

        // Station markers for Office & Field Engineer modes
        if (audienceMode != KmzAudienceMode.SINGLE_COMPANY) {
            sb.append("<Folder><name>المحطات (Stations)</name><open>0</open>\n")
            for (asset in assets) {
                val pts = assetPointsMap[asset.code].orEmpty()
                if (pts.isEmpty()) continue
                val startPt = pts.first()
                sb.append("<Placemark><name>${esc(asset.code)} 0+000</name>")
                sb.append("<Point><coordinates>${"%.7f".format(Locale.US, startPt.lng)},${"%.7f".format(Locale.US, startPt.lat)},0</coordinates></Point></Placemark>\n")
            }
            sb.append("</Folder>\n")
        }

        sb.append("</Document></kml>")
        return sb.toString()
    }

    private fun esc(s: String): String = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")
}
