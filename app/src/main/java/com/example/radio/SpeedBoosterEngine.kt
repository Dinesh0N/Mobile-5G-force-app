package com.example.radio

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.provider.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.net.URL
import kotlin.system.measureTimeMillis

enum class BoosterCategory(val label: String) {
    AUTO_NETWORK("Auto-Run"),
    SYSTEM_TUNING("System Tuning")
}

enum class BoosterStatus {
    IDLE,
    RUNNING,
    OPTIMIZED,
    ACTION_OPENED,
    WARNING
}

enum class SpeedBoosterId(
    val key: String,
    val number: Int,
    val title: String,
    val shortMethod: String,
    val description: String,
    val category: BoosterCategory,
    val actionLabel: String
) {
    CELLULAR_ROUTE_REBIND(
        key = "cellular_route_rebind",
        number = 1,
        title = "Hotspot-Safe Cellular Route Re-Bind",
        shortMethod = "ConnectivityManager · Route Refresh",
        description = "Re-requests the active cellular internet route and re-validates routing tables without turning off your Wi-Fi Hotspot.",
        category = BoosterCategory.AUTO_NETWORK,
        actionLabel = "Re-Bind Route"
    ),
    FIVE_G_NR_LOCK(
        key = "five_g_nr_lock",
        number = 2,
        title = "5G NR Band Lock (Radio Info)",
        shortMethod = "RadioInfo · NR Only / NR-LTE",
        description = "Opens Android's hidden Phone Information console to lock NR Only or NR/LTE and stop drops to slow 3G/4G towers.",
        category = BoosterCategory.SYSTEM_TUNING,
        actionLabel = "Open Radio Info"
    ),
    DNS_FASTEST_RESOLVER(
        key = "dns_fastest_resolver",
        number = 3,
        title = "DNS Cache Warm-Up & Fastest Resolver",
        shortMethod = "Parallel TCP DNS · Private DNS",
        description = "Benchmarks Cloudflare, Google, Quad9, and OpenDNS in parallel, warms DNS lookups, and copies the fastest Private DNS hostname.",
        category = BoosterCategory.AUTO_NETWORK,
        actionLabel = "Optimize DNS"
    ),
    TCP_RRC_WAKE(
        key = "tcp_rrc_wake",
        number = 4,
        title = "Modem RRC Wake & TCP Pre-Warm",
        shortMethod = "RRC_CONNECTED · Latency Wake",
        description = "Wakes the cellular modem from idle power-save sleep into active high-throughput RRC_CONNECTED state and measures wake-up gain.",
        category = BoosterCategory.AUTO_NETWORK,
        actionLabel = "Wake Modem"
    ),
    MTU_PATH_CHECK(
        key = "mtu_path_check",
        number = 5,
        title = "MTU Frame & Fragmentation Inspector",
        shortMethod = "NetworkInterface · MTU Audit",
        description = "Inspects active cellular/Wi-Fi/VPN interface MTU sizes to detect packet fragmentation bottlenecks during 5G tethering.",
        category = BoosterCategory.AUTO_NETWORK,
        actionLabel = "Inspect MTU"
    ),
    DUAL_STACK_PROBE(
        key = "dual_stack_probe",
        number = 6,
        title = "IPv4 vs IPv6 Dual-Stack Benchmark",
        shortMethod = "Dual-Stack Socket RTT",
        description = "Measures real IPv4 and IPv6 socket connect times on your carrier to reveal which IP protocol delivers lower latency.",
        category = BoosterCategory.AUTO_NETWORK,
        actionLabel = "Test IPv4 / IPv6"
    ),
    LINK_REVALIDATOR(
        key = "link_revalidator",
        number = 7,
        title = "HTTP 204 Captive & Stall Re-Validator",
        shortMethod = "gstatic/generate_204 · Validation",
        description = "Runs Android's 204 reachability check and forces NetworkMonitor re-validation to clear 'Connected, no internet' stalls.",
        category = BoosterCategory.AUTO_NETWORK,
        actionLabel = "Validate Link"
    ),
    DATA_SAVER_SHIELD(
        key = "data_saver_shield",
        number = 8,
        title = "Background Bandwidth Shield",
        shortMethod = "Data Saver · Foreground Priority",
        description = "Checks Android Data Saver status and opens Data Usage controls so background apps stop competing for your 5G bandwidth.",
        category = BoosterCategory.SYSTEM_TUNING,
        actionLabel = "Open Data Saver"
    ),
    APN_OPTIMIZER(
        key = "apn_optimizer",
        number = 9,
        title = "Carrier APN Protocol Tuner",
        shortMethod = "APN Settings · IPv4/IPv6 Bearer",
        description = "Opens Carrier APN settings so you can verify IPv4/IPv6 protocol, clear legacy proxies, and enable LTE/NR bearer flags.",
        category = BoosterCategory.SYSTEM_TUNING,
        actionLabel = "Open APN Settings"
    ),
    WIFI_BAND_ESCAPE(
        key = "wifi_band_escape",
        number = 10,
        title = "Weak Wi-Fi Escape & 5G/5GHz Switch",
        shortMethod = "Internet Panel · Transport Switch",
        description = "Opens Android's live Internet Connectivity Panel so you can drop congested 2.4 GHz Wi-Fi and switch straight to 5G or 5 GHz.",
        category = BoosterCategory.SYSTEM_TUNING,
        actionLabel = "Open Internet Panel"
    );

    companion object {
        val autoRunnable: List<SpeedBoosterId> = entries.filter {
            it.category == BoosterCategory.AUTO_NETWORK
        }
    }
}

