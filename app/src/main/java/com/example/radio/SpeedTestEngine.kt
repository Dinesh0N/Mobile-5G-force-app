package com.example.radio

import android.content.Context
import android.content.Intent
import android.net.TrafficStats
import android.os.Build
import android.provider.Settings
import android.telephony.CellSignalStrengthLte
import android.telephony.CellSignalStrengthNr
import android.telephony.TelephonyManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.system.measureTimeMillis

enum class SpeedTestPhase {
    IDLE,
    PING,
    DOWNLOAD,
    UPLOAD,
    COMPLETE,
    ERROR
}

enum class SpeedTestPayload(
    val key: String,
    val label: String,
    val downloadBytes: Int,
    val uploadBytes: Int
) {
    QUICK("quick", "Quick (5 MB)", 5_000_000, 2_000_000),
    STANDARD("standard", "Standard (15 MB)", 15_000_000, 4_000_000),
    MAX_5G("max_5g", "5G Max (25 MB)", 25_000_000, 8_000_000)
}

data class SpeedTestProgress(
    val phase: SpeedTestPhase = SpeedTestPhase.IDLE,
    val currentMbps: Double = 0.0,
    val downloadMbps: Double? = null,
    val uploadMbps: Double? = null,
    val pingMs: Int? = null,
    val jitterMs: Int? = null,
    val packetLossPercent: Int = 0,
    val progressFraction: Float = 0f,
    val waveformSamples: List<Float> = emptyList(),
    val statusNote: String = "",
    val errorMessage: String? = null
)

data class SpeedTestRecord(
    val timestampMs: Long,
    val downloadMbps: Double,
    val uploadMbps: Double,
    val pingMs: Int,
    val jitterMs: Int,
    val networkLabel: String,
    val carrierName: String?
)

data class DnsPingTarget(
    val id: String,
    val name: String,
    val host: String,
    val port: Int = 443,
    val latencyMs: Int? = null,
    val reachable: Boolean? = null
)

data class SignalTelemetry(
    val level: Int = -1, // 0..4, -1 unavailable
    val dbm: Int? = null,
    val radioTechnology: String? = null,
    val qualityLabel: String = "Unavailable"
)

data class LiveTrafficRate(
    val rxKbps: Double = 0.0,
    val txKbps: Double = 0.0
)

/**
 * Genuine real-network speed test engine (Ping/Jitter, Streaming Download, Streaming Upload)
 * plus multi-server DNS benchmarker, cellular signal telemetry, and system network shortcuts.
 */
object SpeedTestEngine {

    private const val PING_HOST_PRIMARY = "1.1.1.1"
    private const val PING_HOST_FALLBACK = "8.8.8.8"
    private const val PING_PORT = 443
    private const val PING_SAMPLES = 8
    private const val PING_TIMEOUT_MS = 2200

    private const val MAX_DOWNLOAD_DURATION_MS = 8500L
    private const val MAX_UPLOAD_DURATION_MS = 7000L
    private const val STREAM_BUFFER_SIZE = 32 * 1024

    val defaultDnsTargets: List<DnsPingTarget> = listOf(
        DnsPingTarget(id = "cloudflare", name = "Cloudflare DNS", host = "1.1.1.1", port = 443),
        DnsPingTarget(id = "google", name = "Google DNS", host = "8.8.8.8", port = 443),
        DnsPingTarget(id = "quad9", name = "Quad9 DNS", host = "9.9.9.9", port = 443),
        DnsPingTarget(id = "opendns", name = "OpenDNS", host = "208.67.222.222", port = 443)
    )

