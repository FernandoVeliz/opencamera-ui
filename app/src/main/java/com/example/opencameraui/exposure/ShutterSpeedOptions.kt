package com.example.opencameraui.exposure

import java.util.Locale
import kotlin.math.abs
import kotlin.math.ln

/** One selectable shutter speed for manual shutter or auto-shutter (ISO priority) control. */
data class ShutterSpeedOption(val nanoseconds: Long, val label: String)

/**
 * Standard one-third-stop shutter scale used by both the shutter slider and the auto-shutter
 * controller.
 *
 * The scale runs from 1/8000 s to 1/5 s. Speeds slower than 1/5 s are intentionally excluded
 * because upstream caps preview exposure at 1/5 s; longer still exposures need the preview/still
 * ISO conversion that is still a follow-up.
 */
object ShutterSpeedOptions {
    const val PREVIEW_SAFE_LIMIT_NS = 200_000_000L // 1/5 s, matching upstream's preview exposure cap
    const val DEFAULT_SHUTTER_NS = 16_666_667L // 1/60 s

    private val DENOMINATORS = listOf(
        8000, 6400, 5000, 4000, 3200, 2500, 2000, 1600, 1250, 1000, 800,
        640, 500, 400, 320, 250, 200, 160, 125, 100, 80, 60, 50, 40,
        30, 25, 20, 15, 13, 10, 8, 6, 5,
    )

    private val PRESETS: List<ShutterSpeedOption> = DENOMINATORS.map { denominator ->
        val nanoseconds = (1_000_000_000L + denominator / 2L) / denominator.toLong()
        ShutterSpeedOption(nanoseconds, "1/${denominator}s")
    }

    private val LABELS_BY_NS: Map<Long, String> = PRESETS.associate { it.nanoseconds to it.label }

    @JvmStatic
    @JvmOverloads
    fun available(
        minExposureNs: Long,
        maxExposureNs: Long,
        previewLimitNs: Long = PREVIEW_SAFE_LIMIT_NS,
    ): List<ShutterSpeedOption> {
        require(minExposureNs > 0L) { "minExposureNs must be positive" }
        require(maxExposureNs >= minExposureNs) { "maxExposureNs must not be below minExposureNs" }
        require(previewLimitNs > 0L) { "previewLimitNs must be positive" }

        val upperBound = minOf(maxExposureNs, previewLimitNs)
        val filtered = if (upperBound >= minExposureNs) {
            PRESETS.filter { it.nanoseconds in minExposureNs..upperBound }
        } else {
            emptyList()
        }
        if (filtered.isNotEmpty()) return filtered

        // No curated preset falls inside the usable window (unusual hardware). Offer one clamped
        // value so the slider is still usable; prefer the preview-safe range when possible.
        val fallbackNs = if (upperBound >= minExposureNs) {
            DEFAULT_SHUTTER_NS.coerceIn(minExposureNs, upperBound)
        } else {
            DEFAULT_SHUTTER_NS.coerceIn(minExposureNs, maxExposureNs)
        }
        return listOf(ShutterSpeedOption(fallbackNs, labelFor(fallbackNs)))
    }

    /** All curated presets, used before camera characteristics are available. */
    @JvmStatic
    fun allPresets(): List<ShutterSpeedOption> = PRESETS

    @JvmStatic
    fun labelFor(nanoseconds: Long): String {
        require(nanoseconds > 0L) { "nanoseconds must be positive" }
        LABELS_BY_NS[nanoseconds]?.let { return it }
        return if (nanoseconds >= 1_000_000_000L) {
            val seconds = nanoseconds / 1_000_000_000.0
            if (seconds == Math.rint(seconds)) "${seconds.toLong()}s" else String.format(Locale.US, "%.1fs", seconds)
        } else {
            "1/${Math.round(1_000_000_000.0 / nanoseconds.toDouble())}s"
        }
    }

    /** The allowed option closest in log space (equal ratio, regardless of direction) to [nanoseconds]. */
    @JvmStatic
    fun nearestOption(options: List<ShutterSpeedOption>, nanoseconds: Long): ShutterSpeedOption {
        require(options.isNotEmpty()) { "options must not be empty" }
        require(nanoseconds > 0L) { "nanoseconds must be positive" }
        val target = ln(nanoseconds.toDouble())
        return options.minByOrNull { abs(ln(it.nanoseconds.toDouble()) - target) }!!
    }

    @JvmStatic
    fun defaultOption(options: List<ShutterSpeedOption>): ShutterSpeedOption =
        nearestOption(options, DEFAULT_SHUTTER_NS)
}
