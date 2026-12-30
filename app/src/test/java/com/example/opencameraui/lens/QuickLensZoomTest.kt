package com.example.opencameraui.lens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickLensZoomTest {
    // Field-of-view values measured from the Motorola Edge 50 Pro rear logical camera.
    private val ultraWide = LensDescriptor("3", 2.13, 2.2, 95.77973, isPrimary = false)
    private val main = LensDescriptor("2", 5.895, 1.4, 70.013626, isPrimary = true)
    private val telephoto = LensDescriptor("5", 7.06, 2.0, 28.972004, isPrimary = false)
    private val lenses = listOf(ultraWide, main, telephoto)

    @Test
    fun relativeZoomUsesPrimaryLensAsOneX() {
        assertEquals(1.0, QuickLensZoom.relativeZoom(lenses, main), 1.0e-9)
        assertEquals(0.63307, QuickLensZoom.relativeZoom(lenses, ultraWide), 1.0e-4)
        assertEquals(2.71092, QuickLensZoom.relativeZoom(lenses, telephoto), 1.0e-4)
    }

    @Test
    fun lensForZoomMatchesOpticalLensesAndNearestInBetween() {
        assertEquals("3", QuickLensZoom.lensForZoom(lenses, 0.63307)?.physicalId)
        assertEquals("2", QuickLensZoom.lensForZoom(lenses, 1.0)?.physicalId)
        assertEquals("5", QuickLensZoom.lensForZoom(lenses, 2.71092)?.physicalId)
        // Boundaries in log space: sqrt(0.633) ~ 0.796, sqrt(2.711) ~ 1.646.
        assertEquals("3", QuickLensZoom.lensForZoom(lenses, 0.75)?.physicalId)
        assertEquals("2", QuickLensZoom.lensForZoom(lenses, 0.85)?.physicalId)
        assertEquals("2", QuickLensZoom.lensForZoom(lenses, 1.5)?.physicalId)
        assertEquals("5", QuickLensZoom.lensForZoom(lenses, 1.8)?.physicalId)
        assertEquals("5", QuickLensZoom.lensForZoom(lenses, 5.0)?.physicalId)
    }

    @Test
    fun lensForZoomFallsBackToPrimaryForInvalidZoomOrEmptyList() {
        assertEquals("2", QuickLensZoom.lensForZoom(lenses, 0.0)?.physicalId)
        assertEquals("2", QuickLensZoom.lensForZoom(lenses, -1.0)?.physicalId)
        assertNull(QuickLensZoom.lensForZoom(emptyList(), 1.0))
    }

    @Test
    fun canReachByZoomChecksLogicalZoomRangeTolerance() {
        // Logical range covering the ultra-wide lens.
        assertTrue(QuickLensZoom.canReachByZoom(lenses, ultraWide, 0.6, 10.0))
        // Range whose minimum is slightly above 0.633 (~10% off) is still accepted.
        assertTrue(QuickLensZoom.canReachByZoom(lenses, ultraWide, 0.7, 10.0))
        // A logical camera that cannot zoom below 1x must fall back for the ultra-wide lens.
        assertFalse(QuickLensZoom.canReachByZoom(lenses, ultraWide, 1.0, 10.0))
        assertFalse(QuickLensZoom.canReachByZoom(lenses, ultraWide, 0.8, 10.0))
        // Primary and telephoto within range.
        assertTrue(QuickLensZoom.canReachByZoom(lenses, main, 1.0, 10.0))
        assertTrue(QuickLensZoom.canReachByZoom(lenses, telephoto, 0.6, 5.0))
        assertTrue(QuickLensZoom.canReachByZoom(lenses, telephoto, 0.6, 2.5))
        assertFalse(QuickLensZoom.canReachByZoom(lenses, telephoto, 0.6, 2.0))
    }

    @Test
    fun canReachByZoomRejectsInvalidRanges() {
        assertFalse(QuickLensZoom.canReachByZoom(lenses, main, 0.0, 10.0))
        assertFalse(QuickLensZoom.canReachByZoom(lenses, main, 1.0, 0.0))
        assertFalse(QuickLensZoom.canReachByZoom(lenses, main, 2.0, 1.0))
        assertFalse(QuickLensZoom.canReachByZoom(emptyList(), main, 0.6, 10.0))
    }
}
