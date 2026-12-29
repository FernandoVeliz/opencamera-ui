package com.example.opencameraui.exposure

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShutterSpeedOptionsTest {
    @Test
    fun edge50ProExposesFullThirdStopScaleUpToPreviewCap() {
        val options = ShutterSpeedOptions.available(
            minExposureNs = 65_133L,
            maxExposureNs = 252_800_000L,
        )

        assertEquals(33, options.size)
        assertEquals("1/8000s", options.first().label)
        assertEquals("1/5s", options.last().label)
        assertEquals(
            listOf("1/125s", "1/100s", "1/80s", "1/60s", "1/50s", "1/40s", "1/30s", "1/25s", "1/20s", "1/15s", "1/13s", "1/10s", "1/8s"),
            options.subList(18, 31).map { it.label },
        )
        assertEquals(125_000L, options.first().nanoseconds)
        assertEquals(200_000_000L, options.last().nanoseconds)
    }

    @Test
    fun thirdStopGridIsMonotonicAndUnique() {
        val options = ShutterSpeedOptions.allPresets()

        assertEquals(33, options.size)
        assertEquals(33, options.map { it.label }.toSet().size)
        for (index in 1 until options.size) {
            assertTrue("Shutter times must increase", options[index].nanoseconds > options[index - 1].nanoseconds)
            // Rounded whole-stop denominators vary around the exact 2^(1/3) = 1.26 ratio.
            val ratio = options[index].nanoseconds.toDouble() / options[index - 1].nanoseconds
            assertTrue("Adjacent grid points should be roughly 1/3 stop apart, was $ratio", ratio in 1.15..1.35)
        }
    }

    @Test
    fun previewCapFiltersOutSlowSpeeds() {
        val options = ShutterSpeedOptions.available(
            minExposureNs = 65_133L,
            maxExposureNs = 252_800_000L,
            previewLimitNs = 100_000_000L,
        )

        assertEquals("1/10s", options.last().label)
        assertTrue(options.none { it.nanoseconds > 100_000_000L })
    }

    @Test
    fun deviceRangeFiltersUnsupportedFastAndSlowPresets() {
        val options = ShutterSpeedOptions.available(
            minExposureNs = 300_000L,
            maxExposureNs = 2_000_000L,
        )

        // First available preset is 1/3200 s (312.5 us); last is 1/500 s (2 ms).
        assertEquals("1/3200s", options.first().label)
        assertEquals("1/500s", options.last().label)
        assertTrue(options.all { it.nanoseconds in 300_000L..2_000_000L })
    }

    @Test
    fun unusualRangeStillOffersOneClampedValue() {
        // 360-390 us falls between the standard 1/2500 s (400 us) and 1/3200 s (312.5 us) stops.
        val options = ShutterSpeedOptions.available(
            minExposureNs = 360_000L,
            maxExposureNs = 390_000L,
        )

        assertEquals(1, options.size)
        assertEquals(390_000L, options[0].nanoseconds)
        assertEquals("1/2564s", options[0].label)
        assertTrue(options[0].nanoseconds in 360_000L..390_000L)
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
        assertEquals("1/125s", ShutterSpeedOptions.labelFor(8_000_000L))
        assertEquals("1/5s", ShutterSpeedOptions.labelFor(200_000_000L))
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
        val options = ShutterSpeedOptions.available(1_000_000L, 10_000_000L)

        // 1/60 (16.7 ms) is outside the range; closest available is 1/100 s (10 ms).
        assertEquals("1/100s", ShutterSpeedOptions.defaultOption(options).label)
    }

    @Test
    fun nearestOptionFindsHighlightForSavedSpeed() {
        val options = ShutterSpeedOptions.allPresets()

        assertEquals("1/125s", ShutterSpeedOptions.nearestOption(options, 8_100_000L).label)
        assertEquals("1/5s", ShutterSpeedOptions.nearestOption(options, 190_000_000L).label)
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
