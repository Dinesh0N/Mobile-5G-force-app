package com.example.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.FiveGPreferences
import com.example.data.QuickSyncPreferences
import com.example.radio.HotspotSafeNetworkRefresher
import com.example.radio.NetworkDiagnosticsProvider
import com.example.radio.NetworkDiagnosticsSnapshot
import com.example.radio.NetworkRefreshReport
import com.example.radio.RadioInfoLaunchResult
import com.example.radio.RadioInfoLauncher
import com.example.radio.RadioInfoTarget
import com.example.radio.RefreshPhase
import com.example.tile.TileAddOutcome
import com.example.tile.TileRequestHelper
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

enum class AppDestination {
    CONSOLE,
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
    val keepaliveEnabled: Boolean = false
)

class FiveGForceViewModel(application: Application) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(
        FiveGForceUiState(
            diagnostics = NetworkDiagnosticsProvider.captureSnapshot(application)
        )
    )
    val uiState: StateFlow<FiveGForceUiState> = _uiState.asStateFlow()

    private val _snackbarMessages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbarMessages: SharedFlow<String> = _snackbarMessages.asSharedFlow()

    private var refreshJob: Job? = null
    private var keepaliveJob: Job? = null

    init {
        observePreferences()
        observeConnectivity()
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

    fun selectDestination(destination: AppDestination) {
        _uiState.update { it.copy(currentDestination = destination) }
    }

    fun refreshDiagnostics() {
        val snapshot = NetworkDiagnosticsProvider.captureSnapshot(getApplication())
        _uiState.update { it.copy(diagnostics = snapshot) }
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

    fun emitSnackbar(message: String) {
        _snackbarMessages.tryEmit(message)
    }

    companion object {
        private const val KEEPALIVE_INTERVAL_MS = 30_000L
    }
}
