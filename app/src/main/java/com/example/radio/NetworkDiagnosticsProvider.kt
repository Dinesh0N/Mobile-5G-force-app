package com.example.radio

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import android.telephony.TelephonyDisplayInfo
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

data class NetworkDiagnosticsSnapshot(
    val activeTransport: String = "Checking...",
    val isCellularActive: Boolean = false,
    val isWifiActive: Boolean = false,
    val downstreamMbps: Int? = null,
    val upstreamMbps: Int? = null,
    val carrierName: String? = null,
    val radioGeneration: String? = null,
    val isFiveGDetected: Boolean = false,
    val hasPhoneStatePermission: Boolean = false,
    val deviceSummary: String = "",
    val hotspotStatus: HotspotStatus = HotspotStatus(),
    val signalTelemetry: SignalTelemetry = SignalTelemetry(),
    val targetProbes: List<TargetProbeResult> = emptyList()
) {
    val hasAnyResolvableTarget: Boolean
        get() = targetProbes.any { it.isResolvable }

    val primaryResolvableTarget: TargetProbeResult?
        get() = targetProbes.firstOrNull { it.isResolvable }
}

/**
 * Reads genuine device connectivity, carrier, telephony generation, and PackageManager
 * RadioInfo intent availability directly from Android system services.
 */
object NetworkDiagnosticsProvider {

    fun captureSnapshot(
        context: Context,
        overrideDisplayInfoType: Int? = null
    ): NetworkDiagnosticsSnapshot {
        val appContext = context.applicationContext
        val cm = appContext.getSystemService(ConnectivityManager::class.java)
        val tm = appContext.getSystemService(TelephonyManager::class.java)

        val activeNetwork = cm?.activeNetwork
        val capabilities = activeNetwork?.let { cm.getNetworkCapabilities(it) }

        val isCellular = capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true
        val isWifi = capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        val isEthernet = capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true

        val transportLabel = when {
            isCellular && isWifi -> "Cellular + Wi-Fi"
            isCellular -> "Cellular Mobile Data"
            isWifi -> "Wi-Fi"
            isEthernet -> "Ethernet"
            capabilities != null -> "Connected"
            else -> "Offline"
        }

        val downKbps = capabilities?.linkDownstreamBandwidthKbps?.takeIf { it > 0 }
        val upKbps = capabilities?.linkUpstreamBandwidthKbps?.takeIf { it > 0 }

        val carrier = tm?.networkOperatorName?.takeIf { it.isNotBlank() }
            ?: tm?.simOperatorName?.takeIf { it.isNotBlank() }

        val hasPhoneState = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED

        val (radioLabel, isFiveG) = readRadioGeneration(
            telephonyManager = tm,
            hasPhoneStatePermission = hasPhoneState,
            overrideDisplayInfoType = overrideDisplayInfoType
        )

        val manufacturer = Build.MANUFACTURER.replaceFirstChar { it.uppercaseChar() }
        val model = Build.MODEL
        val deviceName = if (model.startsWith(manufacturer, ignoreCase = true)) {
            model
        } else {
            "$manufacturer $model"
        }
        val deviceSummary = "$deviceName · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"

        return NetworkDiagnosticsSnapshot(
            activeTransport = transportLabel,
            isCellularActive = isCellular,
            isWifiActive = isWifi,
            downstreamMbps = downKbps?.let { (it / 1000).coerceAtLeast(1) },
            upstreamMbps = upKbps?.let { (it / 1000).coerceAtLeast(1) },
            carrierName = carrier,
            radioGeneration = radioLabel,
            isFiveGDetected = isFiveG,
            hasPhoneStatePermission = hasPhoneState,
            deviceSummary = deviceSummary,
            hotspotStatus = HotspotSafeNetworkRefresher.detectHotspotStatus(),
            signalTelemetry = SpeedTestEngine.readSignalTelemetry(appContext),
            targetProbes = RadioInfoLauncher.probeTargets(appContext)
        )
    }

    /**
     * Emits signals whenever the system default network changes so the diagnostics dashboard stays live.
     */
    fun observeNetworkChanges(context: Context): Flow<Unit> = callbackFlow {
        val cm = context.applicationContext.getSystemService(ConnectivityManager::class.java)
        if (cm == null) {
            close()
            return@callbackFlow
        }
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                trySend(Unit)
            }

            override fun onLost(network: Network) {
                trySend(Unit)
            }

            override fun onCapabilitiesChanged(
                network: Network,
                networkCapabilities: NetworkCapabilities
            ) {
                trySend(Unit)
            }
        }
        runCatching {
            cm.registerDefaultNetworkCallback(callback)
        }
        awaitClose {
            runCatching { cm.unregisterNetworkCallback(callback) }
        }
    }

    @SuppressLint("MissingPermission")
    private fun readRadioGeneration(
        telephonyManager: TelephonyManager?,
        hasPhoneStatePermission: Boolean,
        overrideDisplayInfoType: Int?
    ): Pair<String?, Boolean> {
        if (telephonyManager == null) return null to false

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && overrideDisplayInfoType != null) {
            when (overrideDisplayInfoType) {
                TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_NSA -> return "5G NR (NSA)" to true
                TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_ADVANCED -> return "5G NR Advanced (SA/mmWave)" to true
                TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_LTE_CA -> return "4G LTE-A (CA)" to false
                TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_LTE_ADVANCED_PRO -> return "4G LTE Advanced Pro" to false
            }
        }

        val canReadDataType = hasPhoneStatePermission || Build.VERSION.SDK_INT < Build.VERSION_CODES.R
        if (!canReadDataType) return null to false

        val dataType = runCatching { telephonyManager.dataNetworkType }
            .getOrDefault(TelephonyManager.NETWORK_TYPE_UNKNOWN)

        return mapNetworkType(dataType)
    }

    private fun mapNetworkType(networkType: Int): Pair<String, Boolean> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            networkType == TelephonyManager.NETWORK_TYPE_NR
        ) {
            return "5G NR" to true
        }
        return when (networkType) {
            TelephonyManager.NETWORK_TYPE_LTE -> "4G LTE" to false
            TelephonyManager.NETWORK_TYPE_IWLAN -> "IWLAN (Wi-Fi Calling)" to false
            TelephonyManager.NETWORK_TYPE_HSPAP -> "3G HSPA+" to false
            TelephonyManager.NETWORK_TYPE_HSPA,
            TelephonyManager.NETWORK_TYPE_HSDPA,
            TelephonyManager.NETWORK_TYPE_HSUPA -> "3G HSPA" to false
            TelephonyManager.NETWORK_TYPE_UMTS,
            TelephonyManager.NETWORK_TYPE_EVDO_0,
            TelephonyManager.NETWORK_TYPE_EVDO_A,
            TelephonyManager.NETWORK_TYPE_EVDO_B -> "3G UMTS" to false
            TelephonyManager.NETWORK_TYPE_EDGE,
            TelephonyManager.NETWORK_TYPE_GPRS,
            TelephonyManager.NETWORK_TYPE_GSM -> "2G GSM/EDGE" to false
            TelephonyManager.NETWORK_TYPE_UNKNOWN -> "Standby / Unknown" to false
            else -> "Cellular (Type $networkType)" to false
        }
    }
}
