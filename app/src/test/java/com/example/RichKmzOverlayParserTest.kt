package com.example

import com.example.domain.model.GeoPoint
import com.example.domain.parser.GeoCoordinateConverter
import com.example.domain.parser.RichKmzOverlayParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class RichKmzOverlayParserTest {

    @Test
    fun kmlColorToArgb_convertsAabbggrrToArgb() {
        assertEquals(0xFFFF8800L, RichKmzOverlayParser.kmlColorToArgb("ff0088ff"))
        assertEquals(0x80112233L, RichKmzOverlayParser.kmlColorToArgb("#80332211"))
    }

    @Test
    fun parseKmlText_handlesStyleMapPolygonHolesMultiGeometryAndUnsupported() {
        val kml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <kml xmlns="http://www.opengis.net/kml/2.2">
              <Document>
                <Style id="roadNorm">
                  <LineStyle><color>ff0000ff</color><width>5.5</width></LineStyle>
                  <PolyStyle><color>8000ff00</color><fill>1</fill><outline>1</outline></PolyStyle>
                </Style>
                <StyleMap id="roadMap">
                  <Pair><key>normal</key><styleUrl>#roadNorm</styleUrl></Pair>
                </StyleMap>
                <NetworkLink><name>External</name></NetworkLink>
                <Placemark id="pm_poly">
                  <name>حوض تخزين</name>
                  <styleUrl>#roadMap</styleUrl>
                  <MultiGeometry>
                    <Polygon>
                      <outerBoundaryIs><LinearRing><coordinates>
                        30.0,28.0,0 30.1,28.0,0 30.1,28.1,0 30.0,28.1,0 30.0,28.0,0
                      </coordinates></LinearRing></outerBoundaryIs>
                      <innerBoundaryIs><LinearRing><coordinates>
                        30.02,28.02,0 30.04,28.02,0 30.04,28.04,0 30.02,28.04,0 30.02,28.02,0
                      </coordinates></LinearRing></innerBoundaryIs>
                    </Polygon>
                    <LineString>
                      <coordinates>30.0,28.0,0 30.05,28.05,0</coordinates>
                    </LineString>
                  </MultiGeometry>
                </Placemark>
              </Document>
            </kml>
        """.trimIndent()

        val out = RichKmzOverlayParser.parseKmlText(kml, projectId = "p1")
        assertEquals(1, out.unsupportedCount)
        assertEquals(2, out.overlays.size)

        val poly = out.overlays.first { it.geometryType == "polygon" }
        assertEquals("حوض تخزين", poly.name)
        assertEquals(5, poly.outerRing.size)
        assertEquals(1, poly.holes.size)
        assertEquals(0xFFFF0000L, poly.strokeColorArgb)
        assertEquals(0x8000FF00L, poly.fillColorArgb)

        val line = out.overlays.first { it.geometryType == "polyline" }
        assertEquals(2, line.outerRing.size)
        assertEquals(5.5f, line.strokeWidthPx)
    }

    @Test
    fun parseKmzBytes_extractsGroundOverlayAndMaterializesImage() {
        val kml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <kml><Document>
              <GroundOverlay id="go1">
                <name>صورة مساحية</name>
                <Icon><href>files/plan.png</href></Icon>
                <LatLonBox>
                  <north>28.20</north><south>28.10</south>
                  <east>30.80</east><west>30.70</west>
                </LatLonBox>
              </GroundOverlay>
            </Document></kml>
        """.trimIndent()

        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry("doc.kml"))
            zos.write(kml.toByteArray(Charsets.UTF_8))
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("files/plan.png"))
            zos.write(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47))
            zos.closeEntry()
        }

        val parsed = RichKmzOverlayParser.parseKmzBytes(baos.toByteArray(), projectId = "p1")
        assertEquals(1, parsed.overlays.size)
        assertTrue(parsed.embeddedImages.containsKey("files/plan.png"))

        val tmpDir = Files.createTempDirectory("kmz_img_test").toFile()
        try {
            val saved = RichKmzOverlayParser.materializeGroundOverlayImages(tmpDir, parsed.overlays, parsed.embeddedImages)
            val imgPath = saved.first().groundImagePath!!
            assertTrue(java.io.File(imgPath).exists())
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    @Test
    fun douglasPeucker_reducesDensePointsWithinTolerance() {
        val pts = listOf(
            GeoPoint(28.0000, 30.0000),
            GeoPoint(28.0010, 30.000005), // almost collinear (~0.5m offset)
            GeoPoint(28.0020, 30.0000)
        )
        val simplified = RichKmzOverlayParser.simplifyDouglasPeucker(pts, toleranceMeters = 5.0)
        assertEquals(2, simplified.size)
        assertEquals(pts.first(), simplified.first())
        assertEquals(pts.last(), simplified.last())
    }

    @Test
    fun nearestChainageOnPolylines_projectsPointToNearestRoadAndStation() {
        val roadPts = listOf(
            GeoPoint(28.0000, 30.0000),
            GeoPoint(28.0000, 30.0100) // ~982m East at lat 28
        )
        val nearest = GeoCoordinateConverter.nearestChainageOnPolylines(
            lat = 28.0002,
            lng = 30.0050,
            roads = mapOf("SR10" to roadPts)
        )
        assertEquals("SR10", nearest?.first)
        assertTrue((nearest?.second ?: 0L) in 450L..530L)
    }
}
