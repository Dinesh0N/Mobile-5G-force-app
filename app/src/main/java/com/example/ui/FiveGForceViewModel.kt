package com.example.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.FiveGPreferences
import com.example.data.QuickSyncPreferences
import com.example.radio.BoosterItemState
import com.example.radio.BoosterStatus
import com.example.radio.DnsPingTarget
import com.example.radio.HotspotSafeNetworkRefresher
import com.example.radio.LiveTrafficRate
import com.example.radio.NetworkDiagnosticsProvider
import com.example.radio.NetworkDiagnosticsSnapshot
import com.example.radio.NetworkRefreshReport
import com.example.radio.RadioInfoLaunchResult
import com.example.radio.RadioInfoLauncher
import com.example.radio.RadioInfoTarget
import com.example.radio.RefreshPhase
import com.example.radio.SpeedBoosterEngine
import com.example.radio.SpeedBoosterId
import com.example.radio.SpeedTestEngine
import com.example.radio.SpeedTestPayload
import com.example.radio.SpeedTestPhase
import com.example.radio.SpeedTestProgress
import com.example.radio.SpeedTestRecord
import com.example.tile.TileAddOutcome
import com.example.tile.TileRequestHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class AppDestination {
    CONSOLE,
    SPEED_TEST,
    BOOSTER,
    MODES
}

data class FallbackDialogState(
    val attemptedTarget: String,
    val reason: String
)

data class FiveGForceUiState(
    val currentDestination: AppDestination = AppDestination.CONSOLE,
    val preferences: FiveGPreferences = FiveGPreferences(),
    val diagnostics: NetworkDiagnosticsSnapshot = NetworkDiagnosticsSnapshot(),
    val supportsOneTapTileAdd: Boolean = TileRequestHelper.supportsOneTapAdd,
    val showManualTileGuide: Boolean = false,
    val fallbackDialog: FallbackDialogState? = null,
    val isRefreshingNetwork: Boolean = false,
    val refreshReport: NetworkRefreshReport = NetworkRefreshReport(),
    val keepaliveEnabled: Boolean = false,
    val speedTestProgress: SpeedTestProgress = SpeedTestProgress(),
    val selectedPayload: SpeedTestPayload = SpeedTestPayload.STANDARD,
    val dnsTargets: List<DnsPingTarget> = SpeedTestEngine.defaultDnsTargets,
    val isBenchmarkingDns: Boolean = false,
    val liveTrafficRate: LiveTrafficRate = LiveTrafficRate(),
    val boosterStates: List<BoosterItemState> = SpeedBoosterEngine.initialBoosterStates(),
    val isAutoBoostingAll: Boolean = false,
    val lastAutoBoostSummary: String = ""
) {
    val isSpeedTestRunning: Boolean
        get() = speedTestProgress.phase == SpeedTestPhase.PING ||
            speedTestProgress.phase == SpeedTestPhase.DOWNLOAD ||
            speedTestProgress.phase == SpeedTestPhase.UPLOAD

    val optimizedBoosterCount: Int
        get() = boosterStates.count {
            it.status == BoosterStatus.OPTIMIZED || it.status == BoosterStatus.ACTION_OPENED
        }
}

