package com.example.opencameraui.lens

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LensCapturePolicyTest {
    @Test
    fun jpgAlwaysUsesLogicalZoom() {
        assertFalse(LensCapturePolicy.shouldUsePhysicalCamera(rawRequested = false, rawAllowed = true, isPrimaryLens = false, physicalSupportsRaw = true))
        assertFalse(LensCapturePolicy.shouldUsePhysicalCamera(rawRequested = false, rawAllowed = true, isPrimaryLens = true, physicalSupportsRaw = true))
    }

    @Test
    fun rawUsesPhysicalCameraForNonPrimaryRawCapableLens() {
        assertTrue(LensCapturePolicy.shouldUsePhysicalCamera(rawRequested = true, rawAllowed = true, isPrimaryLens = false, physicalSupportsRaw = true))
    }

    @Test
    fun rawKeepsPrimaryLensOnLogicalCamera() {
        assertFalse(LensCapturePolicy.shouldUsePhysicalCamera(rawRequested = true, rawAllowed = true, isPrimaryLens = true, physicalSupportsRaw = true))
    }

    @Test
    fun rawFallsBackToLogicalZoomWhenPhysicalLensCannotSaveRaw() {
        assertFalse(LensCapturePolicy.shouldUsePhysicalCamera(rawRequested = true, rawAllowed = true, isPrimaryLens = false, physicalSupportsRaw = false))
    }

    @Test
    fun rawFallsBackToLogicalZoomWhenPhotoModeDisallowsRaw() {
        assertFalse(LensCapturePolicy.shouldUsePhysicalCamera(rawRequested = true, rawAllowed = false, isPrimaryLens = false, physicalSupportsRaw = true))
    }
}