data class BoosterItemState(
    val id: SpeedBoosterId,
    val status: BoosterStatus = BoosterStatus.IDLE,
    val resultSummary: String = "",
    val metricBadge: String? = null
)

/**
 * Executes 10 genuine Android network optimization & diagnostic methods using public
 * Android ConnectivityManager, Socket, NetworkInterface, and System Settings APIs.
 */
object SpeedBoosterEngine {

    private const val CONNECT_TIMEOUT_MS = 2500

    private val DNS_PRIVATE_HOSTNAMES = mapOf(
        "cloudflare" to "one.one.one.one",
        "google" to "dns.google",
        "quad9" to "dns.quad9.net",
        "opendns" to "dns.opendns.com"
    )

    fun initialBoosterStates(): List<BoosterItemState> =
        SpeedBoosterId.entries.map { BoosterItemState(id = it) }

    suspend fun runBooster(
        context: Context,
        id: SpeedBoosterId,
        preferredRadioTarget: RadioInfoTarget = RadioInfoTarget.AUTO,
        onLaunchRadioInfoFallback: ((String) -> Unit)? = null
    ): BoosterItemState {
        return when (id) {
            SpeedBoosterId.CELLULAR_ROUTE_REBIND -> runCellularRouteRebind(context)
            SpeedBoosterId.FIVE_G_NR_LOCK -> runFiveGNrLock(
                context = context,
                preferredTarget = preferredRadioTarget,
                onFallback = onLaunchRadioInfoFallback
            )
            SpeedBoosterId.DNS_FASTEST_RESOLVER -> runDnsOptimization(context)
            SpeedBoosterId.TCP_RRC_WAKE -> runTcpRrcWake()
            SpeedBoosterId.MTU_PATH_CHECK -> runMtuAudit()
            SpeedBoosterId.DUAL_STACK_PROBE -> runDualStackProbe()
            SpeedBoosterId.LINK_REVALIDATOR -> runHttp204Revalidator(context)
            SpeedBoosterId.DATA_SAVER_SHIELD -> runDataSaverShield(context)
            SpeedBoosterId.APN_OPTIMIZER -> runApnOptimizer(context)
            SpeedBoosterId.WIFI_BAND_ESCAPE -> runWifiBandEscape(context)
        }
    }

    private suspend fun runCellularRouteRebind(context: Context): BoosterItemState {
        val report = HotspotSafeNetworkRefresher.refreshCellularRoute(context)
        return if (report.succeeded) {
            BoosterItemState(
                id = SpeedBoosterId.CELLULAR_ROUTE_REBIND,
                status = BoosterStatus.OPTIMIZED,
                resultSummary = report.message,
                metricBadge = report.latencyMs?.let { "${it} ms" } ?: "ACTIVE"
            )
        } else {
            BoosterItemState(
                id = SpeedBoosterId.CELLULAR_ROUTE_REBIND,
                status = BoosterStatus.WARNING,
                resultSummary = report.message,
                metricBadge = "CHECK DATA"
            )
        }
    }