class FiveGForceViewModel(application: Application) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(FiveGForceUiState())
    val uiState: StateFlow<FiveGForceUiState> = _uiState.asStateFlow()

    private val _snackbarMessages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbarMessages: SharedFlow<String> = _snackbarMessages.asSharedFlow()

    private var diagnosticsJob: Job? = null
    private var trafficJob: Job? = null
    private var refreshJob: Job? = null
    private var keepaliveJob: Job? = null
    private var speedTestJob: Job? = null
    private var dnsJob: Job? = null
    private var boosterJob: Job? = null
    private val singleBoosterJobs = mutableMapOf<SpeedBoosterId, Job>()

    init {
        observePreferences()
        observeConnectivity()
        refreshDiagnostics()
    }

    private fun observePreferences() {
        viewModelScope.launch {
            QuickSyncPreferences.observe(getApplication()).collect { prefs ->
                _uiState.update { it.copy(preferences = prefs) }
            }
        }
    }

    private fun observeConnectivity() {
        viewModelScope.launch {
            NetworkDiagnosticsProvider.observeNetworkChanges(getApplication()).collect {
                refreshDiagnostics()
            }
        }
    }

    /**
     * Pauses TrafficStats polling when the UI moves to background to conserve battery & CPU.
     */
    fun setForegroundActive(active: Boolean) {
        if (active) {
            if (trafficJob?.isActive == true) return
            trafficJob = viewModelScope.launch(Dispatchers.IO) {
                var (prevRx, prevTx) = SpeedTestEngine.snapshotTotalTrafficBytes()
                var prevTimeMs = System.currentTimeMillis()
                while (true) {
                    delay(TRAFFIC_SAMPLE_INTERVAL_MS)
                    val (currRx, currTx) = SpeedTestEngine.snapshotTotalTrafficBytes()
                    val nowMs = System.currentTimeMillis()
                    val elapsedSec = ((nowMs - prevTimeMs).coerceAtLeast(100L)) / 1000.0
                    val rxDelta = (currRx - prevRx).coerceAtLeast(0L)
                    val txDelta = (currTx - prevTx).coerceAtLeast(0L)
                    prevRx = currRx
                    prevTx = currTx
                    prevTimeMs = nowMs

                    _uiState.update {
                        it.copy(
                            liveTrafficRate = LiveTrafficRate(
                                rxKbps = (rxDelta / 1024.0) / elapsedSec,
                                txKbps = (txDelta / 1024.0) / elapsedSec
                            )
                        )
                    }
                }
            }
        } else {
            trafficJob?.cancel()
            trafficJob = null
        }
    }

    fun selectDestination(destination: AppDestination) {
        _uiState.update { it.copy(currentDestination = destination) }
    }

    fun refreshDiagnostics() {
        diagnosticsJob?.cancel()
        diagnosticsJob = viewModelScope.launch {
            val snapshot = withContext(Dispatchers.IO) {
                NetworkDiagnosticsProvider.captureSnapshot(getApplication())
            }
            _uiState.update { it.copy(diagnostics = snapshot) }
        }
    }

    fun launchRadioInfo(activityContext: Context) {
        val preferred = _uiState.value.preferences.preferredTarget
        when (val result = RadioInfoLauncher.launchRadioInfo(activityContext, preferred)) {
            is RadioInfoLaunchResult.Launched -> {
                QuickSyncPreferences.recordLastLaunch(activityContext, result.target)
                val msg = activityContext.getString(
                    R.string.snackbar_launched_target,
                    result.target.displayComponent
                )
                _snackbarMessages.tryEmit(msg)
            }
            is RadioInfoLaunchResult.Failed -> {
                val primaryTarget = result.attemptedTargets.firstOrNull()?.displayComponent
                    ?: RadioInfoTarget.PHONE_RADIO_INFO.displayComponent
                _uiState.update {
                    it.copy(
                        fallbackDialog = FallbackDialogState(
                            attemptedTarget = primaryTarget,
                            reason = result.errorSummary
                        )
                    )
                }
            }
        }
    }

    fun showFallbackFromTile(reason: String) {
        val preferred = _uiState.value.preferences.preferredTarget
        val targetLabel = if (preferred == RadioInfoTarget.AUTO) {
            RadioInfoTarget.PHONE_RADIO_INFO.displayComponent
        } else {
            preferred.displayComponent
        }
        _uiState.update {
            it.copy(
                fallbackDialog = FallbackDialogState(
                    attemptedTarget = targetLabel,
                    reason = reason
                )
            )
        }
    }

    fun dismissFallbackDialog() {
        _uiState.update { it.copy(fallbackDialog = null) }
    }

    fun selectPreferredTarget(target: RadioInfoTarget) {
        viewModelScope.launch {
            QuickSyncPreferences.setPreferredTarget(getApplication(), target)
        }
    }

    fun requestAddQuickSettingsTile(activityContext: Context) {
        if (!TileRequestHelper.supportsOneTapAdd) {
            _uiState.update { it.copy(showManualTileGuide = true) }
            return
        }
        TileRequestHelper.requestAddTile(activityContext) { outcome ->
            when (outcome) {
                TileAddOutcome.ADDED -> {
                    QuickSyncPreferences.setTileAdded(activityContext, true)
                    _snackbarMessages.tryEmit(
                        activityContext.getString(R.string.qs_tile_request_added)
                    )
                }
                TileAddOutcome.ALREADY_ADDED -> {
                    QuickSyncPreferences.setTileAdded(activityContext, true)
                    _snackbarMessages.tryEmit(
                        activityContext.getString(R.string.qs_tile_request_already_added)
                    )
                }
                TileAddOutcome.DECLINED -> {
                    _snackbarMessages.tryEmit(
                        activityContext.getString(R.string.qs_tile_request_declined)
                    )
                }
                TileAddOutcome.UNSUPPORTED_API -> {
                    _uiState.update { it.copy(showManualTileGuide = true) }
                }
            }
        }
    }

    fun toggleManualTileGuide(show: Boolean) {
        _uiState.update { it.copy(showManualTileGuide = show) }
    }

    fun openDialerFallback(activityContext: Context) {
        dismissFallbackDialog()
        RadioInfoLauncher.openTestingDialer(activityContext)
    }

    fun openMobileSettingsFallback(activityContext: Context) {
        dismissFallbackDialog()
        RadioInfoLauncher.openMobileNetworkSettings(activityContext)
    }

    fun refreshNetworkHotspotSafe(silent: Boolean = false) {
        if (refreshJob?.isActive == true) return
        refreshJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isRefreshingNetwork = true,
                    refreshReport = it.refreshReport.copy(phase = RefreshPhase.REQUESTING_CELLULAR)
                )
            }

            val report = HotspotSafeNetworkRefresher.refreshCellularRoute(
                context = getApplication(),
                onPhaseChanged = { phase ->
                    _uiState.update { state ->
                        state.copy(
                            refreshReport = state.refreshReport.copy(phase = phase)
                        )
                    }
                }
            )

            val freshDiagnostics = NetworkDiagnosticsProvider.captureSnapshot(getApplication())
            _uiState.update {
                it.copy(
                    isRefreshingNetwork = false,
                    refreshReport = report,
                    diagnostics = freshDiagnostics
                )
            }

            if (!silent && report.message.isNotBlank()) {
                _snackbarMessages.tryEmit(report.message)
            }
        }
    }

    fun setKeepaliveEnabled(enabled: Boolean) {
        _uiState.update { it.copy(keepaliveEnabled = enabled) }
        keepaliveJob?.cancel()
        keepaliveJob = null
        if (enabled) {
            keepaliveJob = viewModelScope.launch {
                while (true) {
                    refreshNetworkHotspotSafe(silent = true)
                    delay(KEEPALIVE_INTERVAL_MS)
                }
            }
        }
    }

    fun requestAddRefreshQuickSettingsTile(activityContext: Context) {
        if (!TileRequestHelper.supportsOneTapAdd) {
            _uiState.update { it.copy(showManualTileGuide = true) }
            return
        }
        TileRequestHelper.requestAddRefreshTile(activityContext) { outcome ->
            when (outcome) {
                TileAddOutcome.ADDED -> {
                    _snackbarMessages.tryEmit(
                        activityContext.getString(R.string.qs_refresh_tile_added)
                    )
                }
                TileAddOutcome.ALREADY_ADDED -> {
                    _snackbarMessages.tryEmit(
                        activityContext.getString(R.string.qs_refresh_tile_already_added)
                    )
                }
                TileAddOutcome.DECLINED -> {
                    _snackbarMessages.tryEmit(
                        activityContext.getString(R.string.qs_tile_request_declined)
                    )
                }
                TileAddOutcome.UNSUPPORTED_API -> {
                    _uiState.update { it.copy(showManualTileGuide = true) }
                }
            }
        }
    }

    fun selectSpeedPayload(payload: SpeedTestPayload) {
        if (_uiState.value.isSpeedTestRunning) return
        _uiState.update { it.copy(selectedPayload = payload) }
    }

    fun startOrStopSpeedTest() {
        if (_uiState.value.isSpeedTestRunning) {
            speedTestJob?.cancel()
            speedTestJob = null
            _uiState.update {
                it.copy(
                    speedTestProgress = SpeedTestProgress(
                        phase = SpeedTestPhase.IDLE,
                        statusNote = "Speed test stopped"
                    )
                )
            }
            return
        }

        val payload = _uiState.value.selectedPayload
        speedTestJob = viewModelScope.launch {
            val finalResult = SpeedTestEngine.runFullSpeedTest(
                payload = payload,
                onProgress = { progress ->
                    _uiState.update { it.copy(speedTestProgress = progress) }
                }
            )

            if (finalResult.phase == SpeedTestPhase.COMPLETE) {
                val diag = NetworkDiagnosticsProvider.captureSnapshot(getApplication())
                _uiState.update { it.copy(diagnostics = diag) }
                val networkLabel = diag.radioGeneration
                    ?.takeIf { diag.isCellularActive }
                    ?: diag.activeTransport
                val record = SpeedTestRecord(
                    timestampMs = System.currentTimeMillis(),
                    downloadMbps = finalResult.downloadMbps ?: 0.0,
                    uploadMbps = finalResult.uploadMbps ?: 0.0,
                    pingMs = finalResult.pingMs ?: 0,
                    jitterMs = finalResult.jitterMs ?: 0,
                    networkLabel = networkLabel,
                    carrierName = diag.carrierName
                )
                QuickSyncPreferences.saveSpeedTestRecord(getApplication(), record)
            }
        }
    }

    fun clearSpeedHistory() {
        viewModelScope.launch {
            QuickSyncPreferences.clearSpeedTestHistory(getApplication())
            _snackbarMessages.tryEmit(
                getApplication<Application>().getString(R.string.speed_history_cleared)
            )
        }
    }

    fun runDnsBenchmark() {
        if (dnsJob?.isActive == true) return
        dnsJob = viewModelScope.launch {
            _uiState.update { it.copy(isBenchmarkingDns = true) }
            val results = SpeedTestEngine.benchmarkDnsServers()
            _uiState.update {
                it.copy(
                    isBenchmarkingDns = false,
                    dnsTargets = results
                )
            }
        }
    }

    fun openApnSettings(activityContext: Context) {
        SpeedTestEngine.openApnSettings(activityContext)
    }

    fun openHotspotSettings(activityContext: Context) {
        SpeedTestEngine.openHotspotSettings(activityContext)
    }

    fun openWifiSettings(activityContext: Context) {
        SpeedTestEngine.openWifiSettings(activityContext)
    }

    fun openWirelessSettings(activityContext: Context) {
        SpeedTestEngine.openWirelessSettings(activityContext)
    }

    fun runSingleBooster(activityContext: Context, id: SpeedBoosterId) {
        if (boosterJob?.isActive == true || singleBoosterJobs[id]?.isActive == true) return
        singleBoosterJobs[id] = viewModelScope.launch {
            updateBoosterItem(id) { it.copy(status = BoosterStatus.RUNNING) }
            val result = SpeedBoosterEngine.runBooster(
                context = activityContext,
                id = id,
                preferredRadioTarget = _uiState.value.preferences.preferredTarget,
                onLaunchRadioInfoFallback = { reason -> showFallbackFromTile(reason) }
            )
            updateBoosterItem(id) { result }
            refreshDiagnostics()
            if (result.resultSummary.isNotBlank()) {
                _snackbarMessages.tryEmit(result.resultSummary)
            }
        }
    }

    fun runAllAutoBoosters(activityContext: Context) {
        if (boosterJob?.isActive == true) return
        boosterJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isAutoBoostingAll = true,
                    lastAutoBoostSummary = ""
                )
            }
            var passed = 0
            val targets = SpeedBoosterId.autoRunnable
            for (id in targets) {
                updateBoosterItem(id) { it.copy(status = BoosterStatus.RUNNING) }
                val result = SpeedBoosterEngine.runBooster(
                    context = activityContext,
                    id = id,
                    preferredRadioTarget = _uiState.value.preferences.preferredTarget
                )
                updateBoosterItem(id) { result }
                if (result.status == BoosterStatus.OPTIMIZED) {
                    passed++
                }
            }
            refreshDiagnostics()
            val summary = "Smart Auto-Boost complete: $passed/${targets.size} active optimizations verified."
            _uiState.update {
                it.copy(
                    isAutoBoostingAll = false,
                    lastAutoBoostSummary = summary
                )
            }
            _snackbarMessages.tryEmit(summary)
        }
    }

    private fun updateBoosterItem(
        id: SpeedBoosterId,
        transform: (BoosterItemState) -> BoosterItemState
    ) {
        _uiState.update { state ->
            state.copy(
                boosterStates = state.boosterStates.map { item ->
                    if (item.id == id) transform(item) else item
                }
            )
        }
    }

    fun emitSnackbar(message: String) {
        _snackbarMessages.tryEmit(message)
    }

    override fun onCleared() {
        super.onCleared()
        diagnosticsJob?.cancel()
        trafficJob?.cancel()
        refreshJob?.cancel()
        keepaliveJob?.cancel()
        speedTestJob?.cancel()
        dnsJob?.cancel()
        boosterJob?.cancel()
        singleBoosterJobs.values.forEach { it.cancel() }
        singleBoosterJobs.clear()
    }

    companion object {
        private const val KEEPALIVE_INTERVAL_MS = 30_000L
        private const val TRAFFIC_SAMPLE_INTERVAL_MS = 1_500L
    }
}