    suspend fun runFullSpeedTest(
        payload: SpeedTestPayload,
        onProgress: (SpeedTestProgress) -> Unit
    ): SpeedTestProgress = withContext(Dispatchers.IO) {
        val waveform = mutableListOf<Float>()

        // 1. Ping & Jitter
        onProgress(
            SpeedTestProgress(
                phase = SpeedTestPhase.PING,
                progressFraction = 0.05f,
                statusNote = "Measuring latency & jitter…"
            )
        )

        val rtts = mutableListOf<Long>()
        var failures = 0
        for (i in 0 until PING_SAMPLES) {
            if (!currentCoroutineContext().isActive) return@withContext SpeedTestProgress()
            val sample = measureTcpRtt(PING_HOST_PRIMARY, PING_PORT)
                ?: measureTcpRtt(PING_HOST_FALLBACK, PING_PORT)
            if (sample != null) {
                rtts.add(sample)
            } else {
                failures++
            }
            val currentAvg = rtts.takeIf { it.isNotEmpty() }?.average()?.roundToInt()
            val currentJitter = computeJitterMs(rtts)
            onProgress(
                SpeedTestProgress(
                    phase = SpeedTestPhase.PING,
                    pingMs = currentAvg,
                    jitterMs = currentJitter,
                    packetLossPercent = ((failures * 100) / (i + 1)),
                    progressFraction = 0.05f + ((i + 1).toFloat() / PING_SAMPLES) * 0.15f,
                    statusNote = "Ping probe ${i + 1}/$PING_SAMPLES"
                )
            )
        }

        if (rtts.isEmpty()) {
            val err = SpeedTestProgress(
                phase = SpeedTestPhase.ERROR,
                packetLossPercent = 100,
                errorMessage = "No internet response. Refresh your network or check mobile data."
            )
            onProgress(err)
            return@withContext err
        }

        val finalPing = rtts.sorted()[rtts.size / 2].toInt()
        val finalJitter = computeJitterMs(rtts)
        val packetLoss = (failures * 100) / PING_SAMPLES

        // 2. Streaming Download Test
        onProgress(
            SpeedTestProgress(
                phase = SpeedTestPhase.DOWNLOAD,
                pingMs = finalPing,
                jitterMs = finalJitter,
                packetLossPercent = packetLoss,
                progressFraction = 0.22f,
                statusNote = "Testing download speed…"
            )
        )

        val downloadResult = measureDownloadMbps(
            bytesToFetch = payload.downloadBytes,
            onSample = { instantMbps, avgMbps, fraction ->
                waveform.add(instantMbps.toFloat())
                if (waveform.size > 48) waveform.removeAt(0)
                onProgress(
                    SpeedTestProgress(
                        phase = SpeedTestPhase.DOWNLOAD,
                        currentMbps = instantMbps,
                        downloadMbps = avgMbps,
                        pingMs = finalPing,
                        jitterMs = finalJitter,
                        packetLossPercent = packetLoss,
                        progressFraction = 0.22f + fraction * 0.43f,
                        waveformSamples = waveform.toList(),
                        statusNote = "Downloading real test stream…"
                    )
                )
            }
        )

        if (downloadResult == null) {
            val err = SpeedTestProgress(
                phase = SpeedTestPhase.ERROR,
                pingMs = finalPing,
                jitterMs = finalJitter,
                packetLossPercent = packetLoss,
                errorMessage = "Download stream failed. Connection may be blocked or offline."
            )
            onProgress(err)
            return@withContext err
        }

        // 3. Streaming Upload Test
        waveform.clear()
        onProgress(
            SpeedTestProgress(
                phase = SpeedTestPhase.UPLOAD,
                currentMbps = 0.0,
                downloadMbps = downloadResult,
                pingMs = finalPing,
                jitterMs = finalJitter,
                packetLossPercent = packetLoss,
                progressFraction = 0.66f,
                statusNote = "Testing upload speed…"
            )
        )

        val uploadResult = measureUploadMbps(
            bytesToSend = payload.uploadBytes,
            onSample = { instantMbps, avgMbps, fraction ->
                waveform.add(instantMbps.toFloat())
                if (waveform.size > 48) waveform.removeAt(0)
                onProgress(
                    SpeedTestProgress(
                        phase = SpeedTestPhase.UPLOAD,
                        currentMbps = instantMbps,
                        downloadMbps = downloadResult,
                        uploadMbps = avgMbps,
                        pingMs = finalPing,
                        jitterMs = finalJitter,
                        packetLossPercent = packetLoss,
                        progressFraction = 0.66f + fraction * 0.34f,
                        waveformSamples = waveform.toList(),
                        statusNote = "Uploading real test stream…"
                    )
                )
            }
        ) ?: 0.0

        val completed = SpeedTestProgress(
            phase = SpeedTestPhase.COMPLETE,
            currentMbps = downloadResult,
            downloadMbps = downloadResult,
            uploadMbps = uploadResult,
            pingMs = finalPing,
            jitterMs = finalJitter,
            packetLossPercent = packetLoss,
            progressFraction = 1f,
            waveformSamples = waveform.toList(),
            statusNote = "Speed test complete"
        )
        onProgress(completed)
        completed
    }

