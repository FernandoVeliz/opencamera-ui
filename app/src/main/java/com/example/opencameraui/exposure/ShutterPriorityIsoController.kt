package com.example.opencameraui.exposure

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** Whether the requested brightness is achievable within the camera's ISO range. */
enum class ExposureLimit {
    NONE,

    /** Even at the lowest available ISO the metered scene is brighter than the target. */
    TOO_BRIGHT,

    /** Even at the highest available ISO the metered scene is darker than the target. */
    TOO_DARK,
}

/**
 * Result of offering one metered luminance sample to [ShutterPriorityIsoController].
 *
 * [iso] is always the ISO the camera should use for the next request: either the unchanged
 * current ISO or a newly selected value when [applied] is true.
 *
 * [errorEv] is positive when the scene is darker than the target (ISO needs to rise) and
 * negative when it is brighter (ISO needs to fall).
 */
data class IsoDecision(
    val iso: Int,
    val targetLuma: Double,
    val errorEv: Double,
    val applied: Boolean,
    val limit: ExposureLimit,
    val converged: Boolean,
)

/**
 * Pure control logic for shutter-priority auto ISO.
 *
 * Android Camera2 has no shutter-priority AE mode. When the shutter is fixed by the user, the
 * app runs with AE off and chooses ISO from metered preview luminance. This class contains only
 * the deterministic decision logic so it can be unit tested without a camera; the preview layer
 * supplies luminance and applies the returned ISO to the repeating request.
 *
 * @param baseTargetLuma target linear relative luminance at 0 EV (0.18 is mid-grey).
 * @param gain fraction of the measured error to correct on each update.
 * @param maxStepEv largest ISO change allowed in one update, in stops.
 * @param deadbandEv errors at or below this magnitude do not trigger an ISO change.
 * @param limitWarningEv error magnitude required before a range-limit warning is reported.
 * @param settledEv error magnitude at or below which the exposure is considered converged.
 * @param isoStepEv spacing of the ISO grid, in stops (1/3 stop by default).
 * @param updateEveryNSamples minimum number of valid samples between ISO changes.
 */
