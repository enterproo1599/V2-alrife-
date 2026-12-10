package com.example.domain.parser

import com.example.domain.model.GeoPoint
import kotlin.math.*

/**
 * Pure Kotlin geodesy converter for UTM <-> WGS84 (matching EPSG:32636 & configurable zones)
 * plus polyline distance/station projection.
 */
object GeoCoordinateConverter {

    private const val A = 6378137.0
    private const val F = 1.0 / 298.257223563
    private const val K0 = 0.9996
    private val E2 = F * (2.0 - F)
    private val EP2 = E2 / (1.0 - E2)

    fun parseUtmZoneFromEpsg(crsEpsg: String): Int {
        val m = Regex("""326(\d{2})""").find(crsEpsg)
        if (m != null) return m.groupValues[1].toIntOrNull()?.coerceIn(1, 60) ?: 36
        val zoneM = Regex("""\b(\d{1,2})\s*[Nn]?\b""").find(crsEpsg)
        return zoneM?.groupValues?.get(1)?.toIntOrNull()?.coerceIn(1, 60) ?: 36
    }

    fun utmToLatLng(easting: Double, northing: Double, zone: Int = 36, northern: Boolean = true): GeoPoint {
        val x = easting - 500000.0
        val y = if (northern) northing else northing - 10_000_000.0
        val m = y / K0
        val mu = m / (A * (1.0 - E2 / 4.0 - 3.0 * E2.pow(2) / 64.0 - 5.0 * E2.pow(3) / 256.0))
        val e1 = (1.0 - sqrt(1.0 - E2)) / (1.0 + sqrt(1.0 - E2))
        val phi1 = mu +
            (3.0 * e1 / 2.0 - 27.0 * e1.pow(3) / 32.0) * sin(2.0 * mu) +
            (21.0 * e1.pow(2) / 16.0 - 55.0 * e1.pow(4) / 32.0) * sin(4.0 * mu) +
            (151.0 * e1.pow(3) / 96.0) * sin(6.0 * mu) +
            (1097.0 * e1.pow(4) / 512.0) * sin(8.0 * mu)

        val s = sin(phi1)
        val c = cos(phi1)
        val t = tan(phi1)
        val n1 = A / sqrt(1.0 - E2 * s * s)
        val t1 = t * t
        val c1 = EP2 * c * c
        val r1 = A * (1.0 - E2) / (1.0 - E2 * s * s).pow(1.5)
        val d = x / (n1 * K0)

        val latRad = phi1 - (n1 * t / r1) * (
            d * d / 2.0 -
                (5.0 + 3.0 * t1 + 10.0 * c1 - 4.0 * c1 * c1 - 9.0 * EP2) * d.pow(4) / 24.0 +
                (61.0 + 90.0 * t1 + 298.0 * c1 + 45.0 * t1 * t1 - 252.0 * EP2 - 3.0 * c1 * c1) * d.pow(6) / 720.0
            )
        val lonRad = (d - (1.0 + 2.0 * t1 + c1) * d.pow(3) / 6.0 +
            (5.0 - 2.0 * c1 + 28.0 * t1 - 3.0 * c1 * c1 + 8.0 * EP2 + 24.0 * t1 * t1) * d.pow(5) / 120.0) / c

        val lonOriginRad = Math.toRadians((zone * 6 - 183).toDouble())
        return GeoPoint(
            lat = Math.toDegrees(latRad),
            lng = Math.toDegrees(lonOriginRad + lonRad),
            easting = easting,
            northing = northing
        )
    }

    fun latLngToUtm(latDeg: Double, lngDeg: Double, forcedZone: Int? = null): GeoPoint {
        val zone = forcedZone ?: (((lngDeg + 180.0) / 6.0).toInt() + 1).coerceIn(1, 60)
        val latRad = Math.toRadians(latDeg)
        val lngRad = Math.toRadians(lngDeg)
        val lonOrigin = Math.toRadians((zone * 6 - 183).toDouble())

        val n = A / sqrt(1.0 - E2 * sin(latRad).pow(2))
        val t = tan(latRad).pow(2)
        val c = EP2 * cos(latRad).pow(2)
        val aVal = cos(latRad) * (lngRad - lonOrigin)

        val m = A * (
            (1.0 - E2 / 4.0 - 3.0 * E2.pow(2) / 64.0 - 5.0 * E2.pow(3) / 256.0) * latRad -
                (3.0 * E2 / 8.0 + 3.0 * E2.pow(2) / 32.0 + 45.0 * E2.pow(3) / 1024.0) * sin(2.0 * latRad) +
                (15.0 * E2.pow(2) / 256.0 + 45.0 * E2.pow(3) / 1024.0) * sin(4.0 * latRad) -
                (35.0 * E2.pow(3) / 3072.0) * sin(6.0 * latRad)
            )

        val easting = K0 * n * (
            aVal + (1.0 - t + c) * aVal.pow(3) / 6.0 +
                (5.0 - 18.0 * t + t * t + 72.0 * c - 58.0 * EP2) * aVal.pow(5) / 120.0
            ) + 500000.0
        var northing = K0 * (
            m + n * tan(latRad) * (
                aVal * aVal / 2.0 +
                    (5.0 - t + 9.0 * c + 4.0 * c * c) * aVal.pow(4) / 24.0 +
                    (61.0 - 58.0 * t + t * t + 600.0 * c - 330.0 * EP2) * aVal.pow(6) / 720.0
                )
            )
        if (latDeg < 0) northing += 10_000_000.0

        return GeoPoint(lat = latDeg, lng = lngDeg, easting = easting, northing = northing)
    }

