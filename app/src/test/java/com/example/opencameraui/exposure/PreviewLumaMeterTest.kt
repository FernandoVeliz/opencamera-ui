package com.example.opencameraui.exposure

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PreviewLumaMeterTest {
    private fun argb(alpha: Int, red: Int, green: Int, blue: Int): Int =
        (alpha shl 24) or (red shl 16) or (green shl 8) or blue

    private fun solid(width: Int, height: Int, color: Int): IntArray =
        IntArray(width * height) { color }

    @Test
    fun blackFrameMeasuresZero() {
        val sample = PreviewLumaMeter.measure(solid(64, 48, argb(255, 0, 0, 0)), 64, 48)

        assertEquals(0.0, sample.meanLuma, 1.0e-12)
        assertEquals(0.0, sample.centerLuma, 1.0e-12)
        assertEquals(0.0, sample.highlightFraction, 1.0e-12)
        assertEquals(1.0, sample.shadowFraction, 1.0e-12)
    }

    @Test
    fun whiteFrameMeasuresOne() {
        val sample = PreviewLumaMeter.measure(solid(64, 48, argb(255, 255, 255, 255)), 64, 48)

        assertEquals(1.0, sample.meanLuma, 1.0e-12)
        assertEquals(1.0, sample.centerLuma, 1.0e-12)
        assertEquals(1.0, sample.highlightFraction, 1.0e-12)
        assertEquals(0.0, sample.shadowFraction, 1.0e-12)
    }

    @Test
    fun alphaChannelIsIgnored() {
        val opaque = PreviewLumaMeter.measure(solid(16, 16, argb(255, 188, 188, 188)), 16, 16)
        val transparent = PreviewLumaMeter.measure(solid(16, 16, argb(0, 188, 188, 188)), 16, 16)

        assertEquals(opaque.meanLuma, transparent.meanLuma, 1.0e-12)
    }

    @Test
    fun channelsUseRec709LumaWeights() {
        val red = PreviewLumaMeter.measure(solid(8, 8, argb(255, 255, 0, 0)), 8, 8).meanLuma
        val green = PreviewLumaMeter.measure(solid(8, 8, argb(255, 0, 255, 0)), 8, 8).meanLuma
        val blue = PreviewLumaMeter.measure(solid(8, 8, argb(255, 0, 0, 255)), 8, 8).meanLuma

        assertEquals(0.2126, red, 1.0e-12)
        assertEquals(0.7152, green, 1.0e-12)
        assertEquals(0.0722, blue, 1.0e-12)
        assertTrue(red > blue)
        assertTrue(green > red)
    }

    @Test
    fun midGraySrgbIsLinearisedBeforeMeasuring() {
        val sample = PreviewLumaMeter.measure(solid(8, 8, argb(255, 188, 188, 188)), 8, 8)

        // 188/255 sRGB is about 0.5029 linear, not 0.737.
        assertEquals(0.502886, sample.meanLuma, 1.0e-5)
    }

    @Test
    fun centerRegionHasMoreInfluenceThanCorners() {
        val width = 64
        val height = 48
        val black = argb(255, 0, 0, 0)
        val white = argb(255, 255, 255, 255)

        // Paint white exactly where the meter's centre disc lies.
        val centered = solid(width, height, black)
        for (y in 0 until height) {
            val ny = ((y + 0.5) / height) * 2.0 - 1.0
            for (x in 0 until width) {
                val nx = ((x + 0.5) / width) * 2.0 - 1.0
                if (nx * nx + ny * ny <= 0.25) {
                    centered[y * width + x] = white
                }
            }
        }

        val corner = solid(width, height, black)
        for (y in 0 until 8) {
            for (x in 0 until 8) {
                corner[y * width + x] = white
            }
        }

        val centeredSample = PreviewLumaMeter.measure(centered, width, height)
        val cornerSample = PreviewLumaMeter.measure(corner, width, height)

        assertTrue(centeredSample.meanLuma > cornerSample.meanLuma * 2.0)
        assertTrue(centeredSample.centerLuma > 0.99)
        assertTrue(cornerSample.centerLuma < 0.01)
    }

    @Test
    fun reportsHighlightAndShadowCoverage() {
        val width = 16
        val height = 16
        val pixels = IntArray(width * height)
        for (y in 0 until height) {
            for (x in 0 until width) {
                pixels[y * width + x] = if (y < height / 2) argb(255, 255, 255, 255) else argb(255, 0, 0, 0)
            }
        }

        val sample = PreviewLumaMeter.measure(pixels, width, height)

        assertEquals(0.5, sample.highlightFraction, 1.0e-12)
        assertEquals(0.5, sample.shadowFraction, 1.0e-12)
        assertEquals(0.5, sample.meanLuma, 1.0e-12) // symmetric split keeps weighted average at half
    }

    @Test
    fun linearizeChannelClampsOutOfRangeInputs() {
        assertEquals(PreviewLumaMeter.linearizeChannel(0), PreviewLumaMeter.linearizeChannel(-5), 0.0)
        assertEquals(PreviewLumaMeter.linearizeChannel(255), PreviewLumaMeter.linearizeChannel(999), 0.0)
    }

    @Test
    fun rejectsInvalidDimensionsOrShortPixelArrays() {
        val pixels = IntArray(16)

        assertThrows(IllegalArgumentException::class.java) { PreviewLumaMeter.measure(pixels, 0, 16) }
        assertThrows(IllegalArgumentException::class.java) { PreviewLumaMeter.measure(pixels, 8, 8) }
    }

    private fun <T : Throwable> assertThrows(type: Class<T>, block: () -> Unit) {
        try {
            block()
        } catch (throwable: Throwable) {
            if (type.isInstance(throwable)) return
            throw AssertionError("Expected ${type.name} but got ${throwable.javaClass.name}", throwable)
        }
        throw AssertionError("Expected ${type.name} to be thrown")
    }
}
