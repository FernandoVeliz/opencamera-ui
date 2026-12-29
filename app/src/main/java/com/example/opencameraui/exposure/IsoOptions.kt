package com.example.opencameraui.exposure

import kotlin.math.abs
import kotlin.math.ln

/** One selectable ISO value for manual ISO or auto-ISO feedback. */
data class IsoOption(val value: Int, val label: String = "ISO $value")

/**
 * Standard one-third-stop ISO scale for the visible ISO slider.
 * Device-specific minimum and maximum values are always included, even when they are not on the
 * standard scale (for example the Edge 50 Pro's 25,500 maximum).
 */
object IsoOptions {
    const val DEFAULT_ISO = 400

    private val STANDARD_VALUES = intArrayOf(
        50, 64, 80, 100, 125, 160, 200, 250, 320, 400, 500, 640, 800, 1000, 1250,
        1600, 2000, 2500, 3200, 4000, 5000, 6400, 8000, 10000, 12500, 16000,
        20000, 25000, 32000, 40000, 50000, 64000, 80000, 100000, 128000,
    )

    @JvmStatic
    fun available(minIso: Int, maxIso: Int): List<IsoOption> {
        require(minIso > 0) { "minIso must be positive" }
        require(maxIso >= minIso) { "maxIso must not be below minIso" }

        val values = ArrayList<Int>()
        values.add(minIso)
        for (value in STANDARD_VALUES) {
            if (value > minIso && value < maxIso) values.add(value)
        }
        if (maxIso != minIso) values.add(maxIso)
        return values.map { IsoOption(it) }
    }

    @JvmStatic
    fun labelFor(iso: Int): String {
        require(iso > 0) { "iso must be positive" }
        return "ISO $iso"
    }

    /** The allowed option closest in log space (equal ratio) to [iso]. */
    @JvmStatic
    fun nearestOption(options: List<IsoOption>, iso: Int): IsoOption {
        require(options.isNotEmpty()) { "options must not be empty" }
        require(iso > 0) { "iso must be positive" }
        val target = ln(iso.toDouble())
        return options.minByOrNull { abs(ln(it.value.toDouble()) - target) }!!
    }

    @JvmStatic
    fun defaultOption(options: List<IsoOption>): IsoOption =
        nearestOption(options, DEFAULT_ISO)
}
