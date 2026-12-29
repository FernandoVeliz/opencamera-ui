package com.example.opencameraui.exposure

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.pow

class ShutterPriorityIsoControllerTest {
    private data class SimulationResult(
        val iso: Int,
        val decisions: List<IsoDecision>,
    )

    /**
     * Simulates a camera whose measured luminance is linear in ISO: at ISO 100 the meter reads
     * [sceneLuma]. Values are clipped to the preview's measurable range.
     */
    private fun simulate(
        sceneLuma: Double,
        startIso: Int,
        isoMin: Int = 100,
        isoMax: Int = 25500,
        ev: Double = 0.0,
        samples: Int = 60,
        controller: ShutterPriorityIsoController = ShutterPriorityIsoController(),
    ): SimulationResult {
        var iso = startIso
        val decisions = ArrayList<IsoDecision>(samples)
        repeat(samples) {
            val measured = (sceneLuma * iso / 100.0).coerceIn(1.0e-4, 1.0)
            val decision = controller.update(measured, iso, isoMin, isoMax, ev)
            decisions += decision
            iso = decision.iso
        }
        return SimulationResult(iso, decisions)
    }

    @Test
    fun firstDarkSampleRaisesIsoButRespectsMaximumStep() {
        val controller = ShutterPriorityIsoController()

        val decision = controller.update(
            measuredLuma = 0.045, // 2 stops darker than the 0.18 target
            currentIso = 100,
            isoMin = 100,
            isoMax = 25500,
        )

        assertTrue(decision.applied)
        assertEquals(252, decision.iso) // correction capped at +1.25 EV, rounded to the 1/3-stop grid
        assertEquals(2.0, decision.errorEv, 1.0e-9)
        assertFalse(decision.converged)
        assertEquals(ExposureLimit.NONE, decision.limit)
    }

    @Test
    fun convergesFromDarkSceneAndThenStaysStable() {
        val result = simulate(sceneLuma = 0.02, startIso = 100)

        assertEquals(800, result.iso)
        assertTrue(result.decisions.last().converged)
        val tail = result.decisions.takeLast(20)
        assertTrue("ISO must not move once settled", tail.none { it.applied })
        assertTrue(tail.all { abs(it.errorEv) <= ShutterPriorityIsoController.DEFAULT_SETTLED_EV })
    }

    @Test
    fun convergesDownwardFromBrightStartAndStaysStable() {
        val result = simulate(sceneLuma = 0.09, startIso = 3200)

        assertEquals(200, result.iso)
        assertTrue(result.decisions.last().converged)
        val tail = result.decisions.takeLast(20)
        assertTrue("ISO must not move once settled", tail.none { it.applied })
        assertTrue(tail.all { abs(it.errorEv) <= ShutterPriorityIsoController.DEFAULT_SETTLED_EV })
    }

    @Test
    fun positiveEvRaisesTheTargetAndSelectedIso() {
        val decision = ShutterPriorityIsoController().update(
            measuredLuma = 0.18,
            currentIso = 200,
            isoMin = 100,
            isoMax = 25500,
            ev = 1.0,
        )

        assertEquals(0.36, decision.targetLuma, 1.0e-9)
        assertEquals(1.0, decision.errorEv, 1.0e-9)
        assertTrue(decision.applied)
        assertEquals(317, decision.iso)
    }

    @Test
    fun negativeEvLowersTheTargetAndSelectedIso() {
        val decision = ShutterPriorityIsoController().update(
            measuredLuma = 0.18,
            currentIso = 400,
            isoMin = 100,
            isoMax = 25500,
            ev = -1.0,
        )

        assertEquals(0.09, decision.targetLuma, 1.0e-9)
        assertEquals(-1.0, decision.errorEv, 1.0e-9)
        assertTrue(decision.applied)
        assertEquals(252, decision.iso)
    }

    @Test
    fun smallErrorsInsideDeadbandDoNotChangeIso() {
        val controller = ShutterPriorityIsoController()
        val measured = 0.18 / 2.0.pow(0.09) // +0.09 EV error, inside the 0.10 EV deadband

        val decision = controller.update(measured, currentIso = 400, isoMin = 100, isoMax = 25500)

        assertFalse(decision.applied)
        assertEquals(400, decision.iso)
        assertEquals(0.09, decision.errorEv, 1.0e-9)
    }