    suspend fun benchmarkDnsServers(
        targets: List<DnsPingTarget> = defaultDnsTargets
    ): List<DnsPingTarget> = withContext(Dispatchers.IO) {
        coroutineScope {
            targets.map { target ->
                async {
                    val samples = (1..3).mapNotNull { measureTcpRtt(target.host, target.port) }
                    if (samples.isEmpty()) {
                        target.copy(latencyMs = null, reachable = false)
                    } else {
                        target.copy(
                            latencyMs = samples.sorted()[samples.size / 2].toInt(),
                            reachable = true
                        )
                    }
                }
            }.awaitAll()
        }
    }

    fun readSignalTelemetry(context: Context): SignalTelemetry {
        val tm = context.applicationContext.getSystemService(TelephonyManager::class.java)
            ?: return SignalTelemetry()

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            return SignalTelemetry()
        }

        val strength = runCatching { tm.signalStrength }.getOrNull() ?: return SignalTelemetry()
        val level = strength.level.coerceIn(0, 4)

        var dbm: Int? = null
        var tech: String? = null

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val nrStrength = strength.getCellSignalStrengths(CellSignalStrengthNr::class.java)
                .firstOrNull()
            val lteStrength = strength.getCellSignalStrengths(CellSignalStrengthLte::class.java)
                .firstOrNull()
            val anyStrength = strength.cellSignalStrengths.firstOrNull()

