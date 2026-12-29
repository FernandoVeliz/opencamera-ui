package com.example.opencameraui.capture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CaptureFormatTest {
    @Test
    fun mapsUpstreamPreferenceValuesToThreeFormats() {
        assertEquals(CaptureFormat.JPG, CaptureFormat.fromPref("preference_raw_no"))
        assertEquals(CaptureFormat.RAW, CaptureFormat.fromPref("preference_raw_only"))
        assertEquals(CaptureFormat.JPG_RAW, CaptureFormat.fromPref("preference_raw_yes"))
    }

    @Test
    fun nullUnknownOrLegacyValuesFallBackToJpg() {
        assertEquals(CaptureFormat.JPG, CaptureFormat.fromPref(null))
        assertEquals(CaptureFormat.JPG, CaptureFormat.fromPref(""))
        assertEquals(CaptureFormat.JPG, CaptureFormat.fromPref("preference_raw_something_else"))
    }

    @Test
    fun preferenceValuesMatchUpstreamKeys() {
        assertEquals("preference_raw", CaptureFormat.PREF_KEY)
        assertEquals("preference_raw_no", CaptureFormat.JPG.prefValue)
        assertEquals("preference_raw_only", CaptureFormat.RAW.prefValue)
        assertEquals("preference_raw_yes", CaptureFormat.JPG_RAW.prefValue)
    }

    @Test
    fun savedOutputsMatchFormat() {
        assertTrue(CaptureFormat.JPG.savesJpeg)
        assertFalse(CaptureFormat.JPG.savesRaw)

        assertFalse(CaptureFormat.RAW.savesJpeg)
        assertTrue(CaptureFormat.RAW.savesRaw)

        assertTrue(CaptureFormat.JPG_RAW.savesJpeg)
        assertTrue(CaptureFormat.JPG_RAW.savesRaw)
    }

    @Test
    fun labelsAreShortAndExplicit() {
        assertEquals(listOf("JPG", "RAW", "JPG+RAW"), CaptureFormat.entries.map { it.label })
    }

    @Test
    fun rawRequestFallsBackToJpgWhenLensDoesNotSupportRaw() {
        assertEquals(CaptureFormat.JPG, CaptureFormat.effective(CaptureFormat.RAW, rawSupported = false, rawAllowed = true))
        assertEquals(CaptureFormat.JPG, CaptureFormat.effective(CaptureFormat.JPG_RAW, rawSupported = false, rawAllowed = true))
    }

    @Test
    fun rawRequestFallsBackToJpgWhenPhotoModeDisallowsRaw() {
        assertEquals(CaptureFormat.JPG, CaptureFormat.effective(CaptureFormat.RAW, rawSupported = true, rawAllowed = false))
        assertEquals(CaptureFormat.JPG, CaptureFormat.effective(CaptureFormat.JPG_RAW, rawSupported = true, rawAllowed = false))
    }

    @Test
    fun rawRequestIsHonouredWhenLensAndModeAllowIt() {
        assertEquals(CaptureFormat.RAW, CaptureFormat.effective(CaptureFormat.RAW, rawSupported = true, rawAllowed = true))
        assertEquals(CaptureFormat.JPG_RAW, CaptureFormat.effective(CaptureFormat.JPG_RAW, rawSupported = true, rawAllowed = true))
    }

    @Test
    fun jpgRequestNeverDependsOnRawCapabilities() {
        assertEquals(CaptureFormat.JPG, CaptureFormat.effective(CaptureFormat.JPG, rawSupported = false, rawAllowed = false))
        assertEquals(CaptureFormat.JPG, CaptureFormat.effective(CaptureFormat.JPG, rawSupported = true, rawAllowed = true))
    }

    @Test
    fun onlyTransitionsBetweenJpgAndRawCapableFormatsReconfigureThePipeline() {
        assertTrue(CaptureFormat.requiresRawPipelineChange(CaptureFormat.JPG, CaptureFormat.RAW))
        assertTrue(CaptureFormat.requiresRawPipelineChange(CaptureFormat.RAW, CaptureFormat.JPG))
        assertTrue(CaptureFormat.requiresRawPipelineChange(CaptureFormat.JPG, CaptureFormat.JPG_RAW))
        assertTrue(CaptureFormat.requiresRawPipelineChange(CaptureFormat.JPG_RAW, CaptureFormat.JPG))

        assertFalse(CaptureFormat.requiresRawPipelineChange(CaptureFormat.RAW, CaptureFormat.JPG_RAW))
        assertFalse(CaptureFormat.requiresRawPipelineChange(CaptureFormat.JPG_RAW, CaptureFormat.RAW))
        assertFalse(CaptureFormat.requiresRawPipelineChange(CaptureFormat.RAW, CaptureFormat.RAW))
        assertFalse(CaptureFormat.requiresRawPipelineChange(CaptureFormat.JPG, CaptureFormat.JPG))
    }
}
