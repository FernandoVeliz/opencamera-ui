package com.example.opencameraui.exposure

import kotlin.math.abs
import kotlin.math.ln

/** One selectable shutter speed for shutter-priority auto ISO. */
data class ShutterSpeedOption(val nanoseconds: Long, val label: String)

/**
 * Curated shutter speeds for the visible exposure control.
 *
 * The presets stay within the preview-safe range (at or below 1/5 s) because longer exposures
 * need the preview/still ISO conversion that is still a follow-up. Speeds unsupported by the
 * active camera are filtered out.
 */
object ShutterSpeedOptions {
    const val PREVIEW_SAFE_LIMIT_NS = 200_000_000L // 1/5 s, matching upstream's preview exposure cap
    const val DEFAULT_SHUTTER_NS = 16_666_667L // 1/60 s

    private val PRESETS = listOf(
        ShutterSpeedOption(500_000L, "1/2000s"),
        ShutterSpeedOption(1_000_000L, "1/1000s"),
        ShutterSpeedOption(2_000_000L, "1/500s"),
        ShutterSpeedOption(4_000_000L, "1/250s"),
        ShutterSpeedOption(8_000_000L, "1/125s"),
        ShutterSpeedOption(16_666_667L, "1/60s"),
        ShutterSpeedOption(33_333_333L, "1/30s"),
        ShutterSpeedOption(66_666_667L, "1/15s"),
        ShutterSpeedOption(125_000_000L, "1/8s"),
    )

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
        // value so the control is still usable; prefer the preview-safe range when possible.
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
        PRESETS.firstOrNull { it.nanoseconds == nanoseconds }?.let { return it.label }
        return if (nanoseconds >= 1_000_000_000L) {
            val seconds = nanoseconds / 1_000_000_000.0
            if (seconds == Math.rint(seconds)) "${seconds.toLong()}s" else String.format(java.util.Locale.US, "%.1fs", seconds)
        } else {
            "1/${Math.round(1_000_000_000.0 / nanoseconds.toDouble())}s"
        }
    }

    /** The option closest in log space (equal ratio, regardless of direction) to [nanoseconds]. */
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