    fun haversineMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val r = 6371000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLng / 2).pow(2)
        return 2 * r * atan2(sqrt(a), sqrt(1 - a))
    }

    fun polylineLengthMeters(points: List<GeoPoint>): Long {
        if (points.size < 2) return 0L
        var sum = 0.0
        for (i in 0 until points.size - 1) {
            sum += haversineMeters(points[i].lat, points[i].lng, points[i + 1].lat, points[i + 1].lng)
        }
        return sum.roundToLong()
    }

    fun slicePolylineByMeters(points: List<GeoPoint>, fromM: Long, toM: Long): List<GeoPoint> {
        if (points.size < 2) return points
        val cum = DoubleArray(points.size)
        for (i in 1 until points.size) {
            cum[i] = cum[i - 1] + haversineMeters(points[i - 1].lat, points[i - 1].lng, points[i].lat, points[i].lng)
        }
        val lo = fromM.toDouble().coerceIn(0.0, cum.last())
        val hi = toM.toDouble().coerceIn(lo, cum.last())
        if (hi <= lo) return emptyList()

        fun interpolate(dist: Double): GeoPoint {
            for (i in 1 until cum.size) {
                if (dist <= cum[i]) {
                    val seg = (cum[i] - cum[i - 1]).coerceAtLeast(1e-6)
                    val t = (dist - cum[i - 1]) / seg
                    return GeoPoint(
                        lat = points[i - 1].lat + t * (points[i].lat - points[i - 1].lat),
                        lng = points[i - 1].lng + t * (points[i].lng - points[i - 1].lng)
                    )
                }
            }
            return points.last()
        }

        val out = mutableListOf(interpolate(lo))
        for (i in 1 until cum.size - 1) {
            if (cum[i] > lo && cum[i] < hi) out.add(points[i])
        }
        out.add(interpolate(hi))
        return out
    }

    fun nearestChainageOnPolylines(
        lat: Double,
        lng: Double,
        roads: Map<String, List<GeoPoint>>
    ): Pair<String, Long>? {
        var bestRoad: String? = null
        var bestStationM = 0L
        var bestDistM = Double.MAX_VALUE

        for ((code, pts) in roads) {
            if (pts.size < 2) continue
            var cumM = 0.0
            for (i in 0 until pts.size - 1) {
                val a = pts[i]
                val b = pts[i + 1]
                val segLen = haversineMeters(a.lat, a.lng, b.lat, b.lng)
                if (segLen < 1e-3) {
                    val d = haversineMeters(lat, lng, a.lat, a.lng)
                    if (d < bestDistM) {
                        bestDistM = d
                        bestRoad = code
                        bestStationM = cumM.roundToLong()
                    }
                    continue
                }
                val cosLat = cos(Math.toRadians(a.lat)).coerceAtLeast(0.1)
                val ax = a.lng * cosLat
                val ay = a.lat
                val bx = b.lng * cosLat
                val by = b.lat
                val px = lng * cosLat
                val py = lat
                val dx = bx - ax
                val dy = by - ay
                val t = (((px - ax) * dx + (py - ay) * dy) / (dx * dx + dy * dy)).coerceIn(0.0, 1.0)
                val projLat = a.lat + t * (b.lat - a.lat)
                val projLng = a.lng + t * (b.lng - a.lng)
                val dist = haversineMeters(lat, lng, projLat, projLng)
                if (dist < bestDistM) {
                    bestDistM = dist
                    bestRoad = code
                    bestStationM = (cumM + t * segLen).roundToLong()
                }
                cumM += segLen
            }
        }
        return bestRoad?.let { it to bestStationM }
    }
}
