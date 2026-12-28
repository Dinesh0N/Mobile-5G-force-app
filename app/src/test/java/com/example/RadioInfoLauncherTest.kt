package com.example

import com.example.radio.BoosterCategory
import com.example.radio.HotspotSafeNetworkRefresher
import com.example.radio.RadioInfoLauncher
import com.example.radio.RadioInfoTarget
import com.example.radio.SpeedBoosterEngine
import com.example.radio.SpeedBoosterId
import com.example.radio.SpeedTestEngine
import com.example.radio.SpeedTestPayload
import com.example.ui.components.mbpsToGaugeFraction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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
        assertEquals(RadioInfoTarget.AUTO, RadioInfoTarget.fromStorageKey(null))
        assertEquals(RadioInfoTarget.AUTO, RadioInfoTarget.fromStorageKey(""))
    }

    @Test
    fun hotspotInterfaceDetection_matchesTetheringInterfacesOnly() {
        assertTrue(HotspotSafeNetworkRefresher.isHotspotInterfaceName("ap0"))
        assertTrue(HotspotSafeNetworkRefresher.isHotspotInterfaceName("AP1"))
        assertTrue(HotspotSafeNetworkRefresher.isHotspotInterfaceName("swlan0"))
        assertTrue(HotspotSafeNetworkRefresher.isHotspotInterfaceName("wlan1"))
        assertTrue(HotspotSafeNetworkRefresher.isHotspotInterfaceName("rndis0"))
        assertTrue(HotspotSafeNetworkRefresher.isHotspotInterfaceName("softap0"))
        assertFalse(HotspotSafeNetworkRefresher.isHotspotInterfaceName("wlan0"))
        assertFalse(HotspotSafeNetworkRefresher.isHotspotInterfaceName("rmnet_data0"))
        assertFalse(HotspotSafeNetworkRefresher.isHotspotInterfaceName("lo"))
        assertFalse(HotspotSafeNetworkRefresher.isHotspotInterfaceName(""))
    }

    @Test
    fun speedTestMath_computesMbpsJitterAndSignalQualityAccurately() {
        // 1,250,000 bytes in 1000 ms = 10.0 Mbps
        assertEquals(10.0, SpeedTestEngine.bytesToMbps(1_250_000L, 1_000L), 0.01)
        assertEquals(0.0, SpeedTestEngine.bytesToMbps(0L, 1_000L), 0.01)
        assertEquals(0.0, SpeedTestEngine.bytesToMbps(-500L, 1_000L), 0.01)
        assertEquals(0.0, SpeedTestEngine.bytesToMbps(1_000_000L, 0L), 0.01)
        assertEquals(0.0, SpeedTestEngine.bytesToMbps(1_000_000L, -100L), 0.01)

        // Jitter of [20, 26, 22, 28] => diffs [6, 4, 6] => avg 5.33 => 5 ms
        assertEquals(5, SpeedTestEngine.computeJitterMs(listOf(20L, 26L, 22L, 28L)))
        assertEquals(0, SpeedTestEngine.computeJitterMs(listOf(20L)))
        assertEquals(0, SpeedTestEngine.computeJitterMs(emptyList()))
        assertEquals(0, SpeedTestEngine.computeJitterMs(listOf(42L, 42L, 42L)))

        assertEquals("Excellent", SpeedTestEngine.classifyDbmQuality(-75))
        assertEquals("Excellent", SpeedTestEngine.classifyDbmQuality(-80))
        assertEquals("Good", SpeedTestEngine.classifyDbmQuality(-81))
        assertEquals("Good", SpeedTestEngine.classifyDbmQuality(-95))
        assertEquals("Fair", SpeedTestEngine.classifyDbmQuality(-102))
        assertEquals("Fair", SpeedTestEngine.classifyDbmQuality(-108))
        assertEquals("Weak", SpeedTestEngine.classifyDbmQuality(-118))
    }

    @Test
    fun speedTestPayloads_haveDistinctKeysAndPositiveSizes() {
        val payloads = SpeedTestPayload.entries
        assertEquals(3, payloads.size)
        assertEquals(3, payloads.map { it.key }.distinct().size)
        payloads.forEach { payload ->
            assertTrue("Expected positive downloadBytes for ${payload.key}", payload.downloadBytes > 0)
            assertTrue("Expected positive uploadBytes for ${payload.key}", payload.uploadBytes > 0)
            assertTrue("Expected non-blank label for ${payload.key}", payload.label.isNotBlank())
        }
    }

    @Test
    fun radialGaugeScaling_isMonotonicAndClampedBetweenZeroAndOne() {
        val fNeg = mbpsToGaugeFraction(-25.0)
        val f0 = mbpsToGaugeFraction(0.0)
        val f25 = mbpsToGaugeFraction(25.0)
        val f100 = mbpsToGaugeFraction(100.0)
        val f1000 = mbpsToGaugeFraction(1000.0)
        val fHuge = mbpsToGaugeFraction(10_000.0)

        assertEquals(0f, fNeg, 0.001f)
        assertEquals(0f, f0, 0.001f)
        assertTrue(f25 > f0 && f100 > f25 && f1000 >= f100)
        assertEquals(1f, f1000, 0.001f)
        assertEquals(1f, fHuge, 0.001f)
    }

    @Test
    fun speedBoosterCatalog_containsTenUniqueNumberedMethodsAndMtuClassifier() {
        val all = SpeedBoosterId.entries
        assertEquals(10, all.size)
        assertEquals((1..10).toList(), all.map { it.number })
        assertEquals(10, all.map { it.key }.distinct().size)
        assertEquals(6, SpeedBoosterId.autoRunnable.size)
        assertEquals(4, all.count { it.category == BoosterCategory.SYSTEM_TUNING })
        all.forEach { booster ->
            assertTrue(booster.title.isNotBlank())
            assertTrue(booster.shortMethod.isNotBlank())
            assertTrue(booster.description.isNotBlank())
            assertTrue(booster.actionLabel.isNotBlank())
        }

        assertTrue(SpeedBoosterEngine.classifyMtuAdvice(1500).contains("optimal"))
        assertTrue(SpeedBoosterEngine.classifyMtuAdvice(1400).contains("Carrier"))
        assertTrue(SpeedBoosterEngine.classifyMtuAdvice(1300).contains("IPv6"))
        assertTrue(SpeedBoosterEngine.classifyMtuAdvice(1100).contains("fragmentation"))
    }
}