    @Test
    fun isoChangesAreRateLimitedButFirstSampleAppliesImmediately() {
        val controller = ShutterPriorityIsoController()

        val first = controller.update(0.045, currentIso = 100, isoMin = 100, isoMax = 25500)
        val second = controller.update(0.045, currentIso = 100, isoMin = 100, isoMax = 25500)
        val third = controller.update(0.045, currentIso = 100, isoMin = 100, isoMax = 25500)

        assertTrue(first.applied)
        assertFalse(second.applied)
        assertEquals(100, second.iso)
        assertTrue(third.applied)
        assertEquals(252, third.iso)
    }

    @Test
    fun resetMakesNextValidSampleEligibleImmediately() {
        val controller = ShutterPriorityIsoController()
        controller.update(0.045, currentIso = 100, isoMin = 100, isoMax = 25500)

        val skipped = controller.update(0.045, currentIso = 100, isoMin = 100, isoMax = 25500)
        assertFalse(skipped.applied)

        controller.reset()
        val afterReset = controller.update(0.045, currentIso = 100, isoMin = 100, isoMax = 25500)
        assertTrue(afterReset.applied)
        assertEquals(252, afterReset.iso)
    }

    @Test
    fun quantizesIsoToThirdStopGrid() {
        val controller = ShutterPriorityIsoController(updateEveryNSamples = 1)

        val decision = controller.update(
            measuredLuma = 0.18 / 2.0.pow(0.4), // +0.4 EV error
            currentIso = 100,
            isoMin = 100,
            isoMax = 25500,
        )

        // 0.4 EV * 0.7 gain = 0.28 EV correction -> 121.4, nearest step on the 1/3-stop grid is 126.
        assertTrue(decision.applied)
        assertEquals(126, decision.iso)
    }

    @Test
    fun holdsAtMaximumIsoAndReportsTooDark() {
        val controller = ShutterPriorityIsoController(updateEveryNSamples = 1)

        val decision = controller.update(
            measuredLuma = 0.045, // 2 stops too dark even at the maximum ISO
            currentIso = 25500,
            isoMin = 100,
            isoMax = 25500,
        )

        assertFalse(decision.applied)
        assertEquals(25500, decision.iso)
        assertEquals(ExposureLimit.TOO_DARK, decision.limit)
        assertFalse(decision.converged)
    }

    @Test
    fun holdsAtMinimumIsoAndReportsTooBright() {
        val controller = ShutterPriorityIsoController(updateEveryNSamples = 1)

        val decision = controller.update(
            measuredLuma = 0.72, // 2 stops too bright even at the minimum ISO
            currentIso = 100,
            isoMin = 100,
            isoMax = 25500,
        )

        assertFalse(decision.applied)
        assertEquals(100, decision.iso)
        assertEquals(ExposureLimit.TOO_BRIGHT, decision.limit)
        assertFalse(decision.converged)
    }

    @Test
    fun rangeLimitWarnsWhenPinnedAtBoundaryBeyondSettledTolerance() {
        val controller = ShutterPriorityIsoController(updateEveryNSamples = 1)

        // ISO cannot move because min == max == 100. A 0.4 EV error is beyond the 0.25 EV settled
        // tolerance, so the UI must get a limit warning rather than reporting "adjusting" forever.
        val tooDark = controller.update(
            measuredLuma = 0.18 / 2.0.pow(0.4),
            currentIso = 100,
            isoMin = 100,
            isoMax = 100,
        )
        assertEquals(ExposureLimit.TOO_DARK, tooDark.limit)
        assertFalse(tooDark.converged)

        val tooBright = controller.update(
            measuredLuma = 0.18 / 2.0.pow(-0.4),
            currentIso = 100,
            isoMin = 100,
            isoMax = 100,
        )
        assertEquals(ExposureLimit.TOO_BRIGHT, tooBright.limit)
        assertFalse(tooBright.converged)
    }

    @Test
    fun smallErrorAtBoundaryInsideSettledToleranceIsNotAWarning() {
        val controller = ShutterPriorityIsoController(updateEveryNSamples = 1)

        val nearTarget = controller.update(
            measuredLuma = 0.18 / 2.0.pow(0.2),
            currentIso = 100,
            isoMin = 100,
            isoMax = 100,
        )

        assertEquals(ExposureLimit.NONE, nearTarget.limit)
        assertTrue(nearTarget.converged)
        assertFalse(nearTarget.applied)
    }

