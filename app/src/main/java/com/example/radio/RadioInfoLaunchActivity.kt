package com.example.radio

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import com.example.MainActivity
import com.example.data.QuickSyncPreferences

/**
 * Translucent zero-flicker launcher activity invoked by the '5G Force' Quick Settings Tile.
 * Immediately executes the system Radio Info intent (com.android.phone.settings.RadioInfo)
 * within the foreground launch window and gracefully opens the fallback guide if blocked by OEM.
 */
@SuppressLint("CustomSplashScreen")
class RadioInfoLaunchActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val preferredTarget = QuickSyncPreferences.getPreferredTarget(this)
        when (val result = RadioInfoLauncher.launchRadioInfo(this, preferredTarget)) {
            is RadioInfoLaunchResult.Launched -> {
                QuickSyncPreferences.recordLastLaunch(this, result.target)
            }
            is RadioInfoLaunchResult.Failed -> {
                val fallbackIntent = Intent(this, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    putExtra(EXTRA_FALLBACK_REASON, result.errorSummary)
                }
                startActivity(fallbackIntent)
            }
        }
        finish()
    }

    companion object {
        const val EXTRA_FROM_TILE = "extra_from_tile"
        const val EXTRA_FALLBACK_REASON = "extra_fallback_reason"
    }
}
