package com.example.tile

import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.example.R
import com.example.radio.HotspotSafeNetworkRefresher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Companion Quick Settings Tile ('Net Refresh') that refreshes and re-validates
 * the cellular internet route directly from the shade without turning off Wi-Fi Hotspot.
 */
class NetworkRefreshTileService : TileService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var activeRefreshJob: Job? = null

    override fun onStartListening() {
        super.onStartListening()
        val hotspot = HotspotSafeNetworkRefresher.detectHotspotStatus()
        updateTileState(
            state = if (hotspot.isActive) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE,
            subtitle = if (hotspot.isActive) {
                getString(R.string.tile_refresh_subtitle_hotspot_on)
            } else {
                getString(R.string.tile_refresh_subtitle_ready)
            }
        )
    }

    override fun onClick() {
        super.onClick()
        if (activeRefreshJob?.isActive == true) return

        updateTileState(
            state = Tile.STATE_ACTIVE,
            subtitle = getString(R.string.tile_refresh_subtitle_running)
        )

        activeRefreshJob = serviceScope.launch {
            val report = HotspotSafeNetworkRefresher.refreshCellularRoute(applicationContext)
            val subtitle = if (report.succeeded) {
                val rtt = report.latencyMs?.let { "${it} ms" } ?: "OK"
                if (report.hotspotProtected) {
                    getString(R.string.tile_refresh_subtitle_ok_hotspot, rtt)
                } else {
                    getString(R.string.tile_refresh_subtitle_ok, rtt)
                }
            } else {
                getString(R.string.tile_refresh_subtitle_stalled)
            }
            updateTileState(
                state = if (report.succeeded) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE,
                subtitle = subtitle
            )
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }

    private fun updateTileState(state: Int, subtitle: String) {
        val tile = qsTile ?: return
        tile.label = getString(R.string.tile_label_net_refresh)
        tile.state = state
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = subtitle
        }
        tile.updateTile()
    }
}