            when {
                nrStrength != null -> {
                    dbm = nrStrength.dbm.takeIf { it in -150..-30 }
                    tech = "5G NR"
                }
                lteStrength != null -> {
                    dbm = lteStrength.dbm.takeIf { it in -150..-30 }
                    tech = "4G LTE"
                }
                anyStrength != null -> {
                    dbm = anyStrength.dbm.takeIf { it in -150..-30 }
                    tech = "Cellular"
                }
            }
        }

        val label = when {
            dbm != null -> classifyDbmQuality(dbm)
            level >= 4 -> "Excellent"
            level == 3 -> "Good"
            level == 2 -> "Fair"
            level == 1 -> "Weak"
            else -> "No Signal"
        }

        return SignalTelemetry(
            level = level,
            dbm = dbm,
            radioTechnology = tech,
            qualityLabel = label
        )
    }

    fun snapshotTotalTrafficBytes(): Pair<Long, Long> {
        val rx = TrafficStats.getTotalRxBytes().takeIf { it != TrafficStats.UNSUPPORTED.toLong() } ?: 0L
        val tx = TrafficStats.getTotalTxBytes().takeIf { it != TrafficStats.UNSUPPORTED.toLong() } ?: 0L
        return rx to tx
    }

    fun openApnSettings(context: Context): Boolean {
        return launchSettingsActions(
            context,
            listOf(Settings.ACTION_APN_SETTINGS, Settings.ACTION_WIRELESS_SETTINGS, Settings.ACTION_SETTINGS)
        )
    }

    fun openHotspotSettings(context: Context): Boolean {
        val tetherComponentIntent = Intent(Intent.ACTION_MAIN).apply {
            setClassName("com.android.settings", "com.android.settings.TetherSettings")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val openedDirect = runCatching {
            context.startActivity(tetherComponentIntent)
            true
        }.getOrDefault(false)
        if (openedDirect) return true

        return launchSettingsActions(
            context,
            listOf(Settings.ACTION_WIRELESS_SETTINGS, Settings.ACTION_SETTINGS)
        )
    }

    fun openWifiSettings(context: Context): Boolean {
        return launchSettingsActions(
            context,
            listOf(Settings.ACTION_WIFI_SETTINGS, Settings.ACTION_SETTINGS)
        )
    }

    fun openWirelessSettings(context: Context): Boolean {
        return launchSettingsActions(
            context,
            listOf(Settings.ACTION_WIRELESS_SETTINGS, Settings.ACTION_SETTINGS)
        )
    }

    private fun launchSettingsActions(context: Context, actions: List<String>): Boolean {
        for (action in actions) {
            val intent = Intent(action).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val ok = runCatching {
                context.startActivity(intent)
                true
            }.getOrDefault(false)
            if (ok) return true
        }
        return false
    }

    private suspend fun measureDownloadMbps(
        bytesToFetch: Int,
        onSample: (instantMbps: Double, avgMbps: Double, fraction: Float) -> Unit
    ): Double? {
        val urls = listOf(
            "https://speed.cloudflare.com/__down?bytes=$bytesToFetch",
            "https://proof.ovh.net/files/10Mb.dat"
        )

        for (endpoint in urls) {
            if (!currentCoroutineContext().isActive) return null
            var connection: HttpURLConnection? = null
            var cancelHandle: kotlinx.coroutines.DisposableHandle? = null
            try {
                val activeConn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 4500
                    readTimeout = 5000
                    useCaches = false
                    setRequestProperty("Cache-Control", "no-cache")
                }
                connection = activeConn
                cancelHandle = currentCoroutineContext().job.invokeOnCompletion {
                    runCatching { activeConn.disconnect() }
                }
                if (activeConn.responseCode !in 200..299) {
                    activeConn.disconnect()
                    continue
                }

                val buffer = ByteArray(STREAM_BUFFER_SIZE)
                val startNs = System.nanoTime()
                var lastSampleNs = startNs
                var bytesSinceLastSample = 0L
                var totalBytes = 0L

                connection.inputStream.use { input ->
                    while (currentCoroutineContext().isActive) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        totalBytes += read
                        bytesSinceLastSample += read

                        val nowNs = System.nanoTime()
                        val elapsedMs = (nowNs - startNs) / 1_000_000L
                        val deltaMs = (nowNs - lastSampleNs) / 1_000_000L

                        if (deltaMs >= 180L) {
                            val instantMbps = bytesToMbps(bytesSinceLastSample, deltaMs)
                            val avgMbps = bytesToMbps(totalBytes, elapsedMs.coerceAtLeast(1L))
                            val byteFrac = (totalBytes.toFloat() / bytesToFetch).coerceIn(0f, 1f)
                            val timeFrac = (elapsedMs.toFloat() / MAX_DOWNLOAD_DURATION_MS).coerceIn(0f, 1f)
                            onSample(instantMbps, avgMbps, maxOf(byteFrac, timeFrac))
                            lastSampleNs = nowNs
                            bytesSinceLastSample = 0L
                        }

                        if (elapsedMs >= MAX_DOWNLOAD_DURATION_MS || totalBytes >= bytesToFetch) {
                            break
                        }
                    }
                }

                val totalMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
                if (totalBytes > 0L) {
                    return bytesToMbps(totalBytes, totalMs)
                }
            } catch (_: Exception) {
                // Try fallback endpoint
            } finally {
                cancelHandle?.dispose()
                runCatching { connection?.disconnect() }
            }
        }
        return null
    }

    private suspend fun measureUploadMbps(
        bytesToSend: Int,
        onSample: (instantMbps: Double, avgMbps: Double, fraction: Float) -> Unit
    ): Double? {
        if (!currentCoroutineContext().isActive) return null
        var connection: HttpURLConnection? = null
        var cancelHandle: kotlinx.coroutines.DisposableHandle? = null
        return try {
            val activeConn = (URL("https://speed.cloudflare.com/__up").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 4500
                readTimeout = 5000
                useCaches = false
                setChunkedStreamingMode(STREAM_BUFFER_SIZE)
                setRequestProperty("Content-Type", "application/octet-stream")
            }
            connection = activeConn
            cancelHandle = currentCoroutineContext().job.invokeOnCompletion {
                runCatching { activeConn.disconnect() }
            }

            val chunk = ByteArray(STREAM_BUFFER_SIZE) { (it % 251).toByte() }
            val startNs = System.nanoTime()
            var lastSampleNs = startNs
            var bytesSinceLastSample = 0L
            var totalSent = 0L

            BufferedOutputStream(connection.outputStream, STREAM_BUFFER_SIZE).use { out ->
                while (currentCoroutineContext().isActive && totalSent < bytesToSend) {
                    val remaining = (bytesToSend - totalSent).toInt().coerceAtMost(STREAM_BUFFER_SIZE)
                    out.write(chunk, 0, remaining)
                    totalSent += remaining
                    bytesSinceLastSample += remaining

                    val nowNs = System.nanoTime()
                    val elapsedMs = (nowNs - startNs) / 1_000_000L
                    val deltaMs = (nowNs - lastSampleNs) / 1_000_000L

                    if (deltaMs >= 180L) {
                        val instantMbps = bytesToMbps(bytesSinceLastSample, deltaMs)
                        val avgMbps = bytesToMbps(totalSent, elapsedMs.coerceAtLeast(1L))
                        val byteFrac = (totalSent.toFloat() / bytesToSend).coerceIn(0f, 1f)
                        val timeFrac = (elapsedMs.toFloat() / MAX_UPLOAD_DURATION_MS).coerceIn(0f, 1f)
                        onSample(instantMbps, avgMbps, maxOf(byteFrac, timeFrac))
                        lastSampleNs = nowNs
                        bytesSinceLastSample = 0L
                    }

                    if (elapsedMs >= MAX_UPLOAD_DURATION_MS) break
                }
                out.flush()
            }

            runCatching { connection.responseCode }
            val totalMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
            if (totalSent > 0L) bytesToMbps(totalSent, totalMs) else null
        } catch (_: Exception) {
            null
        } finally {
            cancelHandle?.dispose()
            runCatching { connection?.disconnect() }
        }
    }

    private fun measureTcpRtt(host: String, port: Int): Long? {
        var success = false
        val rtt = measureTimeMillis {
            success = runCatching {
                Socket().use { socket ->
                    socket.connect(InetSocketAddress(host, port), PING_TIMEOUT_MS)
                    true
                }
            }.getOrDefault(false)
        }
        return if (success) rtt.coerceAtLeast(1L) else null
    }

    internal fun bytesToMbps(bytes: Long, durationMs: Long): Double {
        if (bytes <= 0L || durationMs <= 0L) return 0.0
        val seconds = durationMs / 1000.0
        return (bytes * 8.0) / (seconds * 1_000_000.0)
    }

    internal fun computeJitterMs(samples: List<Long>): Int {
        if (samples.size < 2) return 0
        var sumDiff = 0L
        for (i in 1 until samples.size) {
            sumDiff += abs(samples[i] - samples[i - 1])
        }
        return (sumDiff.toDouble() / (samples.size - 1)).roundToInt()
    }

    internal fun classifyDbmQuality(dbm: Int): String = when {
        dbm >= -80 -> "Excellent"
        dbm >= -95 -> "Good"
        dbm >= -108 -> "Fair"
        else -> "Weak"
    }
}
