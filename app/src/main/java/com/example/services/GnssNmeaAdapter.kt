package com.example.services

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.util.Log
import com.example.domain.model.AssetRecord
import com.example.domain.model.GeoPoint
import com.example.domain.parser.GeoCoordinateConverter
import com.example.domain.parser.SmartFileImporter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.UUID
import kotlin.math.abs

data class GnssFixState(
    val connectedDeviceName: String = "غير متصل",
    val isConnected: Boolean = false,
    val isSimulationMode: Boolean = false,
    val lat: Double = 0.0,
    val lng: Double = 0.0,
    val easting: Double = 0.0,
    val northing: Double = 0.0,
    val elevationM: Double = 0.0,
    val fixQualityLabel: String = "بدون إشارة",
    val hdop: Double = 99.0,
    val satellites: Int = 0,
    val matchedAssetCode: String = "",
    val matchedChainageM: Long? = null,
    val lastError: String? = null
)

/**
 * Generic GNSS NMEA 0183 adapter over Bluetooth Classic SPP + USB/Simulation fallback:
 * Parses $GPGGA/$GNGGA & $GPRMC/$GNRMC sentences, projects WGS84 to project UTM Zone,
 * and identifies nearest road & chainage automatically.
 */
class GnssNmeaAdapter(private val context: Context) {

    private val sppUuid = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var readerJob: Job? = null
    private var simJob: Job? = null
    @Volatile
    private var activeSocket: BluetoothSocket? = null

    private val _fixState = MutableStateFlow(GnssFixState())
    val fixState: StateFlow<GnssFixState> = _fixState.asStateFlow()

    @SuppressLint("MissingPermission")
    fun listPairedBluetoothDevices(): List<Pair<String, String>> {
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter: BluetoothAdapter = manager?.adapter ?: return emptyList()
        return try {
            adapter.bondedDevices?.map { dev ->
                (dev.name ?: "GNSS Rover") to dev.address
            } ?: emptyList()
        } catch (se: SecurityException) {
            Log.w("GnssNmea", "Bluetooth permission missing", se)
            emptyList()
        }
    }

