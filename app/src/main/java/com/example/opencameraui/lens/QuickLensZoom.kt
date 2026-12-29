package com.example.opencameraui.lens

import kotlin.math.abs
import kotlin.math.ln

/**
 * Pure mapping between optical rear lenses and the logical camera's zoom ratio.
 *
 * On Android 11+ a logical multi-camera exposes a zoom range (often including values below 1x)
 * and the camera HAL switches physical lenses automatically as the zoom ratio changes. Keeping
 * the logical camera open keeps pinch-to-zoom available; the quick-lens row therefore selects a
 * lens by zooming the logical camera to that lens's optical zoom (when the zoom range can reach
 * it) and reports the selected lens from the current zoom ratio, so the highlighted lens follows
 * pinch zoom too.
 */
object QuickLensZoom {
    // Allow a small (~12%) mismatch between a lens's optical zoom and the closest available zoom
    // ratio before falling back to opening the physical camera.
    private const val REACH_TOLERANCE_LOG = 0.12

    /** Optical zoom of [lens] relative to the primary lens (primary = 1.0x). */
    @JvmStatic
    fun relativeZoom(lenses: List<LensDescriptor>, lens: LensDescriptor): Double {
        val primary = lenses.firstOrNull { it.isPrimary } ?: lenses.firstOrNull() ?: lens
        if (lens.physicalId == primary.physicalId) return 1.0
        return QuickLensResolver.relativeZoom(lens.horizontalFovDegrees, primary.horizontalFovDegrees)
    }

    /** The lens whose optical zoom is closest (in log space) to [zoomRatio]. */
    @JvmStatic
    fun lensForZoom(lenses: List<LensDescriptor>, zoomRatio: Double): LensDescriptor? {
        if (lenses.isEmpty()) return null
        val primary = lenses.firstOrNull { it.isPrimary } ?: lenses.first()
        if (zoomRatio <= 0.0) return primary
        val target = ln(zoomRatio)
        return lenses.minByOrNull { lens ->
            abs(ln(relativeZoom(lenses, lens)) - target)
        }
    }

    /**
     * True when the logical camera zoom range [minRatio, maxRatio] can be set close enough to
     * [lens]'s optical zoom to act as a zoom-based selection for that lens.
     */
    @JvmStatic
    fun canReachByZoom(
        lenses: List<LensDescriptor>,
        lens: LensDescriptor,
        minRatio: Double,
        maxRatio: Double,
    ): Boolean {
        if (lenses.isEmpty()) return false
        if (minRatio <= 0.0 || maxRatio <= 0.0 || minRatio > maxRatio) return false
        val target = relativeZoom(lenses, lens)
        if (target <= 0.0) return false
        val clamped = target.coerceIn(minRatio, maxRatio)
        return abs(ln(clamped) - ln(target)) <= REACH_TOLERANCE_LOG
    }
}
