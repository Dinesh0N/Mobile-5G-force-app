package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.example.radio.RadioInfoLaunchActivity
import com.example.ui.FiveGForceApp
import com.example.ui.FiveGForceViewModel
import com.example.ui.theme.MyApplicationTheme

class MainActivity : ComponentActivity() {

    private val viewModel: FiveGForceViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingFallbackIntent(intent)

        setContent {
            MyApplicationTheme {
                FiveGForceApp(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingFallbackIntent(intent)
    }

    private fun handleIncomingFallbackIntent(intent: Intent?) {
        val reason = intent?.getStringExtra(RadioInfoLaunchActivity.EXTRA_FALLBACK_REASON)
        if (!reason.isNullOrBlank()) {
            viewModel.showFallbackFromTile(reason)
            intent.removeExtra(RadioInfoLaunchActivity.EXTRA_FALLBACK_REASON)
        }
    }
}
