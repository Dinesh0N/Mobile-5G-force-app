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
import com.example.radio.SpeedTestRecord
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
    val lastLaunchTimestampMs: Long = 0L,
    val speedHistory: List<SpeedTestRecord> = emptyList()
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
    private val DS_SPEED_HISTORY = stringPreferencesKey("speed_history_v1")

    private const val MAX_HISTORY_ITEMS = 10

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
                lastLaunchTimestampMs = lastTs,
                speedHistory = decodeHistory(prefs[DS_SPEED_HISTORY])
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

    suspend fun saveSpeedTestRecord(context: Context, record: SpeedTestRecord) {
        val appContext = context.applicationContext
        appContext.fiveGDataStore.edit { prefs ->
            val current = decodeHistory(prefs[DS_SPEED_HISTORY])
            val updated = (listOf(record) + current).take(MAX_HISTORY_ITEMS)
            prefs[DS_SPEED_HISTORY] = encodeHistory(updated)
        }
    }

    suspend fun clearSpeedTestHistory(context: Context) {
        val appContext = context.applicationContext
        appContext.fiveGDataStore.edit { prefs ->
            prefs.remove(DS_SPEED_HISTORY)
        }
    }

    private fun encodeHistory(records: List<SpeedTestRecord>): String {
        return records.joinToString("\n") { r ->
            val safeNet = r.networkLabel.replace("|", " ").replace("\n", " ")
            val safeCarrier = (r.carrierName ?: "").replace("|", " ").replace("\n", " ")
            "${r.timestampMs}|${r.downloadMbps}|${r.uploadMbps}|${r.pingMs}|${r.jitterMs}|$safeNet|$safeCarrier"
        }
    }

    private fun decodeHistory(raw: String?): List<SpeedTestRecord> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.lineSequence().mapNotNull { line ->
            val parts = line.split("|")
            if (parts.size < 6) return@mapNotNull null
            val ts = parts[0].toLongOrNull() ?: return@mapNotNull null
            val down = parts[1].toDoubleOrNull() ?: return@mapNotNull null
            val up = parts[2].toDoubleOrNull() ?: return@mapNotNull null
            val ping = parts[3].toIntOrNull() ?: return@mapNotNull null
            val jitter = parts[4].toIntOrNull() ?: 0
            val net = parts[5]
            val carrier = parts.getOrNull(6)?.takeIf { it.isNotBlank() }
            SpeedTestRecord(
                timestampMs = ts,
                downloadMbps = down,
                uploadMbps = up,
                pingMs = ping,
                jitterMs = jitter,
                networkLabel = net,
                carrierName = carrier
            )
        }.toList()
    }

    private fun fastPrefs(context: Context) =
        context.getSharedPreferences(FAST_PREFS_NAME, Context.MODE_PRIVATE)
}