    private fun runFiveGNrLock(
        context: Context,
        preferredTarget: RadioInfoTarget,
        onFallback: ((String) -> Unit)?
    ): BoosterItemState {
        return when (val result = RadioInfoLauncher.launchRadioInfo(context, preferredTarget)) {
            is RadioInfoLaunchResult.Launched -> BoosterItemState(
                id = SpeedBoosterId.FIVE_G_NR_LOCK,
                status = BoosterStatus.ACTION_OPENED,
                resultSummary = "Opened ${result.target.displayComponent} — select NR only or NR/LTE.",
                metricBadge = "NR / LTE"
            )
            is RadioInfoLaunchResult.Failed -> {
                onFallback?.invoke(result.errorSummary)
                BoosterItemState(
                    id = SpeedBoosterId.FIVE_G_NR_LOCK,
                    status = BoosterStatus.WARNING,
                    resultSummary = "Direct RadioInfo blocked by OEM. Use *#*#4636#*#* dialer fallback.",
                    metricBadge = "OEM LOCKED"
                )
            }
        }
    }

    private suspend fun runDnsOptimization(context: Context): BoosterItemState = withContext(Dispatchers.IO) {
        val results = SpeedTestEngine.benchmarkDnsServers()
        // Pre-warm system DNS cache for common high-bandwidth domains
        listOf("dns.google", "cloudflare.com", "www.google.com", "youtube.com").forEach { host ->
            runCatching { InetAddress.getByName(host) }
        }

        val fastest = results
            .filter { it.reachable == true && it.latencyMs != null }
            .minByOrNull { it.latencyMs ?: Int.MAX_VALUE }

        if (fastest != null) {
            val privateHost = DNS_PRIVATE_HOSTNAMES[fastest.id] ?: "one.one.one.one"
            withContext(Dispatchers.Main) {
                runCatching {
                    val cb = context.getSystemService(ClipboardManager::class.java)
                    cb?.setPrimaryClip(ClipData.newPlainText("Fastest Private DNS", privateHost))
                }
            }
            BoosterItemState(
                id = SpeedBoosterId.DNS_FASTEST_RESOLVER,
                status = BoosterStatus.OPTIMIZED,
                resultSummary = "Fastest: ${fastest.name} (${fastest.latencyMs} ms). Copied '$privateHost' for Private DNS & warmed DNS cache.",
                metricBadge = "${fastest.latencyMs} ms"
            )
        } else {
            BoosterItemState(
                id = SpeedBoosterId.DNS_FASTEST_RESOLVER,
                status = BoosterStatus.WARNING,
                resultSummary = "Could not reach DNS resolvers. Check internet connection.",
                metricBadge = "OFFLINE"
            )
        }
    }

    private suspend fun runTcpRrcWake(): BoosterItemState = withContext(Dispatchers.IO) {
        val coldRtt = measureSocketRtt("1.1.1.1", 443) ?: measureSocketRtt("8.8.8.8", 443)
        // Second & third handshakes once cellular modem transitions from RRC_IDLE to RRC_CONNECTED
        val warm1 = measureSocketRtt("1.1.1.1", 443) ?: measureSocketRtt("8.8.8.8", 443)
        val warm2 = measureSocketRtt("8.8.8.8", 443) ?: measureSocketRtt("1.1.1.1", 443)

        val bestWarm = listOfNotNull(warm1, warm2).minOrNull()
        if (coldRtt != null && bestWarm != null) {
            val savedMs = (coldRtt - bestWarm).coerceAtLeast(0L)
            val summary = if (savedMs > 0L) {
                "Modem active in RRC_CONNECTED: cold ${coldRtt} ms -> warmed ${bestWarm} ms (-${savedMs} ms)."
            } else {
                "Modem already awake and responsive at ${bestWarm} ms handshake RTT."
            }
            BoosterItemState(
                id = SpeedBoosterId.TCP_RRC_WAKE,
                status = BoosterStatus.OPTIMIZED,
                resultSummary = summary,
                metricBadge = "${bestWarm} ms"
            )
        } else {
            BoosterItemState(
                id = SpeedBoosterId.TCP_RRC_WAKE,
                status = BoosterStatus.WARNING,
                resultSummary = "TCP wake-up timed out. Mobile data or Wi-Fi may be disconnected.",
                metricBadge = "TIMEOUT"
            )
        }
    }

