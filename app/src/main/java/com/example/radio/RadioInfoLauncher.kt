package com.example.radio

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.net.toUri

/**
 * Resolves and executes Android's hidden Radio Info system intents (such as
 * com.android.phone.settings.RadioInfo) with multi-version OEM fallback support.
 */
object RadioInfoLauncher {

    const val TESTING_DIAL_CODE = "*#*#4636#*#*"

    /**
     * Returns the ordered list of concrete targets to attempt based on user preference.
     */
    fun buildAttemptOrder(
        preferredTarget: RadioInfoTarget,
        sdkInt: Int = Build.VERSION.SDK_INT
    ): List<RadioInfoTarget> {
        val defaultOrder = if (sdkInt >= Build.VERSION_CODES.R) {
            listOf(
                RadioInfoTarget.PHONE_RADIO_INFO,
                RadioInfoTarget.SETTINGS_RADIO_INFO,
                RadioInfoTarget.TESTING_SETTINGS
            )
        } else {
            listOf(
                RadioInfoTarget.SETTINGS_RADIO_INFO,
                RadioInfoTarget.PHONE_RADIO_INFO,
                RadioInfoTarget.TESTING_SETTINGS
            )
        }

        return if (preferredTarget == RadioInfoTarget.AUTO) {
            defaultOrder
        } else {
            listOf(preferredTarget) + defaultOrder.filterNot { it == preferredTarget }
        }
    }

    /**
     * Probes which Radio Info targets exist on the current device using PackageManager.
     */
    fun probeTargets(context: Context): List<TargetProbeResult> {
        val pm = context.packageManager
        return RadioInfoTarget.concreteTargets.map { target ->
            val intent = target.toIntent()
            val resolveInfo = if (intent != null) {
                resolveActivityCompat(pm, intent)
            } else {
                null
            }
            TargetProbeResult(
                target = target,
                isResolvable = resolveInfo != null,
                isExported = resolveInfo?.activityInfo?.exported == true
            )
        }
    }

    /**
     * Attempts to launch Android's Radio Info activity immediately so the user can pick
     * 'NR only' or 'NR/LTE'. Cascades gracefully across Android 11+ and legacy targets.
     */
    fun launchRadioInfo(
        context: Context,
        preferredTarget: RadioInfoTarget = RadioInfoTarget.AUTO
    ): RadioInfoLaunchResult {
        val targets = buildAttemptOrder(preferredTarget)
        val errors = mutableListOf<String>()

        for (target in targets) {
            val intent = target.toIntent() ?: continue
            try {
                context.startActivity(intent)
                return RadioInfoLaunchResult.Launched(target)
            } catch (e: SecurityException) {
                errors.add("${target.displayComponent}: permission denied by OEM")
            } catch (e: ActivityNotFoundException) {
                errors.add("${target.displayComponent}: activity not found")
            } catch (e: Exception) {
                errors.add("${target.displayComponent}: ${e.javaClass.simpleName}")
            }
        }

        val summary = if (errors.isEmpty()) {
            "No Radio Info activity was found on this device."
        } else {
            errors.first()
        }
        return RadioInfoLaunchResult.Failed(
            attemptedTargets = targets,
            errorSummary = summary
        )
    }

    /**
     * Opens the device's phone dialer pre-filled with *#*#4636#*#* as a zero-permission OEM fallback.
     */
    fun openTestingDialer(context: Context): Boolean {
        val dialIntent = Intent(Intent.ACTION_DIAL).apply {
            data = "tel:${Uri.encode(TESTING_DIAL_CODE)}".toUri()
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(dialIntent)
            true
        }.getOrDefault(false)
    }

    /**
     * Opens Android's standard Mobile Network / Data settings screen as a secondary fallback.
     */
    fun openMobileNetworkSettings(context: Context): Boolean {
        val actions = listOf(
            Settings.ACTION_DATA_ROAMING_SETTINGS,
            Settings.ACTION_NETWORK_OPERATOR_SETTINGS,
            Settings.ACTION_WIRELESS_SETTINGS,
            Settings.ACTION_SETTINGS
        )
        for (action in actions) {
            val intent = Intent(action).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val launched = runCatching {
                context.startActivity(intent)
                true
            }.getOrDefault(false)
            if (launched) return true
        }
        return false
    }

    private fun resolveActivityCompat(pm: PackageManager, intent: Intent) =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.resolveActivity(
                intent,
                PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong())
            )
        } else {
            @Suppress("DEPRECATION")
            pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        }
}