class ShutterPriorityIsoController(
    private val baseTargetLuma: Double = DEFAULT_TARGET_LUMA,
    private val gain: Double = DEFAULT_GAIN,
    private val maxStepEv: Double = DEFAULT_MAX_STEP_EV,
    private val deadbandEv: Double = DEFAULT_DEADBAND_EV,
    private val limitWarningEv: Double = DEFAULT_LIMIT_WARNING_EV,
    private val settledEv: Double = DEFAULT_SETTLED_EV,
    private val isoStepEv: Double = DEFAULT_ISO_STEP_EV,
    private val updateEveryNSamples: Int = DEFAULT_UPDATE_EVERY_N_SAMPLES,
) {
    init {
        require(baseTargetLuma > 0.0 && baseTargetLuma.isFinite()) { "baseTargetLuma must be positive and finite" }
        require(gain > 0.0 && gain.isFinite()) { "gain must be positive and finite" }
        require(maxStepEv > 0.0 && maxStepEv.isFinite()) { "maxStepEv must be positive and finite" }
        require(deadbandEv >= 0.0 && deadbandEv.isFinite()) { "deadbandEv must be non-negative and finite" }
        require(limitWarningEv >= 0.0 && limitWarningEv.isFinite()) { "limitWarningEv must be non-negative and finite" }
        require(settledEv >= 0.0 && settledEv.isFinite()) { "settledEv must be non-negative and finite" }
        require(isoStepEv > 0.0 && isoStepEv.isFinite()) { "isoStepEv must be positive and finite" }
        require(updateEveryNSamples >= 1) { "updateEveryNSamples must be at least 1" }
    }

    private var validSamples: Long = 0L
    private var lastUpdateSample: Long = Long.MIN_VALUE

    /** Forget sampling history, e.g. after switching lens, restarting preview, or re-entering the mode. */
    fun reset() {
        validSamples = 0L
        lastUpdateSample = Long.MIN_VALUE
    }

    /**
     * Feed one sample of measured linear relative luminance.
     *
     * Invalid luminance (non-finite, zero, or negative) is ignored. Luminance is otherwise clamped
     * to the supported measurement window. The first valid sample after construction or [reset]
     * is eligible to update ISO immediately; subsequent changes are rate limited to one every
     * [updateEveryNSamples] valid samples.
     */
    fun update(
        measuredLuma: Double,
        currentIso: Int,
        isoMin: Int,
        isoMax: Int,
        ev: Double = 0.0,
    ): IsoDecision {
        val clampedEv = if (ev.isFinite()) ev.coerceIn(-MAX_EV, MAX_EV) else 0.0
        return updateForTarget(measuredLuma, currentIso, isoMin, isoMax, baseTargetLuma * 2.0.pow(clampedEv))
    }

    /**
     * Like [update], but with an explicit target linear luminance instead of a target derived
     * from [baseTargetLuma] and EV. Used when the shutter-priority target is calibrated from the
     * device's own auto-exposure output instead of a fixed 18% grey target.
     */
    fun updateForTarget(
        measuredLuma: Double,
        currentIso: Int,
        isoMin: Int,
        isoMax: Int,
        targetLuma: Double,
    ): IsoDecision {
        require(isoMin > 0) { "isoMin must be positive" }
        require(isoMax >= isoMin) { "isoMax must not be below isoMin" }
        require(currentIso > 0) { "currentIso must be positive" }
        require(targetLuma.isFinite() && targetLuma > 0.0) { "targetLuma must be positive and finite" }

        val clampedIso = currentIso.coerceIn(isoMin, isoMax)
        val target = targetLuma.coerceIn(MIN_LUMA, MAX_LUMA)

        if (!measuredLuma.isFinite() || measuredLuma < 0.0) {
            return IsoDecision(
                iso = clampedIso,
                targetLuma = target,
                errorEv = 0.0,
                applied = false,
                limit = ExposureLimit.NONE,
                converged = false,
            )
        }

        // A valid metering of exactly zero (pitch-black preview) is clamped to the darkest
        // measurable luminance instead of being ignored, so it can converge or report TOO_DARK.
        val luma = measuredLuma.coerceIn(MIN_LUMA, MAX_LUMA)
        val errorEv = ln(target / luma) / LN_2
        val neededIso = clampedIso * 2.0.pow(errorEv)
        val atMaxIso = clampedIso >= isoMax
        val atMinIso = clampedIso <= isoMin
        // Warn early when the correction would need an ISO outside the device range, or whenever
        // ISO is already pinned at a boundary and a meaningful error remains. The second case
        // prevents the UI from sitting on "Adjusting..." forever when no further change is possible.
        val limit = when {
            errorEv > 0.0 && (
                (errorEv > limitWarningEv && neededIso > isoMax) ||
                    (atMaxIso && errorEv > settledEv)
                ) -> ExposureLimit.TOO_DARK
            errorEv < 0.0 && (
                (errorEv < -limitWarningEv && neededIso < isoMin) ||
                    (atMinIso && errorEv < -settledEv)
                ) -> ExposureLimit.TOO_BRIGHT
            else -> ExposureLimit.NONE
        }
        val converged = abs(errorEv) <= settledEv

        validSamples++
        val updateDue = lastUpdateSample == Long.MIN_VALUE ||
            validSamples - lastUpdateSample >= updateEveryNSamples
        if (!updateDue) {
            return IsoDecision(clampedIso, target, errorEv, applied = false, limit = limit, converged = converged)
        }
        lastUpdateSample = validSamples

        if (abs(errorEv) <= deadbandEv) {
            return IsoDecision(clampedIso, target, errorEv, applied = false, limit = limit, converged = converged)
        }

        val correctionEv = (errorEv * gain).coerceIn(-maxStepEv, maxStepEv)
        val nextIso = quantizeIso(clampedIso * 2.0.pow(correctionEv), isoMin, isoMax)
        if (nextIso == clampedIso) {
            return IsoDecision(clampedIso, target, errorEv, applied = false, limit = limit, converged = converged)
        }

        return IsoDecision(
            iso = nextIso,
            targetLuma = target,
            errorEv = errorEv,
            applied = true,
            limit = limit,
            converged = converged,
        )
    }

    private fun quantizeIso(desiredIso: Double, isoMin: Int, isoMax: Int): Int {
        val stepsFromMin = ln(desiredIso / isoMin) / LN_2 / isoStepEv
        val quantized = isoMin * 2.0.pow(stepsFromMin.roundToInt() * isoStepEv)
        return quantized.roundToLong().coerceIn(isoMin.toLong(), isoMax.toLong()).toInt()
    }

    companion object {
        const val DEFAULT_TARGET_LUMA = 0.18
        const val DEFAULT_GAIN = 0.7
        const val DEFAULT_MAX_STEP_EV = 1.25
        const val DEFAULT_DEADBAND_EV = 0.10
        const val DEFAULT_LIMIT_WARNING_EV = 0.50
        const val DEFAULT_SETTLED_EV = 0.25
        const val DEFAULT_ISO_STEP_EV = 1.0 / 3.0
        const val DEFAULT_UPDATE_EVERY_N_SAMPLES = 2

        private const val MIN_LUMA = 1.0e-4
        private const val MAX_LUMA = 1.0
        private const val MAX_EV = 10.0
        private val LN_2 = ln(2.0)
    }
}
