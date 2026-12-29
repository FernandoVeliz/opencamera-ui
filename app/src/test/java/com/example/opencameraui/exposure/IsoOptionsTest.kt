package com.example.opencameraui.exposure

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IsoOptionsTest {
    @Test
    fun edge50ProMainLensIncludesStandardThirdStopsAndDeviceMaximum() {
        val options = IsoOptions.available(100, 25_500)

        assertEquals(
            listOf(
                100, 125, 160, 200, 250, 320, 400, 500, 640, 800, 1000, 1250, 1600,
                2000, 2500, 3200, 4000, 5000, 6400, 8000, 10000, 12500, 16000, 20000,
                25000, 25500,
            ),
            options.map { it.value },
        )
        assertEquals("ISO 25500", options.last().label)
    }

    @Test
    fun edge50ProAuxiliaryLensStopsAt1600() {
        val options = IsoOptions.available(100, 1600)

        assertEquals(13, options.size)
        assertEquals(100, options.first().value)
        assertEquals(1600, options.last().value)
        assertEquals("ISO 1600", options.last().label)
    }

    @Test
    fun nonStandardBoundsAreIncludedInOrder() {
        val options = IsoOptions.available(120, 700)

        assertEquals(listOf(120, 125, 160, 200, 250, 320, 400, 500, 640, 700), options.map { it.value })
        assertEquals(options.map { it.value }.sorted(), options.map { it.value })
        assertEquals(options.size, options.map { it.value }.toSet().size)
    }

    @Test
    fun singleValueRangeProducesOneOption() {
        val options = IsoOptions.available(100, 100)

        assertEquals(listOf(100), options.map { it.value })
    }

    @Test
    fun nearestOptionUsesLogDistance() {
        val options = IsoOptions.available(100, 25_500)

        assertEquals(320, IsoOptions.nearestOption(options, 300).value)
        assertEquals(25_500, IsoOptions.nearestOption(options, 25_500).value)
        assertEquals(100, IsoOptions.nearestOption(options, 50).value)
        assertEquals(1600, IsoOptions.nearestOption(options, 1500).value)
    }

    @Test
    fun defaultPrefers400OrNearestAvailable() {
        assertEquals(400, IsoOptions.defaultOption(IsoOptions.available(100, 25_500)).value)
        assertEquals(800, IsoOptions.defaultOption(IsoOptions.available(800, 1600)).value)
        assertEquals(250, IsoOptions.defaultOption(IsoOptions.available(100, 250)).value)
    }

    @Test
    fun labelsFormatIsoValue() {
        assertEquals("ISO 400", IsoOptions.labelFor(400))
        assertEquals("ISO 25500", IsoOptions.labelFor(25_500))
    }

    @Test
    fun standardScaleIsMonotonicAndOneThirdStopApart() {
        val options = IsoOptions.available(50, 128_000)

        assertTrue(options.size > 30)
        for (index in 1 until options.size) {
            val ratio = options[index].value.toDouble() / options[index - 1].value
            assertTrue("ISO values must increase", ratio > 1.0)
            if (options[index - 1].value >= 100) {
                assertEquals("Adjacent standard ISOs should be about 1/3 stop apart", 1.26, ratio, 0.03)
            }
        }
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsInvertedRange() {
        IsoOptions.available(800, 400)
    }

    @Test(expected = IllegalArgumentException::class)
    fun nearestRejectsEmptyList() {
        IsoOptions.nearestOption(emptyList(), 400)
    }
}
