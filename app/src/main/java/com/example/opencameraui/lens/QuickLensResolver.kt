package com.example.opencameraui.lens

import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.tan

/**
 * Resolves the quick lens buttons shown for a rear camera.
 *
 * With no saved assignment, every physical lens is shown from widest to narrowest. A saved
 * assignment controls both which lenses appear and their order, so phones with an unusual set of
 * lenses (or users who only care about wide + tele) are not forced into a fixed 0.5x/1x/3x layout.
 * Labels are derived from each lens's horizontal field of view relative to the primary (1x) lens.
 */
object QuickLensResolver {
    // Common camera-app labels. A computed zoom snaps to one of these when it is within 15%;
    // otherwise a one-decimal optical-equivalent label is shown.
    private val COMMON_ZOOMS = doubleArrayOf(0.5, 0.6, 0.7, 1.0, 2.0, 3.0, 5.0, 10.0)
    private const val SNAP_TOLERANCE = 0.15

    @JvmStatic
    @JvmOverloads
    fun resolve(lenses: List<LensDescriptor>, savedIds: List<String>? = null): List<QuickLens> {
        if (lenses.isEmpty()) return emptyList()

        val widestFirst = lenses.sortedByDescending { it.horizontalFovDegrees }
        val defaultOrder = widestFirst.map { it.physicalId }
        // On a typical phone the main camera is the second-widest lens when there is no explicit
        // primary flag (ultra-wide, main, telephoto). Catalog builders should normally provide it.
        val primary = lenses.firstOrNull { it.isPrimary }
            ?: widestFirst.getOrElse(if (widestFirst.size >= 2) 1 else 0) { widestFirst[0] }

        val chosenIds: List<String> = when {
            savedIds == null -> defaultOrder
            savedIds.isEmpty() -> emptyList() // explicit "no quick lenses"
            else -> {
                val validIds = lenses.map { it.physicalId }.toSet()
                val valid = savedIds.distinct().filter { it in validIds }
                // Stale assignments (for example after a camera-ID change) fall back to defaults
                // rather than silently hiding the selector.
                valid.ifEmpty { defaultOrder }
            }
        }

        val byId = lenses.associateBy { it.physicalId }
        return chosenIds.map { id ->
            val lens = byId.getValue(id)
            val isPrimary = lens.physicalId == primary.physicalId
            QuickLens(
                physicalId = lens.physicalId,
                label = labelFor(lens.horizontalFovDegrees, primary.horizontalFovDegrees, isPrimary),
                horizontalFovDegrees = lens.horizontalFovDegrees,
                isPrimary = isPrimary,
            )
        }
    }

    /** Relative optical zoom compared with the primary lens, derived from horizontal fields of view. */
    @JvmStatic
    fun relativeZoom(lensFovDegrees: Double, primaryFovDegrees: Double): Double {
        require(lensFovDegrees > 0.0 && lensFovDegrees < 180.0) { "lensFovDegrees must be between 0 and 180" }
        require(primaryFovDegrees > 0.0 && primaryFovDegrees < 180.0) { "primaryFovDegrees must be between 0 and 180" }
        return tan(Math.toRadians(primaryFovDegrees / 2.0)) / tan(Math.toRadians(lensFovDegrees / 2.0))
    }

    /** Human-readable zoom label such as "0.6x", "1x", or "3x". */
    @JvmStatic
    fun labelFor(lensFovDegrees: Double, primaryFovDegrees: Double, isPrimary: Boolean = false): String {
        if (isPrimary) return "1x"
        return formatZoomLabel(relativeZoom(lensFovDegrees, primaryFovDegrees))
    }

    internal fun formatZoomLabel(zoom: Double): String {
        val snapped = COMMON_ZOOMS.minByOrNull { abs(it - zoom) }
        val value = if (snapped != null && abs(snapped - zoom) / zoom <= SNAP_TOLERANCE) snapped else zoom
        val rounded = Math.round(value * 10.0) / 10.0
        return if (abs(rounded - rounded.roundToInt()) < 0.05) {
            "${rounded.roundToInt()}x"
        } else {
            String.format(Locale.US, "%.1fx", rounded)
        }
    }
}
