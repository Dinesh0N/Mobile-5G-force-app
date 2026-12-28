package com.example.tile

import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.Icon
import android.os.Build
import com.example.R

enum class TileAddOutcome {
    ADDED,
    ALREADY_ADDED,
    DECLINED,
    UNSUPPORTED_API
}

/**
 * Triggers Android 13+ (API 33+) native StatusBarManager.requestAddTileService dialog
 * so users can add the '5G Force' Quick Settings Tile in one tap.
 */
object TileRequestHelper {

    val supportsOneTapAdd: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    fun requestAddTile(
        context: Context,
        onOutcome: (TileAddOutcome) -> Unit
    ) {
        requestServiceTile(
            context = context,
            serviceClass = FiveGForceTileService::class.java,
            labelRes = R.string.tile_label_5g_force,
            iconRes = R.drawable.ic_tile_5g,
            onOutcome = onOutcome
        )
    }

    fun requestAddRefreshTile(
        context: Context,
        onOutcome: (TileAddOutcome) -> Unit
    ) {
        requestServiceTile(
            context = context,
            serviceClass = NetworkRefreshTileService::class.java,
            labelRes = R.string.tile_label_net_refresh,
            iconRes = R.drawable.ic_tile_refresh_net,
            onOutcome = onOutcome
        )
    }

    private fun requestServiceTile(
        context: Context,
        serviceClass: Class<*>,
        labelRes: Int,
        iconRes: Int,
        onOutcome: (TileAddOutcome) -> Unit
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            onOutcome(TileAddOutcome.UNSUPPORTED_API)
            return
        }

        val statusBarManager = context.getSystemService(StatusBarManager::class.java)
        if (statusBarManager == null) {
            onOutcome(TileAddOutcome.UNSUPPORTED_API)
            return
        }

        val componentName = ComponentName(context, serviceClass)
        val label = context.getString(labelRes)
        val icon = Icon.createWithResource(context, iconRes)

        statusBarManager.requestAddTileService(
            componentName,
            label,
            icon,
            context.mainExecutor
        ) { resultCode ->
            val outcome = when (resultCode) {
                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED -> TileAddOutcome.ADDED
                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> TileAddOutcome.ALREADY_ADDED
                else -> TileAddOutcome.DECLINED
            }
            onOutcome(outcome)
        }
    }
}
