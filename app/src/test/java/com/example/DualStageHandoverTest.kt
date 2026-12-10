package com.example

import com.example.domain.model.AssetRecord
import com.example.domain.model.BarcodeScanParser
import com.example.domain.model.DualStageHandoverEngine
import com.example.domain.model.InspectionRequestRecord
import com.example.domain.model.MapOverlayRecord
import com.example.domain.model.RequestStatus
import com.example.domain.model.SurveyPointRecord
import com.example.services.SitePhotoProcessor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DualStageHandoverTest {

    private fun sampleRequest() = InspectionRequestRecord(
        id = "req_1",
        projectId = "p1",
        memberUids = listOf("u1"),
        companyId = "co1",
        assetId = "asset_sr10",
        assetCode = "SR10",
        companyName = "الخليج",
        workItemKey = "g1",
        fromM = 0L,
        toM = 500L,
        requestedBy = "u_eng"
    )

    @Test
    fun dualStageApprovalRequiresBothVisualAndElevation() {
        val initial = sampleRequest()
        assertEquals(RequestStatus.PENDING.key, initial.status)

        // Visual approved alone keeps overall status pending
        val afterVisual = DualStageHandoverEngine.applyVisualReview(initial, approved = true, reviewerUid = "u_cons")
        assertEquals("approved", afterVisual.visualStatus)
        assertEquals("pending", afterVisual.elevationStatus)
        assertEquals(RequestStatus.PENDING.key, afterVisual.status)

        // Elevation approved second transitions overall status to accepted
        val afterBoth = DualStageHandoverEngine.applyElevationReview(
            afterVisual,
            approved = true,
            elevationPass = true,
            reviewerUid = "u_surv"
        )
        assertEquals("approved", afterBoth.elevationStatus)
        assertEquals(true, afterBoth.elevationPass)
        assertEquals(RequestStatus.ACCEPTED.key, afterBoth.status)

        // Rejection on either stage moves to needs_fix
        val rejectedElev = DualStageHandoverEngine.applyElevationReview(
            afterVisual,
            approved = false,
            elevationPass = false,
            reviewerUid = "u_surv"
        )
        assertEquals("rejected", rejectedElev.elevationStatus)
        assertEquals(RequestStatus.NEEDS_FIX.key, rejectedElev.status)
    }

    @Test
    fun elevationTolerancePassesWithin5CmAndFailsBeyond() {
        val req = sampleRequest()
        val ptsPass = listOf(
            SurveyPointRecord("1", "p1", listOf("u1"), "SR10", "P1", 229500.0, 3104200.0, 100.00, "BM_DESIGN"),
            SurveyPointRecord("2", "p1", listOf("u1"), "SR10", "P2", 229520.0, 3104220.0, 100.03, "CL"),
            SurveyPointRecord("3", "p1", listOf("u1"), "SR10", "P3", 229540.0, 3104240.0, 99.97, "EDGE")
        )
        val passRes = DualStageHandoverEngine.evaluateElevationTolerance(req, null, ptsPass)
        assertTrue(passRes.hasPoints)
        assertEquals(true, passRes.withinTolerance)

        val ptsFail = listOf(
            SurveyPointRecord("1", "p1", listOf("u1"), "SR10", "P1", 229500.0, 3104200.0, 100.00, "BM_DESIGN"),
            SurveyPointRecord("2", "p1", listOf("u1"), "SR10", "P2", 229520.0, 3104220.0, 100.18, "CL")
        )
        val failRes = DualStageHandoverEngine.evaluateElevationTolerance(req, null, ptsFail)
        assertTrue(failRes.hasPoints)
        assertEquals(false, failRes.withinTolerance)
    }

    @Test
    fun barcodeParserHandlesJsonPipeKeyValAndKmzOverlayLookup() {
        val jsonParsed = BarcodeScanParser.parse(
            """{"asset":"sr10","company":"عيسى","item":"g2","from":"0+100","to":"0+600","placemark":"pm_sr10"}"""
        )
        assertEquals("SR10", jsonParsed.assetCode)
        assertEquals("عيسى", jsonParsed.companyName)
        assertEquals("g2", jsonParsed.workItemKey)
        assertEquals("0+100", jsonParsed.fromStation)
        assertEquals("0+600", jsonParsed.toStation)
        assertEquals("pm_sr10", jsonParsed.placemarkId)

        val pipeParsed = BarcodeScanParser.parse("SR12|الريف المصرى|form|0+000|0+300|pm_12")
        assertEquals("SR12", pipeParsed.assetCode)
        assertEquals("الريف المصرى", pipeParsed.companyName)
        assertEquals("form", pipeParsed.workItemKey)
        assertEquals("pm_12", pipeParsed.placemarkId)

        val kvParsed = BarcodeScanParser.parse("ASSET=SR5;CO=الريف المصرى;ITEM=g1;FROM=1+000;TO=1+400;PM=pm_5")
        assertEquals("SR5", kvParsed.assetCode)
        assertEquals("g1", kvParsed.workItemKey)
        assertEquals("pm_5", kvParsed.placemarkId)

        val overlay = MapOverlayRecord(
            id = "ov1",
            projectId = "p1",
            placemarkId = "KMZ_PM_88",
            name = "SR88",
            geometryType = "linestring",
            outerRing = emptyList()
        )
        val asset = AssetRecord(
            id = "a88",
            projectId = "p1",
            memberUids = listOf("u1"),
            code = "SR88",
            kmzPlacemarkId = "KMZ_PM_88"
        )
        val rawMatch = BarcodeScanParser.parse("KMZ_PM_88", knownOverlays = listOf(overlay), knownAssets = listOf(asset))
        assertEquals("SR88", rawMatch.assetCode)
        assertEquals("KMZ_PM_88", rawMatch.placemarkId)

        val empty = BarcodeScanParser.parse("   ")
        assertNull(empty.assetCode)
    }

    @Test
    fun sitePhotoHelpersComputeDeterministicSha256AndExifDms() {
        val bytes = "site-photo-bytes".toByteArray()
        val h1 = SitePhotoProcessor.sha256Hex(bytes)
        val h2 = SitePhotoProcessor.sha256Hex(bytes)
        assertEquals(64, h1.length)
        assertEquals(h1, h2)
        assertFalse(h1 == SitePhotoProcessor.sha256Hex("other".toByteArray()))

        val dms = SitePhotoProcessor.decimalToExifDms(30.5)
        assertEquals("30/1,30/1,0/1000", dms)
    }
}
