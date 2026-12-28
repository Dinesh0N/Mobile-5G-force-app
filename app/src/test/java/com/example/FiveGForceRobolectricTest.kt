package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.data.QuickSyncPreferences
import com.example.radio.RadioInfoLaunchResult
import com.example.radio.RadioInfoLauncher
import com.example.radio.RadioInfoTarget
import com.example.radio.SpeedTestRecord
import com.example.tile.FiveGForceTileService
import com.example.tile.NetworkRefreshTileService
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class FiveGForceRobolectricTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun fullNavigationCuj_rendersAllFourTabsAndHandlesInteractionsCleanly() {
        composeTestRule.waitForIdle()

        // 1. Console screen renders primary controls
        composeTestRule.onNodeWithTag("launch_radio_info_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("add_qs_tile_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("nav_tab_console").assertIsDisplayed()
        composeTestRule.onNodeWithTag("nav_tab_speed_test").assertIsDisplayed()
        composeTestRule.onNodeWithTag("nav_tab_booster").assertIsDisplayed()
        composeTestRule.onNodeWithTag("nav_tab_modes").assertIsDisplayed()

        // 2. Tapping Launch Radio Info dispatches the RadioInfo intent cleanly without crashing
        composeTestRule.onNodeWithTag("launch_radio_info_button").performClick()
        composeTestRule.waitForIdle()

        // 3. Navigate to Speed Test tab and switch payload profile
        composeTestRule.onNodeWithTag("nav_tab_speed_test").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("payload_chip_quick").assertIsDisplayed()
        composeTestRule.onNodeWithTag("payload_chip_standard").assertIsDisplayed()
        composeTestRule.onNodeWithTag("payload_chip_max_5g").assertIsDisplayed()
        composeTestRule.onNodeWithTag("start_speed_test_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("payload_chip_max_5g").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("payload_chip_max_5g").assertIsSelected()

        // 4. Navigate to Booster tab and verify Auto / System category filters
        composeTestRule.onNodeWithTag("nav_tab_booster").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("run_all_boosters_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("booster_filter_all").assertIsSelected()

        composeTestRule.onNodeWithTag("booster_filter_system").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("booster_filter_system").assertIsSelected()
        composeTestRule.onNodeWithTag("booster_action_five_g_nr_lock").assertIsDisplayed()
        composeTestRule.onNodeWithTag("booster_action_cellular_route_rebind").assertDoesNotExist()

        composeTestRule.onNodeWithTag("booster_filter_auto").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("booster_filter_auto").assertIsSelected()
        composeTestRule.onNodeWithTag("booster_action_cellular_route_rebind").assertIsDisplayed()
        composeTestRule.onNodeWithTag("booster_action_five_g_nr_lock").assertDoesNotExist()

        // 5. Navigate to Tools & Modes tab, verify shortcuts and DNS benchmarker
        composeTestRule.onNodeWithTag("nav_tab_modes").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("shortcut_apn_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("run_dns_benchmark_button").assertIsDisplayed()

        // 6. Return to Console tab
        composeTestRule.onNodeWithTag("nav_tab_console").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("launch_radio_info_button").assertIsDisplayed()
    }

    @Test
    fun preferencesPersistence_roundTripsTargetAndCapsSpeedHistoryAtTen() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()

        QuickSyncPreferences.setPreferredTarget(context, RadioInfoTarget.PHONE_RADIO_INFO)
        assertEquals(RadioInfoTarget.PHONE_RADIO_INFO, QuickSyncPreferences.getPreferredTarget(context))

        QuickSyncPreferences.clearSpeedTestHistory(context)
        for (i in 1..12) {
            QuickSyncPreferences.saveSpeedTestRecord(
                context = context,
                record = SpeedTestRecord(
                    timestampMs = 1_700_000_000_000L + i * 1000L,
                    downloadMbps = 100.0 + i,
                    uploadMbps = 25.0 + i,
                    pingMs = 20 + i,
                    jitterMs = 3,
                    networkLabel = "5G|NR\nTest",
                    carrierName = "Carrier|$i"
                )
            )
        }

        val prefs = QuickSyncPreferences.observe(context).first()
        assertEquals(RadioInfoTarget.PHONE_RADIO_INFO, prefs.preferredTarget)
        assertEquals(10, prefs.speedHistory.size)
        // Newest record (12) is first and pipe/newline delimiters are sanitized
        assertEquals(112.0, prefs.speedHistory.first().downloadMbps, 0.01)
        assertEquals("5G NR Test", prefs.speedHistory.first().networkLabel)
        assertEquals("Carrier 12", prefs.speedHistory.first().carrierName)

        QuickSyncPreferences.clearSpeedTestHistory(context)
        val cleared = QuickSyncPreferences.observe(context).first()
        assertTrue(cleared.speedHistory.isEmpty())
    }

    @Test
    fun tileServicesAndRadioProbe_initializeAndDispatchSystemRadioInfoIntent() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        val fiveGTile = Robolectric.buildService(FiveGForceTileService::class.java).create().get()
        assertNotNull(fiveGTile)

        val refreshTile = Robolectric.buildService(NetworkRefreshTileService::class.java).create().get()
        assertNotNull(refreshTile)

        val probes = RadioInfoLauncher.probeTargets(context)
        assertEquals(3, probes.size)

        val launchResult = RadioInfoLauncher.launchRadioInfo(context, RadioInfoTarget.AUTO)
        assertTrue(
            "Expected Launched(PHONE_RADIO_INFO) on SDK 36",
            launchResult is RadioInfoLaunchResult.Launched &&
                launchResult.target == RadioInfoTarget.PHONE_RADIO_INFO
        )
    }
}
