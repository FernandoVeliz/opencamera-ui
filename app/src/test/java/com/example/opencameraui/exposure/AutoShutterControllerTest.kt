package com.example.opencameraui.exposure

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.pow

class AutoShutterControllerTest {
    private val allowed = ShutterSpeedOptions.allPresets().map { it.nanoseconds }
    private val shutter1_60 = 16_666_667L
    private val shutter1_30 = 33_333_333L
    private val shutter1_125 = 8_000_000L

    private fun step(index: Int): Long = allowed[index % allowed.size]

    @Test
    fun darkerSceneLengthensShutterWithStepLimitAndThirdStopGrid() {
        val decision = AutoShutterController().updateForTarget(
            measuredLuma = 0.09, // one stop darker than the 0.18 target
            currentShutterNs = shutter1_60,
            targetLuma = 0.18,
            allowedShuttersNs = allowed,
        )

        assertTrue(decision.applied)
        assertEquals(1.0, decision.errorEv, 1.0e-9)
        // Desired 16.67 ms * 2^0.7 = 27.1 ms; nearest one-third stop is 1/40 s (25 ms).
        assertEquals(25_000_000L, decision.shutterNs)
        assertEquals(ExposureLimit.NONE, decision.limit)
        assertFalse(decision.converged)
    }

    @Test
    fun convergesUpwardFromTooFastShutterAndStaysStable() {
        val controller = AutoShutterController()
        var shutter = shutter1_125
        val sceneLuma = 0.07 // at 1/60 this would read 0.07; target 0.18 needs a longer exposure
        val decisions = ArrayList<ShutterDecision>()
        repeat(80) {
            val measured = (sceneLuma * shutter / shutter1_60).coerceIn(1.0e-4, 1.0)
            val decision = controller.updateForTarget(measured, shutter, 0.18, allowed)
            decisions += decision
            shutter = decision.shutterNs
        }

        assertTrue("Expected convergence, last=$shutter error=${decisions.last().errorEv}", decisions.last().converged)
        assertTrue(abs(decisions.last().errorEv) <= AutoShutterController.DEFAULT_SETTLED_EV)
        val tail = decisions.takeLast(30)
        assertTrue("Shutter must stop moving once settled", tail.none { it.applied })
        assertTrue(shutter > shutter1_60)
        assertTrue(shutter <= 200_000_000L)
    }

    @Test
    fun convergesDownwardFromTooSlowShutter() {
        val controller = AutoShutterController()
        var shutter = 125_000_000L // 1/8
        val sceneLuma = 0.35 // at 1/60 this reads 0.35; target needs a shorter exposure
        val decisions = ArrayList<ShutterDecision>()
        repeat(80) {
            val measured = (sceneLuma * shutter / shutter1_60).coerceIn(1.0e-4, 1.0)
            val decision = controller.updateForTarget(measured, shutter, 0.18, allowed)
            decisions += decision
            shutter = decision.shutterNs
        }

        assertTrue("Expected convergence, last=$shutter error=${decisions.last().errorEv}", decisions.last().converged)
        val tail = decisions.takeLast(30)
        assertTrue("Shutter must stop moving once settled", tail.none { it.applied })
        assertTrue(shutter < 125_000_000L)
    }

    @Test
    fun clampsAtLongestAllowedShutterAndReportsTooDark() {
        val controller = AutoShutterController(updateEveryNSamples = 1)
        val decision = controller.updateForTarget(
            measuredLuma = 0.018, // 10x darker than target
            currentShutterNs = 200_000_000L, // already at 1/5 s
            targetLuma = 0.18,
            allowedShuttersNs = allowed,
        )

        assertEquals(200_000_000L, decision.shutterNs)
        assertFalse(decision.applied)
        assertEquals(ExposureLimit.TOO_DARK, decision.limit)
        assertFalse(decision.converged)
    }

    @Test
    fun clampsAtShortestAllowedShutterAndReportsTooBright() {
        val controller = AutoShutterController(updateEveryNSamples = 1)
        val decision = controller.updateForTarget(
            measuredLuma = 0.72, // 4x brighter than target
            currentShutterNs = 125_000L, // already at 1/8000 s
            targetLuma = 0.18,
            allowedShuttersNs = allowed,
        )

        assertEquals(125_000L, decision.shutterNs)
        assertFalse(decision.applied)
        assertEquals(ExposureLimit.TOO_BRIGHT, decision.limit)
        assertFalse(decision.converged)
    }