    private suspend fun runMtuAudit(): BoosterItemState = withContext(Dispatchers.IO) {
        val activeMtus = runCatching {
            val list = mutableListOf<Pair<String, Int>>()
            val ifaces = NetworkInterface.getNetworkInterfaces()
            while (ifaces != null && ifaces.hasMoreElements()) {
                val iface = ifaces.nextElement()
                if (!iface.isUp || iface.isLoopback) continue
                val hasAddr = iface.inetAddresses.hasMoreElements()
                if (!hasAddr) continue
                val mtu = runCatching { iface.mtu }.getOrDefault(-1)
                if (mtu > 0) list.add(iface.name to mtu)
            }
            list
        }.getOrDefault(emptyList())

        if (activeMtus.isEmpty()) {
            return@withContext BoosterItemState(
                id = SpeedBoosterId.MTU_PATH_CHECK,
                status = BoosterStatus.WARNING,
                resultSummary = "No active non-loopback network interfaces found.",
                metricBadge = "NONE"
            )
        }

        val primary = activeMtus.firstOrNull { (name, _) ->
            name.startsWith("rmnet") || name.startsWith("ccmni") || name.startsWith("wlan0")
        } ?: activeMtus.first()

        val status = if (primary.second in 1280..1500) BoosterStatus.OPTIMIZED else BoosterStatus.WARNING
        val advice = classifyMtuAdvice(primary.second)
        val details = activeMtus.take(3).joinToString(", ") { "${it.first}:${it.second}" }

        BoosterItemState(
            id = SpeedBoosterId.MTU_PATH_CHECK,
            status = status,
            resultSummary = "Active MTU ($details) — $advice",
            metricBadge = "MTU ${primary.second}"
        )
    }

    private suspend fun runDualStackProbe(): BoosterItemState = withContext(Dispatchers.IO) {
        val addresses = runCatching { InetAddress.getAllByName("dns.google").toList() }
            .getOrDefault(emptyList())

        val ipv4 = addresses.firstOrNull { it is Inet4Address }?.hostAddress ?: "8.8.8.8"
        val ipv6 = addresses.firstOrNull { it is Inet6Address }?.hostAddress

        val v4Rtt = measureSocketRtt(ipv4, 443)
        val v6Rtt = ipv6?.let { measureSocketRtt(it, 443) }

        return@withContext when {
            v4Rtt != null && v6Rtt != null -> {
                val winner = if (v6Rtt <= v4Rtt) "IPv6 faster" else "IPv4 faster"
                BoosterItemState(
                    id = SpeedBoosterId.DUAL_STACK_PROBE,
                    status = BoosterStatus.OPTIMIZED,
                    resultSummary = "Dual-stack healthy: IPv4 ${v4Rtt} ms vs IPv6 ${v6Rtt} ms ($winner).",
                    metricBadge = winner.uppercase()
                )
            }
            v4Rtt != null -> BoosterItemState(
                id = SpeedBoosterId.DUAL_STACK_PROBE,
                status = BoosterStatus.OPTIMIZED,
                resultSummary = "IPv4 active (${v4Rtt} ms); IPv6 route unavailable on this network. Keep APN on IPv4/IPv6.",
                metricBadge = "IPv4 ${v4Rtt}ms"
            )
            v6Rtt != null -> BoosterItemState(
                id = SpeedBoosterId.DUAL_STACK_PROBE,
                status = BoosterStatus.OPTIMIZED,
                resultSummary = "IPv6-only active (${v6Rtt} ms). Carrier NAT64/CLAT handling IPv4 traffic.",
                metricBadge = "IPv6 ${v6Rtt}ms"
            )
            else -> BoosterItemState(
                id = SpeedBoosterId.DUAL_STACK_PROBE,
                status = BoosterStatus.WARNING,
                resultSummary = "Neither IPv4 nor IPv6 responded. Check cellular data or refresh route.",
                metricBadge = "NO ROUTE"
            )
        }
    }

    private suspend fun runHttp204Revalidator(context: Context): BoosterItemState = withContext(Dispatchers.IO) {
        val cm = context.applicationContext.getSystemService(ConnectivityManager::class.java)
        val activeNetwork = cm?.activeNetwork
        val caps = activeNetwork?.let { cm.getNetworkCapabilities(it) }
        val hasCaptivePortal = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL) == true

        var httpCode = -1
        val rtt = measureTimeMillis {
            httpCode = runCatching {
                val conn = (URL("https://connectivitycheck.gstatic.com/generate_204")
                    .openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    instanceFollowRedirects = false
                    connectTimeout = 3000
                    readTimeout = 3000
                    useCaches = false
                }
                try {
                    conn.responseCode
                } finally {
                    conn.disconnect()
                }
            }.getOrDefault(-1)
        }

