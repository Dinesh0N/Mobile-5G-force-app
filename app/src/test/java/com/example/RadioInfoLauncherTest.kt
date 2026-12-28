package com.example

import com.example.radio.RadioInfoLauncher
import com.example.radio.RadioInfoTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RadioInfoLauncherTest {

    @Test
    fun autoOrder_onAndroid11Plus_prioritizesPhoneRadioInfo() {
        val order = RadioInfoLauncher.buildAttemptOrder(
            preferredTarget = RadioInfoTarget.AUTO,
            sdkInt = 34
        )
        assertEquals(
            listOf(
                RadioInfoTarget.PHONE_RADIO_INFO,
                RadioInfoTarget.SETTINGS_RADIO_INFO,
                RadioInfoTarget.TESTING_SETTINGS
            ),
            order
        )
    }

    @Test
    fun autoOrder_onAndroid10_prioritizesSettingsRadioInfo() {
        val order = RadioInfoLauncher.buildAttemptOrder(
            preferredTarget = RadioInfoTarget.AUTO,
            sdkInt = 29
        )
        assertEquals(
            listOf(
                RadioInfoTarget.SETTINGS_RADIO_INFO,
                RadioInfoTarget.PHONE_RADIO_INFO,
                RadioInfoTarget.TESTING_SETTINGS
            ),
            order
        )
    }

    @Test
    fun explicitTarget_isTriedFirstFollowedByFallbacks() {
        val order = RadioInfoLauncher.buildAttemptOrder(
            preferredTarget = RadioInfoTarget.TESTING_SETTINGS,
            sdkInt = 35
        )
        assertEquals(RadioInfoTarget.TESTING_SETTINGS, order.first())
        assertEquals(3, order.size)
        assertEquals(3, order.distinct().size)
    }

    @Test
    fun phoneRadioInfo_componentMatchesSystemRadioInfo() {
        assertEquals("com.android.phone", RadioInfoTarget.PHONE_RADIO_INFO.packageName)
        assertEquals("com.android.phone.settings.RadioInfo", RadioInfoTarget.PHONE_RADIO_INFO.className)
        assertNull(RadioInfoTarget.AUTO.toIntent())
    }

    @Test
    fun storageKeyRoundTrip_restoresTarget() {
        RadioInfoTarget.entries.forEach { target ->
            assertEquals(target, RadioInfoTarget.fromStorageKey(target.storageKey))
        }
        assertEquals(RadioInfoTarget.AUTO, RadioInfoTarget.fromStorageKey("unknown_key"))
    }

    @Test
    fun hotspotInterfaceDetection_matchesTetheringInterfacesOnly() {
        org.junit.Assert.assertTrue(
            com.example.radio.HotspotSafeNetworkRefresher.isHotspotInterfaceName("ap0")
        )
        org.junit.Assert.assertTrue(
            com.example.radio.HotspotSafeNetworkRefresher.isHotspotInterfaceName("swlan0")
        )
        org.junit.Assert.assertTrue(
            com.example.radio.HotspotSafeNetworkRefresher.isHotspotInterfaceName("wlan1")
        )
        org.junit.Assert.assertTrue(
            com.example.radio.HotspotSafeNetworkRefresher.isHotspotInterfaceName("rndis0")
        )
        org.junit.Assert.assertFalse(
            com.example.radio.HotspotSafeNetworkRefresher.isHotspotInterfaceName("wlan0")
        )
        org.junit.Assert.assertFalse(
            com.example.radio.HotspotSafeNetworkRefresher.isHotspotInterfaceName("rmnet_data0")
        )
    }
}
