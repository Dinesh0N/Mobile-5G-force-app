package com.example.radio

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import kotlin.coroutines.resume
import kotlin.system.measureTimeMillis

enum class RefreshPhase {
    IDLE,
    REQUESTING_CELLULAR,
    REVALIDATING_ROUTE,
    VERIFYING_REACHABILITY,
    SUCCESS,
    STALLED
}

data class HotspotStatus(
    val isActive: Boolean = false,
    val interfaceName: String? = null
)

data class NetworkRefreshReport(
    val phase: RefreshPhase = RefreshPhase.IDLE,
    val succeeded: Boolean = false,
    val hotspotProtected: Boolean = false,
    val latencyMs: Long? = null,
    val dnsResolved: Boolean = false,
    val routeRevalidated: Boolean = false,
    val message: String = "",
    val timestampMs: Long = 0L
)

/**
 * Performs a real, zero-root, hotspot-safe cellular network refresh using Android's
 * ConnectivityManager.requestNetwork(TRANSPORT_CELLULAR), reportNetworkConnectivity(),
 * and live socket/DNS verification over the cellular network without touching Wi-Fi Hotspot.
 */
object HotspotSafeNetworkRefresher {

    private val HOTSPOT_INTERFACE_PREFIXES = listOf(
        "ap",
        "swlan",
        "softap",
        "wlan1",
        "wlan2",
        "rndis",
        "ncm",
        "bt-pan"
    )

    private const val PROBE_HOST = "dns.google"
    private const val PROBE_IP = "1.1.1.1"
    private const val PROBE_PORT = 443
    private const val REQUEST_TIMEOUT_MS = 4500L
    private const val SOCKET_TIMEOUT_MS = 2800

