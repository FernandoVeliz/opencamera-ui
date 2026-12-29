package com.example.opencameraui.exposure

import kotlin.math.max

/**
 * Summary of one preview frame measured for exposure control.
 *
 * [meanLuma] is a centre-weighted average of linear relative luminance (0 = black, 1 = white).
 */
data class LumaSample(
    val meanLuma: Double,
    val centerLuma: Double,
    val highlightFraction: Double,
    val shadowFraction: Double,
)

/**
 * Converts a low-resolution preview frame to a centre-weighted linear luminance measurement.
 *
 * Input pixels are ARGB_8888 as returned by [android.graphics.Bitmap.getPixels]. The preview is
 * display-referred sRGB, so channels are linearised before luminance is computed; otherwise the
 * ISO control loop would significantly under-react in shadows and over-react in highlights.
 */
object PreviewLumaMeter {
    private val LINEAR = DoubleArray(256) { value ->
        val channel = value / 255.0
        if (channel <= 0.04045) channel / 12.92 else Math.pow((channel + 0.055) / 1.055, 2.4)
    }

    private const val LUMA_R = 0.2126
    private const val LUMA_G = 0.7152
    private const val LUMA_B = 0.0722
    private const val HIGHLIGHT_THRESHOLD = 0.95
    private const val SHADOW_THRESHOLD = 0.01
    private const val CENTER_WEIGHT_FLOOR = 0.35

    @JvmStatic
    fun measure(pixels: IntArray, width: Int, height: Int): LumaSample {
        require(width > 0 && height > 0) { "width and height must be positive" }
        require(pixels.size >= width * height) { "pixel array is smaller than width * height" }

        var weightedSum = 0.0
        var weightTotal = 0.0
        var centerSum = 0.0
        var centerCount = 0
        var highlights = 0
        var shadows = 0

        for (y in 0 until height) {
            // Map pixel centres to [-1, 1], independent of image aspect ratio.
            val ny = ((y + 0.5) / height) * 2.0 - 1.0
            val rowOffset = y * width
            for (x in 0 until width) {
                val argb = pixels[rowOffset + x]
                val r = LINEAR[(argb shr 16) and 0xFF]
                val g = LINEAR[(argb shr 8) and 0xFF]
                val b = LINEAR[argb and 0xFF]
                val luminance = LUMA_R * r + LUMA_G * g + LUMA_B * b

                val nx = ((x + 0.5) / width) * 2.0 - 1.0
                val radiusSquared = nx * nx + ny * ny
                val normalizedRadiusSquared = radiusSquared * 0.5 // 0 at centre, 1 at corners
                val weight = max(CENTER_WEIGHT_FLOOR, 1.0 - normalizedRadiusSquared)
                weightedSum += luminance * weight
                weightTotal += weight

                if (radiusSquared <= 0.25) { // inner half-radius disc
                    centerSum += luminance
                    centerCount++
                }
                if (luminance >= HIGHLIGHT_THRESHOLD) highlights++
                if (luminance <= SHADOW_THRESHOLD) shadows++
            }
        }

        val count = width * height
        return LumaSample(
            meanLuma = weightedSum / weightTotal,
            centerLuma = if (centerCount > 0) centerSum / centerCount else weightedSum / weightTotal,
            highlightFraction = highlights.toDouble() / count,
            shadowFraction = shadows.toDouble() / count,
        )
    }

    /** Linearise a single 8-bit sRGB channel. */
    @JvmStatic
    fun linearizeChannel(channel8Bit: Int): Double = LINEAR[channel8Bit.coerceIn(0, 255)]
}
