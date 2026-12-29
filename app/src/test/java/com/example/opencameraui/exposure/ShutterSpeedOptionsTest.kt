package com.example.opencameraui.exposure

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShutterSpeedOptionsTest {
    @Test
    fun edge50ProExposesAllCuratedPresetsWithinItsRange() {
        val options = ShutterSpeedOptions.available(
            minExposureNs = 65_133L,
            maxExposureNs = 252_800_000L,
        )

        assertEquals(
            listOf("1/2000s", "1/1000s", "1/500s", "1/250s", "1/125s", "1/60s", "1/30s", "1/15s", "1/8s"),
            options.map { it.label },
        )
    }

    @Test
    fun previewCapFiltersOutOneEighthSecond() {
        val options = ShutterSpeedOptions.available(
            minExposureNs = 65_133L,
            maxExposureNs = 252_800_000L,
            previewLimitNs = 100_000_000L,
        )

        assertEquals("1/15s", options.last().label)
        assertTrue(options.none { it.nanoseconds > 100_000_000L })
    }

    @Test
    fun deviceRangeFiltersUnsupportedPresets() {
        val options = ShutterSpeedOptions.available(
            minExposureNs = 100_000L,
            maxExposureNs = 5_000_000L,
        )

        // 1/2000 (500 us), 1/1000 (1 ms), 1/500 (2 ms), 1/250 (4 ms) are in [100 us, 5 ms].
        assertEquals(listOf("1/2000s", "1/1000s", "1/500s", "1/250s"), options.map { it.label })
    }

    @Test
    fun unusualRangeStillOffersOneClampedValue() {
        val options = ShutterSpeedOptions.available(
            minExposureNs = 300_000L,
            maxExposureNs = 400_000L,
        )

        assertEquals(1, options.size)
        assertEquals(400_000L, options[0].nanoseconds)
        assertEquals("1/2500s", options[0].label)
        assertTrue(options[0].nanoseconds in 300_000L..400_000L)
    }

    @Test
    fun previewLimitBelowMinimumFallsBackToDeviceMaximum() {
        val options = ShutterSpeedOptions.available(
            minExposureNs = 250_000_000L,
            maxExposureNs = 500_000_000L,
        )

        assertEquals(1, options.size)
        assertEquals(250_000_000L, options[0].nanoseconds)
        assertEquals("1/4s", options[0].label)
    }

    @Test
    fun labelsCoverPresetsFractionsAndSeconds() {
        assertEquals("1/60s", ShutterSpeedOptions.labelFor(16_666_667L))
        assertEquals("1/10s", ShutterSpeedOptions.labelFor(100_000_000L))
        assertEquals("2s", ShutterSpeedOptions.labelFor(2_000_000_000L))
    }

    @Test
    fun defaultIsOneSixtiethWhenAvailable() {
        val options = ShutterSpeedOptions.allPresets()

        assertEquals("1/60s", ShutterSpeedOptions.defaultOption(options).label)
    }

    @Test
    fun defaultUsesNearestAvailableWhenSixtiethIsMissing() {
        val options = ShutterSpeedOptions.available(1_000_000L, 10_000_000L) // fastest preset is 1/125 at 8 ms

        // The 1/60 preset is unavailable, so the nearest available ratio (1/125) becomes the default.
        assertEquals("1/125s", ShutterSpeedOptions.defaultOption(options).label)
    }

    @Test
    fun nearestOptionFindsHighlightForSavedSpeed() {
        val options = ShutterSpeedOptions.allPresets()

        assertEquals("1/125s", ShutterSpeedOptions.nearestOption(options, 8_100_000L).label)
        assertEquals("1/8s", ShutterSpeedOptions.nearestOption(options, 130_000_000L).label)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsInvertedExposureRange() {
        ShutterSpeedOptions.available(5_000_000L, 4_000_000L)
    }

    @Test(expected = IllegalArgumentException::class)
    fun nearestOptionRejectsEmptyList() {
        ShutterSpeedOptions.nearestOption(emptyList(), 16_666_667L)
    }
}
