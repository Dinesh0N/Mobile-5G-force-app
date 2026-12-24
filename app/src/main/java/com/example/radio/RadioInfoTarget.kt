package com.example.radio

import android.content.ComponentName
import android.content.Intent

/**
 * Supported Android system Radio Info / Testing targets for selecting NR Only or NR/LTE.
 */
enum class RadioInfoTarget(
    val storageKey: String,
    val packageName: String?,
    val className: String?,
    val displayComponent: String
) {
    AUTO(
        storageKey = "auto",
        packageName = null,
        className = null,
        displayComponent = "Auto (Phone RadioInfo -> Legacy -> Testing)"
    ),
    PHONE_RADIO_INFO(
        storageKey = "phone_radio_info",
        packageName = "com.android.phone",
        className = "com.android.phone.settings.RadioInfo",
        displayComponent = "com.android.phone.settings.RadioInfo"
    ),
    SETTINGS_RADIO_INFO(
        storageKey = "settings_radio_info",
        packageName = "com.android.settings",
        className = "com.android.settings.RadioInfo",
        displayComponent = "com.android.settings.RadioInfo"
    ),
    TESTING_SETTINGS(
        storageKey = "testing_settings",
        packageName = "com.android.settings",
        className = "com.android.settings.TestingSettings",
        displayComponent = "com.android.settings.TestingSettings"
    );

    fun toIntent(): Intent? {
        val pkg = packageName ?: return null
        val cls = className ?: return null
        return Intent(Intent.ACTION_MAIN).apply {
            component = ComponentName(pkg, cls)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
    }

    companion object {
        val concreteTargets: List<RadioInfoTarget> = listOf(
            PHONE_RADIO_INFO,
            SETTINGS_RADIO_INFO,
            TESTING_SETTINGS
        )

        fun fromStorageKey(key: String?): RadioInfoTarget {
            return entries.firstOrNull { it.storageKey == key } ?: AUTO
        }
    }
}

data class TargetProbeResult(
    val target: RadioInfoTarget,
    val isResolvable: Boolean,
    val isExported: Boolean
)

sealed interface RadioInfoLaunchResult {
    data class Launched(val target: RadioInfoTarget) : RadioInfoLaunchResult
    data class Failed(
        val attemptedTargets: List<RadioInfoTarget>,
        val errorSummary: String
    ) : RadioInfoLaunchResult
}