    @SuppressLint("MissingPermission")
    fun connectBluetoothDevice(macAddress: String, utmZone: Int = 36, assets: List<AssetRecord> = emptyList()) {
        stopAll()
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter = manager?.adapter ?: run {
            _fixState.value = _fixState.value.copy(lastError = "البلوتوث غير مدعوم على هذا الجهاز")
            return
        }

        readerJob = scope.launch {
            var socket: BluetoothSocket? = null
            try {
                val device: BluetoothDevice = adapter.getRemoteDevice(macAddress)
                socket = device.createRfcommSocketToServiceRecord(sppUuid)
                activeSocket = socket
                adapter.cancelDiscovery()
                socket.connect()
                _fixState.value = _fixState.value.copy(
                    connectedDeviceName = device.name ?: macAddress,
                    isConnected = true,
                    isSimulationMode = false,
                    lastError = null
                )
                BufferedReader(InputStreamReader(socket.inputStream)).use { reader ->
                    while (isActive) {
                        val line = reader.readLine() ?: break
                        processNmeaSentence(line, utmZone, assets)
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Log.e("GnssNmea", "Bluetooth GNSS error", e)
                _fixState.value = _fixState.value.copy(
                    isConnected = false,
                    lastError = "تعذر الاتصال بجهاز GNSS: ${e.localizedMessage}"
                )
            } finally {
                runCatching { socket?.close() }
                if (activeSocket === socket) activeSocket = null
            }
        }
    }

    /**
     * Explicit Safety/Calibration Simulation Mode (only activated manually by user in Settings
     * when testing app UI indoors without a physical GNSS receiver).
     */
    fun startCalibrationSimulation(utmZone: Int = 36, assets: List<AssetRecord> = emptyList()) {
        stopAll()
        simJob = scope.launch {
            val basePt = assets.firstOrNull()?.let {
                SmartFileImporter.deserializePoints(it.geometryWgs84Json).firstOrNull()
            } ?: GeoPoint(lat = 28.0550, lng = 30.2500)

            var step = 0
            while (isActive) {
                val lat = basePt.lat + (step % 25) * 0.00018
                val lng = basePt.lng + (step % 25) * 0.00012
                val utm = GeoCoordinateConverter.latLngToUtm(lat, lng, utmZone)
                val matched = findNearestAssetChainage(lat, lng, assets)
                _fixState.value = GnssFixState(
                    connectedDeviceName = "وضع محاكاة المعايرة (Simulation)",
                    isConnected = true,
                    isSimulationMode = true,
                    lat = lat,
                    lng = lng,
                    easting = utm.easting,
                    northing = utm.northing,
                    elevationM = 114.6 + (step % 5) * 0.04,
                    fixQualityLabel = "RTK Float (Sim)",
                    hdop = 0.8,
                    satellites = 16,
                    matchedAssetCode = matched?.first.orEmpty(),
                    matchedChainageM = matched?.second
                )
                step++
                delay(1500L)
            }
        }
    }

    fun stopAll() {
        runCatching { activeSocket?.close() }
        activeSocket = null
        readerJob?.cancel()
        readerJob = null
        simJob?.cancel()
        simJob = null
        _fixState.value = _fixState.value.copy(
            isConnected = false,
            isSimulationMode = false,
            connectedDeviceName = "غير متصل"
        )
    }

    fun processNmeaSentence(sentence: String, utmZone: Int = 36, assets: List<AssetRecord> = emptyList()) {
        val clean = sentence.trim().substringBefore('*')
        val parts = clean.split(",")
        if (parts.isEmpty()) return

        if (parts[0].endsWith("GGA") && parts.size >= 10) {
            val lat = nmeaCoordToDecimal(parts[2], parts[3]) ?: return
            val lng = nmeaCoordToDecimal(parts[4], parts[5]) ?: return
            val fixQ = parts[6].toIntOrNull() ?: 0
            val sats = parts[7].toIntOrNull() ?: 0
            val hdop = parts[8].toDoubleOrNull() ?: 99.0
            val alt = parts[9].toDoubleOrNull() ?: 0.0
            val utm = GeoCoordinateConverter.latLngToUtm(lat, lng, utmZone)
            val matched = findNearestAssetChainage(lat, lng, assets)
            val fixLabel = when (fixQ) {
                1 -> "GPS Fix (SPP)"
                2 -> "DGPS"
                4 -> "RTK Fixed"
                5 -> "RTK Float"
                else -> "بدون تثبيت"
            }
            _fixState.value = _fixState.value.copy(
                lat = lat,
                lng = lng,
                easting = utm.easting,
                northing = utm.northing,
                elevationM = alt,
                fixQualityLabel = fixLabel,
                hdop = hdop,
                satellites = sats,
                matchedAssetCode = matched?.first.orEmpty(),
                matchedChainageM = matched?.second
            )
        }
    }

    companion object {
        fun nmeaCoordToDecimal(raw: String, hemi: String): Double? {
            if (raw.isBlank() || !raw.contains('.')) return null
            val dotIdx = raw.indexOf('.')
            if (dotIdx < 2) return null
            val degLen = dotIdx - 2
            val deg = raw.substring(0, degLen).toDoubleOrNull() ?: return null
            val min = raw.substring(degLen).toDoubleOrNull() ?: return null
            var dec = deg + min / 60.0
            if (hemi.equals("S", true) || hemi.equals("W", true)) dec = -dec
            return dec
        }

        fun findNearestAssetChainage(
            lat: Double,
            lng: Double,
            assets: List<AssetRecord>
        ): Pair<String, Long>? {
            var bestCode: String? = null
            var bestDist = Double.MAX_VALUE
            var bestChainage = 0L

            for (asset in assets) {
                val pts = SmartFileImporter.deserializePoints(asset.geometryWgs84Json)
                if (pts.size < 2) continue
                var cum = 0.0
                for (i in pts.indices) {
                    if (i > 0) {
                        cum += GeoCoordinateConverter.haversineMeters(
                            pts[i - 1].lat, pts[i - 1].lng, pts[i].lat, pts[i].lng
                        )
                    }
                    val d = GeoCoordinateConverter.haversineMeters(lat, lng, pts[i].lat, pts[i].lng)
                    if (d < bestDist) {
                        bestDist = d
                        bestCode = asset.code
                        bestChainage = cum.toLong()
                    }
                }
            }
            return if (bestCode != null && bestDist < 2500.0) {
                bestCode to bestChainage
            } else null
        }
    }
}