    /**
     * Detects active Android Wi-Fi / USB / Bluetooth hotspot tethering interfaces
     * using public NetworkInterface APIs (no dangerous permissions required).
     */
    fun detectHotspotStatus(): HotspotStatus {
        return runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return HotspotStatus()
            while (interfaces.hasMoreElements()) {
                val iface = interfaces.nextElement()
                if (!iface.isUp || iface.isLoopback) continue
                val name = iface.name.lowercase()
                val matchesHotspotName = HOTSPOT_INTERFACE_PREFIXES.any { prefix ->
                    name == prefix || name.startsWith(prefix)
                }
                if (!matchesHotspotName) continue

                val hasIpv4 = iface.inetAddresses.toList().any { addr ->
                    addr is Inet4Address && !addr.isLoopbackAddress
                }
                if (hasIpv4) {
                    return HotspotStatus(isActive = true, interfaceName = iface.name)
                }
            }
            HotspotStatus(isActive = false, interfaceName = null)
        }.getOrDefault(HotspotStatus())
    }

    /**
     * Refreshes the cellular internet route while keeping Wi-Fi Hotspot completely untouched.
     * Emits progress updates via [onPhaseChanged] for real-time UI feedback.
     */
    suspend fun refreshCellularRoute(
        context: Context,
        onPhaseChanged: (RefreshPhase) -> Unit = {}
    ): NetworkRefreshReport = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val cm = appContext.getSystemService(ConnectivityManager::class.java)
            ?: return@withContext NetworkRefreshReport(
                phase = RefreshPhase.STALLED,
                succeeded = false,
                message = "Connectivity service unavailable.",
                timestampMs = System.currentTimeMillis()
            )

        val hotspot = detectHotspotStatus()

        onPhaseChanged(RefreshPhase.REQUESTING_CELLULAR)
        val acquired = requestCellularNetwork(cm)
        val targetNetwork = acquired?.first ?: findExistingCellularNetwork(cm)

        if (targetNetwork == null) {
            acquired?.second?.let { runCatching { cm.unregisterNetworkCallback(it) } }
            return@withContext NetworkRefreshReport(
                phase = RefreshPhase.STALLED,
                succeeded = false,
                hotspotProtected = hotspot.isActive,
                message = "No active cellular data network found. Check Mobile Data or open Radio Info.",
                timestampMs = System.currentTimeMillis()
            )
        }

        try {
            // Stage 1: Probe cellular network directly
            onPhaseChanged(RefreshPhase.VERIFYING_REACHABILITY)
            var probe = probeNetwork(targetNetwork)
            var revalidated = false

            // Stage 2: Trigger Android NetworkMonitor route re-evaluation (hotspot-safe)
            onPhaseChanged(RefreshPhase.REVALIDATING_ROUTE)
            if (!probe.reachable) {
                runCatching { cm.reportNetworkConnectivity(targetNetwork, false) }
                revalidated = true
                delay(700L)
                onPhaseChanged(RefreshPhase.VERIFYING_REACHABILITY)
                probe = probeNetwork(targetNetwork)
                if (probe.reachable) {
                    runCatching { cm.reportNetworkConnectivity(targetNetwork, true) }
                }
            } else {
                // Force clean validation heartbeat so Android refreshes cellular link metrics
                runCatching { cm.reportNetworkConnectivity(targetNetwork, true) }
                revalidated = true
            }

            val now = System.currentTimeMillis()
            if (probe.reachable) {
                val hotspotNote = if (hotspot.isActive) " · Hotspot stayed ON" else ""
                NetworkRefreshReport(
                    phase = RefreshPhase.SUCCESS,
                    succeeded = true,
                    hotspotProtected = hotspot.isActive,
                    latencyMs = probe.latencyMs,
                    dnsResolved = probe.dnsResolved,
                    routeRevalidated = revalidated,
                    message = "Cellular route active (${probe.latencyMs} ms)$hotspotNote",
                    timestampMs = now
                )
            } else {
                val hotspotNote = if (hotspot.isActive) {
                    "Hotspot kept ON, but carrier link is stalled. Tap Deep Modem Reset."
                } else {
                    "Cellular link did not respond. Tap Deep Modem Reset to cycle modem power."
                }
                NetworkRefreshReport(
                    phase = RefreshPhase.STALLED,
                    succeeded = false,
                    hotspotProtected = hotspot.isActive,
                    latencyMs = null,
                    dnsResolved = probe.dnsResolved,
                    routeRevalidated = revalidated,
                    message = hotspotNote,
                    timestampMs = now
                )
            }
        } finally {
            // Release temporary request cleanly so system routing stays healthy
            acquired?.second?.let { callback ->
                runCatching { cm.unregisterNetworkCallback(callback) }
            }
        }
    }

    private suspend fun requestCellularNetwork(
        cm: ConnectivityManager
    ): Pair<Network, ConnectivityManager.NetworkCallback>? {
        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_CELLULAR)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()

        return withTimeoutOrNull(REQUEST_TIMEOUT_MS) {
            suspendCancellableCoroutine { cont ->
                val callback = object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) {
                        if (cont.isActive) {
                            cont.resume(network to this)
                        }
                    }

                    override fun onUnavailable() {
                        if (cont.isActive) {
                            cont.resume(null)
                        }
                    }
                }
                cont.invokeOnCancellation {
                    runCatching { cm.unregisterNetworkCallback(callback) }
                }
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        cm.requestNetwork(request, callback, REQUEST_TIMEOUT_MS.toInt())
                    } else {
                        cm.requestNetwork(request, callback)
                    }
                } catch (_: SecurityException) {
                    if (cont.isActive) cont.resume(null)
                } catch (_: Exception) {
                    if (cont.isActive) cont.resume(null)
                }
            }
        }
    }

    private fun findExistingCellularNetwork(cm: ConnectivityManager): Network? {
        val active = cm.activeNetwork
        if (active != null) {
            val caps = cm.getNetworkCapabilities(active)
            if (caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true) {
                return active
            }
        }
        return null
    }

    private data class ProbeOutcome(
        val reachable: Boolean,
        val dnsResolved: Boolean,
        val latencyMs: Long?
    )

    private fun probeNetwork(network: Network): ProbeOutcome {
        val dnsOk = runCatching {
            network.getByName(PROBE_HOST) != null
        }.getOrDefault(false)

        var connected = false
        val rtt = measureTimeMillis {
            connected = runCatching {
                network.socketFactory.createSocket().use { socket ->
                    socket.connect(InetSocketAddress(PROBE_IP, PROBE_PORT), SOCKET_TIMEOUT_MS)
                    true
                }
            }.getOrDefault(false)
        }

        return ProbeOutcome(
            reachable = connected || dnsOk,
            dnsResolved = dnsOk,
            latencyMs = if (connected) rtt.coerceAtLeast(1L) else null
        )
    }

    /**
     * Pure helper for unit testing hotspot interface name matching.
     */
    internal fun isHotspotInterfaceName(name: String): Boolean {
        val normalized = name.lowercase()
        return HOTSPOT_INTERFACE_PREFIXES.any { prefix ->
            normalized == prefix || normalized.startsWith(prefix)
        }
    }
}