    @Test
    fun extremeDarkSceneClampsAtLongestAllowedThroughSimulation() {
        val controller = AutoShutterController()
        var shutter = shutter1_60
        val decisions = ArrayList<ShutterDecision>()
        repeat(100) {
            val measured = (0.005 * shutter / shutter1_60).coerceIn(1.0e-4, 1.0)
            val decision = controller.updateForTarget(measured, shutter, 0.18, allowed)
            decisions += decision
            shutter = decision.shutterNs
        }

        assertEquals(200_000_000L, shutter)
        assertEquals(ExposureLimit.TOO_DARK, decisions.last().limit)
        assertTrue(decisions.takeLast(20).none { it.applied })
    }

    @Test
    fun smallErrorsInsideDeadbandDoNotChangeShutter() {
        val decision = AutoShutterController().updateForTarget(
            measuredLuma = 0.18 / 2.0.pow(0.09),
            currentShutterNs = shutter1_60,
            targetLuma = 0.18,
            allowedShuttersNs = allowed,
        )

        assertFalse(decision.applied)
        assertEquals(shutter1_60, decision.shutterNs)
        assertEquals(0.09, decision.errorEv, 1.0e-9)
    }

    @Test
    fun updatesAreRateLimitedAndResetMakesNextSampleImmediate() {
        val controller = AutoShutterController()
        val first = controller.updateForTarget(0.09, shutter1_60, 0.18, allowed)
        val second = controller.updateForTarget(0.09, shutter1_60, 0.18, allowed)
        val third = controller.updateForTarget(0.09, shutter1_60, 0.18, allowed)

        assertTrue(first.applied)
        assertFalse(second.applied)
        assertEquals(shutter1_60, second.shutterNs)
        assertTrue(third.applied)

        controller.reset()
        val afterReset = controller.updateForTarget(0.09, shutter1_60, 0.18, allowed)
        assertTrue(afterReset.applied)
    }

    @Test
    fun zeroLumaAtLongestShutterReportsTooDark() {
        val decision = AutoShutterController(updateEveryNSamples = 1).updateForTarget(
            measuredLuma = 0.0,
            currentShutterNs = 200_000_000L,
            targetLuma = 0.18,
            allowedShuttersNs = allowed,
        )

        assertEquals(ExposureLimit.TOO_DARK, decision.limit)
        assertTrue(decision.errorEv > 0.0)
        assertFalse(decision.converged)
    }

    @Test
    fun invalidLumaIsIgnoredWithoutConsumingUpdateSlot() {
        val controller = AutoShutterController()
        val nan = controller.updateForTarget(Double.NaN, shutter1_60, 0.18, allowed)
        val negative = controller.updateForTarget(-0.1, shutter1_60, 0.18, allowed)
        val valid = controller.updateForTarget(0.09, shutter1_60, 0.18, allowed)

        assertFalse(nan.applied)
        assertFalse(negative.applied)
        assertEquals(ExposureLimit.NONE, nan.limit)
        assertTrue(valid.applied)
    }

    @Test
    fun nonGridCurrentShutterIsSnappedToNearestAllowed() {
        val controller = AutoShutterController(updateEveryNSamples = 1)
        val decision = controller.updateForTarget(
            measuredLuma = 0.18,
            currentShutterNs = 1L, // nonsense tiny value, not on the grid
            targetLuma = 0.18,
            allowedShuttersNs = allowed,
        )

        assertEquals(125_000L, decision.shutterNs)
        assertFalse(decision.applied) // snapped equivalent of current, error is zero
    }

    @Test
    fun earlyDarkWarningWhenRequiredShutterExceedsMaximum() {
        val controller = AutoShutterController(updateEveryNSamples = 1)
        val decision = controller.updateForTarget(
            measuredLuma = 0.18 / 2.0.pow(3.0), // needs 8x longer than 1/5 s
            currentShutterNs = 200_000_000L,
            targetLuma = 0.18,
            allowedShuttersNs = allowed,
        )

        assertEquals(ExposureLimit.TOO_DARK, decision.limit)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsEmptyAllowedList() {
        AutoShutterController().updateForTarget(0.18, shutter1_60, 0.18, emptyList())
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsUnsortedAllowedList() {
        AutoShutterController().updateForTarget(0.18, shutter1_60, 0.18, listOf(2_000_000L, 1_000_000L))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsNonPositiveTarget() {
        AutoShutterController().updateForTarget(0.18, shutter1_60, 0.0, allowed)
    }
}
