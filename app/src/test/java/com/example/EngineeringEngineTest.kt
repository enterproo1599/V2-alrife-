package com.example

import com.example.domain.model.AssetKind
import com.example.domain.model.AssetRecord
import com.example.domain.model.ChainageEngine
import com.example.domain.model.DigitPreference
import com.example.domain.model.GeoPoint
import com.example.domain.model.ProjectRecord
import com.example.domain.model.SectionStatus
import com.example.domain.model.WorkSectionRecord
import com.example.domain.parser.GeoCoordinateConverter
import com.example.domain.parser.KmzAudienceMode
import com.example.domain.parser.KmzGenerator
import com.example.domain.parser.SmartFileImporter
import com.example.domain.parser.WhatsAppChatParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale
import kotlin.math.abs

class EngineeringEngineTest {

    @Test
    fun chainageParsing_handlesStandardAndRtlFlipped() {
        assertEquals(7280L, ChainageEngine.parseChainageToMeters("7+280"))
        assertEquals(1500L, ChainageEngine.parseChainageToMeters("١+٥٠٠"))
        assertEquals(500L, ChainageEngine.parseChainageToMeters("500+0"))
        assertEquals(1000L, ChainageEngine.parseChainageToMeters("000+1"))
        assertEquals(2020L, ChainageEngine.parseChainageToMeters("020+2"))
        assertEquals("0+500", ChainageEngine.formatMetersToChainage(500L, DigitPreference.WESTERN))
    }

    @Test
    fun intervalUnion_preventsDoubleCountingAndDetectsOverlaps() {
        val len = ChainageEngine.unionLength(listOf(0L to 600L, 400L to 1000L, 1200L to 1500L))
        assertEquals(1300L, len)

        val s1 = WorkSectionRecord(id = "s1", assetCode = "SR10", companyName = "الخليج", workItemKey = "form", fromM = 0L, toM = 600L)
        val s2 = WorkSectionRecord(id = "s2", assetCode = "SR10", companyName = "الخليج", workItemKey = "form", fromM = 400L, toM = 1000L)
        val overlaps = ChainageEngine.detectOverlaps(listOf(s1, s2))
        assertEquals(1, overlaps.size)
        assertEquals(200L, overlaps.first().overlapMeters)
    }

    @Test
    fun whatsappParser_extractsRtlRoadsNegativeFillAndBasins() {
        val sampleChat = """
            ٢٦‏/٩‏/٢٠٢٦، ٧:٥٠ م - م كريم: استلام قطاع زلطية أولي SR10 / من 500+0 ل 000+1 / الخليج
            ٢٨‏/٩‏/٢٠٢٦، ٨:٢٢ م - En Amr Hussine: شركة الفرمـاوى / استلام قطاع (-0.25) / 0+940 إلى 1+020 / طريق MR2
            ٢٧‏/٩‏/٢٠٢٦، ١١:١٢ م - م كريم: تم استلام احواض 1-2-3 zone293 / العلا
        """.trimIndent()

        val parsed = WhatsAppChatParser.parseChatText(sampleChat)
        assertEquals(3, parsed.size)

        val road1 = parsed[0]
        assertEquals("SR10", road1.assetCode)
        assertEquals("g1", road1.workItemKey)
        assertEquals(500L, road1.fromM)
        assertEquals(1000L, road1.toM)
        assertEquals("الخليج", road1.companyName)

        val road2 = parsed[1]
        assertEquals("MR2", road2.assetCode)
        assertEquals("fill", road2.workItemKey)
        assertEquals(940L, road2.fromM)
        assertEquals(1020L, road2.toM)

        val basin = parsed[2]
        assertTrue(basin.isBasin)
        assertEquals("العلا", basin.companyName)
        assertEquals(3, basin.basinNumbers.size)
    }

    @Test
    fun geodesy_utmZone36RoundTripIsAccurate() {
        val lat = 28.055123
        val lng = 30.251456
        val utm = GeoCoordinateConverter.latLngToUtm(lat, lng, 36)
        val back = GeoCoordinateConverter.utmToLatLng(utm.easting, utm.northing, 36)
        assertTrue(abs(back.lat - lat) < 1e-5)
        assertTrue(abs(back.lng - lng) < 1e-5)
    }

