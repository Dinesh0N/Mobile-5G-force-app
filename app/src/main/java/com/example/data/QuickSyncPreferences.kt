package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.radio.RadioInfoTarget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

private val Context.fiveGDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "five_g_force_prefs"
)

data class FiveGPreferences(
    val preferredTarget: RadioInfoTarget = RadioInfoTarget.AUTO,
    val tileAdded: Boolean = false,
    val lastLaunchedTarget: RadioInfoTarget? = null,
    val lastLaunchTimestampMs: Long = 0L
)

/**
 * Persists user preferences in Jetpack DataStore and maintains a fast synchronous
 * SharedPreferences mirror so RadioInfoLaunchActivity can execute inside the Android 14+
 * foreground launch window with zero latency.
 */
object QuickSyncPreferences {

    private const val FAST_PREFS_NAME = "five_g_force_fast_mirror"
    private const val KEY_PREFERRED_TARGET_STR = "preferred_target"
    private const val KEY_TILE_ADDED_BOOL = "tile_added"
    private const val KEY_LAST_TARGET_STR = "last_launched_target"
    private const val KEY_LAST_TIMESTAMP_LONG = "last_launch_timestamp"

    private val DS_PREFERRED_TARGET = stringPreferencesKey(KEY_PREFERRED_TARGET_STR)
    private val DS_TILE_ADDED = booleanPreferencesKey(KEY_TILE_ADDED_BOOL)
    private val DS_LAST_TARGET = stringPreferencesKey(KEY_LAST_TARGET_STR)
    private val DS_LAST_TIMESTAMP = longPreferencesKey(KEY_LAST_TIMESTAMP_LONG)

    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun observe(context: Context): Flow<FiveGPreferences> {
        val appContext = context.applicationContext
        return appContext.fiveGDataStore.data.map { prefs ->
            val target = RadioInfoTarget.fromStorageKey(prefs[DS_PREFERRED_TARGET])
            val tileAdded = prefs[DS_TILE_ADDED]
                ?: fastPrefs(appContext).getBoolean(KEY_TILE_ADDED_BOOL, false)
            val lastTargetKey = prefs[DS_LAST_TARGET]
                ?: fastPrefs(appContext).getString(KEY_LAST_TARGET_STR, null)
            val lastTarget = lastTargetKey?.let { key ->
                RadioInfoTarget.entries.firstOrNull { it.storageKey == key }
            }
            val lastTs = prefs[DS_LAST_TIMESTAMP]
                ?: fastPrefs(appContext).getLong(KEY_LAST_TIMESTAMP_LONG, 0L)

            FiveGPreferences(
                preferredTarget = target,
                tileAdded = tileAdded,
                lastLaunchedTarget = lastTarget,
                lastLaunchTimestampMs = lastTs
            )
        }
    }

    fun getPreferredTarget(context: Context): RadioInfoTarget {
        val key = fastPrefs(context.applicationContext).getString(KEY_PREFERRED_TARGET_STR, null)
        return RadioInfoTarget.fromStorageKey(key)
    }

    suspend fun setPreferredTarget(context: Context, target: RadioInfoTarget) {
        val appContext = context.applicationContext
        fastPrefs(appContext).edit()
            .putString(KEY_PREFERRED_TARGET_STR, target.storageKey)
            .apply()
        appContext.fiveGDataStore.edit { prefs ->
            prefs[DS_PREFERRED_TARGET] = target.storageKey
        }
    }

    fun setTileAdded(context: Context, added: Boolean) {
        val appContext = context.applicationContext
        fastPrefs(appContext).edit()
            .putBoolean(KEY_TILE_ADDED_BOOL, added)
            .apply()
        ioScope.launch {
            appContext.fiveGDataStore.edit { prefs ->
                prefs[DS_TILE_ADDED] = added
            }
        }
    }

    fun recordLastLaunch(context: Context, target: RadioInfoTarget) {
        val appContext = context.applicationContext
        val now = System.currentTimeMillis()
        fastPrefs(appContext).edit()
            .putString(KEY_LAST_TARGET_STR, target.storageKey)
            .putLong(KEY_LAST_TIMESTAMP_LONG, now)
            .apply()
        ioScope.launch {
            appContext.fiveGDataStore.edit { prefs ->
                prefs[DS_LAST_TARGET] = target.storageKey
                prefs[DS_LAST_TIMESTAMP] = now
            }
        }
    }

    private fun fastPrefs(context: Context) =
        context.getSharedPreferences(FAST_PREFS_NAME, Context.MODE_PRIVATE)
}