    @Test
    fun rangeLimitWarnsEarlyBeforeReachingBoundaryWhenErrorExceedsThreshold() {
        val controller = ShutterPriorityIsoController(updateEveryNSamples = 1)

        // At ISO 800 with a 1000 ISO cap and a 1.5 EV deficit, ISO still has room to rise, but the
        // required ISO is already beyond the device maximum, so a warning is useful immediately.
        val decision = controller.update(
            measuredLuma = 0.18 / 2.0.pow(1.5),
            currentIso = 800,
            isoMin = 100,
            isoMax = 1000,
        )

        assertEquals(ExposureLimit.TOO_DARK, decision.limit)
        assertTrue(decision.applied)
        assertEquals(1000, decision.iso)
    }

    @Test
    fun simulatedDarkSceneClampsAtMaximumAndReportsLimit() {
        val result = simulate(
            sceneLuma = 0.005,
            startIso = 100,
            isoMax = 800,
        )

        assertEquals(800, result.iso)
        assertEquals(ExposureLimit.TOO_DARK, result.decisions.last().limit)
        assertTrue(result.decisions.takeLast(20).none { it.applied })
    }

    @Test
    fun explicitTargetCanBeUsedForCalibratedExposure() {
        val decision = ShutterPriorityIsoController().updateForTarget(
            measuredLuma = 0.025, // half of the explicit 0.05 target => +1 EV error
            currentIso = 400,
            isoMin = 100,
            isoMax = 25500,
            targetLuma = 0.05,
        )

        assertEquals(0.05, decision.targetLuma, 1.0e-12)
        assertEquals(1.0, decision.errorEv, 1.0e-9)
        assertTrue(decision.applied)
        assertEquals(635, decision.iso) // 400 * 2^0.7 -> 649, nearest 1/3-stop step is 635
    }

    @Test
    fun explicitTargetIsClampedToValidLumaWindow() {
        val low = ShutterPriorityIsoController().updateForTarget(0.18, 400, 100, 25500, 1.0e-9)
        val high = ShutterPriorityIsoController().updateForTarget(0.18, 400, 100, 25500, 9.0)

        assertEquals(1.0e-4, low.targetLuma, 0.0)
        assertEquals(1.0, high.targetLuma, 0.0)
    }

    @Test(expected = IllegalArgumentException::class)
    fun explicitTargetMustBePositive() {
        ShutterPriorityIsoController().updateForTarget(0.18, 400, 100, 25500, 0.0)
    }

    @Test
    fun invalidLumaIsIgnoredAndDoesNotConsumeTheUpdateSlot() {
        val controller = ShutterPriorityIsoController()

        val nan = controller.update(Double.NaN, 100, 100, 25500)
        val infinite = controller.update(Double.POSITIVE_INFINITY, 100, 100, 25500)
        val negative = controller.update(-0.2, 100, 100, 25500)
        val valid = controller.update(0.045, 100, 100, 25500)

        assertFalse(nan.applied)
        assertFalse(infinite.applied)
        assertFalse(negative.applied)
        assertEquals(ExposureLimit.NONE, nan.limit)
        assertTrue("First valid sample must still be eligible", valid.applied)
        assertEquals(252, valid.iso)
    }

    @Test
    fun zeroLumaIsTreatedAsPitchBlackAndReportsTooDarkAtMaximumIso() {
        val controller = ShutterPriorityIsoController(updateEveryNSamples = 1)

        val decision = controller.update(
            measuredLuma = 0.0,
            currentIso = 25500,
            isoMin = 100,
            isoMax = 25500,
        )

        assertFalse(decision.applied)
        assertEquals(25500, decision.iso)
        assertEquals(ExposureLimit.TOO_DARK, decision.limit)
        assertFalse(decision.converged)
        assertTrue("Zero must produce a positive error rather than being ignored", decision.errorEv > 0.0)
    }

    @Test
    fun currentIsoIsClampedToTheReportedRange() {
        val controller = ShutterPriorityIsoController()

        val decision = controller.update(0.18, currentIso = 50, isoMin = 100, isoMax = 25500)

        assertEquals(100, decision.iso)
        assertFalse(decision.applied)
        assertTrue(decision.converged)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsNonPositiveMinimumIso() {
        ShutterPriorityIsoController().update(0.18, currentIso = 100, isoMin = 0, isoMax = 25500)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsInvertedIsoRange() {
        ShutterPriorityIsoController().update(0.18, currentIso = 100, isoMin = 800, isoMax = 400)
    }
}
