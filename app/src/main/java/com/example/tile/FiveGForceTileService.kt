package com.example.tile

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.example.R
import com.example.data.QuickSyncPreferences
import com.example.radio.RadioInfoLaunchActivity

/**
 * Android Quick Settings Tile named '5G Force'.
 * Tapping this tile collapses the notification shade and immediately launches
 * Android's Radio Info settings (com.android.phone.settings.RadioInfo) for NR Only / NR/LTE selection.
 */
class FiveGForceTileService : TileService() {

    override fun onTileAdded() {
        super.onTileAdded()
        QuickSyncPreferences.setTileAdded(this, true)
        refreshTileVisuals()
    }

    override fun onTileRemoved() {
        super.onTileRemoved()
        QuickSyncPreferences.setTileAdded(this, false)
    }

    override fun onStartListening() {
        super.onStartListening()
        QuickSyncPreferences.setTileAdded(this, true)
        refreshTileVisuals()
    }

    override fun onClick() {
        super.onClick()
        unlockAndRun {
            launchRadioInfoAndCollapse()
        }
    }

    private fun launchRadioInfoAndCollapse() {
        val intent = Intent(this, RadioInfoLaunchActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(RadioInfoLaunchActivity.EXTRA_FROM_TILE, true)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pendingIntent = PendingIntent.getActivity(
                this,
                REQUEST_CODE_LAUNCH_RADIO_INFO,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            startActivityAndCollapse(pendingIntent)
        } else {
            startActivityAndCollapseLegacy(intent)
        }
    }

    @Suppress("DEPRECATION")
    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun startActivityAndCollapseLegacy(intent: Intent) {
        startActivityAndCollapse(intent)
    }

    private fun refreshTileVisuals() {
        val tile = qsTile ?: return
        tile.label = getString(R.string.tile_label_5g_force)

        val isCellularActive = isCellularTransportActive()
        tile.state = if (isCellularActive) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = if (isCellularActive) {
                getString(R.string.tile_subtitle_cellular)
            } else {
                getString(R.string.tile_subtitle_ready)
            }
        }

        tile.updateTile()
    }

    private fun isCellularTransportActive(): Boolean {
        val cm = getSystemService(ConnectivityManager::class.java) ?: return false
        val activeNetwork = cm.activeNetwork ?: return false
        val capabilities = cm.getNetworkCapabilities(activeNetwork) ?: return false
        return capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
    }

    companion object {
        private const val REQUEST_CODE_LAUNCH_RADIO_INFO = 5005
    }
}