    @Test
    fun kmzExportAndReimport_roundTripsCleanly() {
        val pts = listOf(
            GeoPoint(lat = 28.0500, lng = 30.2500),
            GeoPoint(lat = 28.0590, lng = 30.2500)
        )
        val asset = AssetRecord(
            id = "asset_SR1",
            projectId = "p1",
            code = "SR1",
            assetKind = AssetKind.ROAD.key,
            targetLengthM = 1000L,
            geometryWgs84Json = SmartFileImporter.serializePoints(pts)
        )
        val sec = WorkSectionRecord(
            id = "sec_1",
            projectId = "p1",
            assetId = "asset_SR1",
            assetCode = "SR1",
            companyName = "الخليج",
            workItemKey = "form",
            fromM = 0L,
            toM = 500L,
            status = SectionStatus.DONE.key,
            workDate = "2026-11-01",
            dedupHash = "abcd1234ef56"
        )
        val proj = ProjectRecord(id = "p1", name = "اختبار المسار")
        val kmzBytes = KmzGenerator.generateKmzBytes(
            project = proj,
            assets = listOf(asset),
            sections = listOf(sec),
            workItems = ChainageEngine.DEFAULT_ROAD_WORK_ITEMS,
            audienceMode = KmzAudienceMode.OFFICE_FULL
        )
        assertTrue(kmzBytes.isNotEmpty())

        val reimported = SmartFileImporter.importBytes(
            bytes = kmzBytes,
            fileNameHint = "test.kmz",
            projectId = "p1",
            memberUids = listOf("u1"),
            actorUid = "u1"
        )
        assertFalse(reimported.assets.isEmpty())
        assertEquals("SR1", reimported.assets.first().code)
        assertEquals(1, reimported.sections.size)
        assertEquals(500L, reimported.sections.first().toM)
    }

    @Test
    fun weightedProgress_neverProducesNaN() {
        val asset = AssetRecord(id = "a1", code = "SR1", targetLengthM = 1000L)
        val sec = WorkSectionRecord(
            id = "s1",
            assetCode = "SR1",
            companyName = "الأندلس",
            workItemKey = "form",
            fromM = 0L,
            toM = 1000L,
            status = SectionStatus.DONE.key
        )
        val (overall, summaries) = ChainageEngine.computeWeightedProgress(
            assets = listOf(asset),
            sections = listOf(sec),
            workItems = ChainageEngine.DEFAULT_ROAD_WORK_ITEMS
        )
        assertTrue(overall in 0.0..100.0)
        assertEquals(1, summaries.size)
        assertEquals(10.0, summaries.first().weightedPercent, 0.05)
    }

    @Test
    fun arabicLocale_keepsIsoDatesAndWesternChainagesClean() {
        val original = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("ar-EG"))
            assertEquals("7+050", ChainageEngine.formatMetersToChainage(7050L, DigitPreference.WESTERN))
            val parsed = WhatsAppChatParser.parseChatText(
                "استلام قطاع فرمة SR5 / من 0+000 إلى 0+400 / الفتح"
            )
            assertEquals(1, parsed.size)
            assertTrue(Regex("""\d{4}-\d{2}-\d{2}""").matches(parsed.first().workDate))
            val aid = ChainageEngine.assetIdFor("طريق 1 / SR-10")
            assertTrue(Regex("""^[a-zA-Z0-9_-]+$""").matches(aid))
            assertEquals(ChainageEngine.assetIdFor("sr 10"), ChainageEngine.assetIdFor("SR10"))
            assertEquals(ChainageEngine.assetIdFor("SR-10"), ChainageEngine.assetIdFor("SR10"))
            assertFalse(ChainageEngine.assetIdFor("طريق 1") == ChainageEngine.assetIdFor("مدق 1"))
            assertFalse(ChainageEngine.assetIdFor("أحواض الغربية") == ChainageEngine.assetIdFor("أحواض الشرقية"))
        } finally {
            Locale.setDefault(original)
        }
    }
}