        val healthy = httpCode == 204 || httpCode in 200..299
        if (cm != null && activeNetwork != null) {
            runCatching { cm.reportNetworkConnectivity(activeNetwork, healthy) }
        }

        return@withContext when {
            hasCaptivePortal -> BoosterItemState(
                id = SpeedBoosterId.LINK_REVALIDATOR,
                status = BoosterStatus.WARNING,
                resultSummary = "Captive portal sign-in detected on this network (HTTP $httpCode).",
                metricBadge = "PORTAL"
            )
            healthy -> BoosterItemState(
                id = SpeedBoosterId.LINK_REVALIDATOR,
                status = BoosterStatus.OPTIMIZED,
                resultSummary = "HTTP $httpCode verified in ${rtt} ms. Reported validated connectivity to Android.",
                metricBadge = "HTTP $httpCode"
            )
            else -> BoosterItemState(
                id = SpeedBoosterId.LINK_REVALIDATOR,
                status = BoosterStatus.WARNING,
                resultSummary = "Link failed 204 reachability check. Reported stalled state to trigger Android recovery.",
                metricBadge = "STALLED"
            )
        }
    }

    private fun runDataSaverShield(context: Context): BoosterItemState {
        val cm = context.applicationContext.getSystemService(ConnectivityManager::class.java)
        val statusText = when (cm?.restrictBackgroundStatus) {
            ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED -> "Data Saver ON"
            ConnectivityManager.RESTRICT_BACKGROUND_STATUS_WHITELISTED -> "App Unrestricted"
            else -> "Data Saver OFF"
        }

        val actions = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                add(Settings.ACTION_DATA_USAGE_SETTINGS)
            }
            add(Settings.ACTION_WIRELESS_SETTINGS)
            add(Settings.ACTION_SETTINGS)
        }
        for (action in actions) {
            val opened = runCatching {
                context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                true
            }.getOrDefault(false)
            if (opened) break
        }

        return BoosterItemState(
            id = SpeedBoosterId.DATA_SAVER_SHIELD,
            status = BoosterStatus.ACTION_OPENED,
            resultSummary = "Opened Data Usage settings ($statusText). Enable Data Saver to stop background bandwidth drain.",
            metricBadge = statusText.uppercase()
        )
    }

    private fun runApnOptimizer(context: Context): BoosterItemState {
        SpeedTestEngine.openApnSettings(context)
        return BoosterItemState(
            id = SpeedBoosterId.APN_OPTIMIZER,
            status = BoosterStatus.ACTION_OPENED,
            resultSummary = "Opened APN Settings. Tip: verify APN protocol is IPv4/IPv6 and avoid blank/stale proxy fields.",
            metricBadge = "APN OPENED"
        )
    }

    private fun runWifiBandEscape(context: Context): BoosterItemState {
        val openedPanel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                val intent = Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                true
            }.getOrDefault(false)
        } else {
            false
        }

        if (!openedPanel) {
            SpeedTestEngine.openWifiSettings(context)
        }

        return BoosterItemState(
            id = SpeedBoosterId.WIFI_BAND_ESCAPE,
            status = BoosterStatus.ACTION_OPENED,
            resultSummary = "Opened Android Internet switcher to escape weak 2.4 GHz Wi-Fi onto 5 GHz or 5G cellular.",
            metricBadge = "SWITCHER"
        )
    }

    private fun measureSocketRtt(host: String, port: Int): Long? {
        var ok = false
        val rtt = measureTimeMillis {
            ok = runCatching {
                Socket().use { socket ->
                    socket.connect(InetSocketAddress(host, port), CONNECT_TIMEOUT_MS)
                    true
                }
            }.getOrDefault(false)
        }
        return if (ok) rtt.coerceAtLeast(1L) else null
    }

    internal fun classifyMtuAdvice(mtu: Int): String = when {
        mtu >= 1500 -> "Standard full-frame Ethernet/Wi-Fi/5G MTU (optimal)."
        mtu in 1380..1499 -> "Carrier/5G-encapsulated MTU (healthy for mobile & tethering)."
        mtu in 1280..1379 -> "IPv6 minimum / VPN-tunneled MTU (expect slight overhead)."
        else -> "Unusually low MTU ($mtu) — may cause packet fragmentation."
    }
}
