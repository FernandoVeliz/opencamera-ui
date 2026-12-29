package com.example.opencameraui.exposure

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow

/** Result of offering one luminance sample to [AutoShutterController]. */
data class ShutterDecision(
    val shutterNs: Long,
    val targetLuma: Double,
    val errorEv: Double,
    val applied: Boolean,
    val limit: ExposureLimit,
    val converged: Boolean,
)

/**
 * Pure control logic for auto shutter with a fixed manual ISO (ISO priority).
 *
 * This mirrors [ShutterPriorityIsoController] in the log/EV domain, but the controlled quantity is
 * exposure time. Values are snapped to the allowed one-third-stop shutter scale supplied by the
 * caller. The preview layer supplies luma, applies the returned shutter time, and enforces a
 * cooldown so corrections are not stacked on stale Camera2 preview frames.
 */
class AutoShutterController(
    private val gain: Double = DEFAULT_GAIN,
    private val maxStepEv: Double = DEFAULT_MAX_STEP_EV,
    private val deadbandEv: Double = DEFAULT_DEADBAND_EV,
    private val limitWarningEv: Double = DEFAULT_LIMIT_WARNING_EV,
    private val settledEv: Double = DEFAULT_SETTLED_EV,
    private val updateEveryNSamples: Int = DEFAULT_UPDATE_EVERY_N_SAMPLES,
) {
    init {
        require(gain > 0.0 && gain.isFinite()) { "gain must be positive and finite" }
        require(maxStepEv > 0.0 && maxStepEv.isFinite()) { "maxStepEv must be positive and finite" }
        require(deadbandEv >= 0.0 && deadbandEv.isFinite()) { "deadbandEv must be non-negative and finite" }
        require(limitWarningEv >= 0.0 && limitWarningEv.isFinite()) { "limitWarningEv must be non-negative and finite" }
        require(settledEv >= 0.0 && settledEv.isFinite()) { "settledEv must be non-negative and finite" }
        require(updateEveryNSamples >= 1) { "updateEveryNSamples must be at least 1" }
    }

    private var validSamples: Long = 0L
    private var lastUpdateSample: Long = Long.MIN_VALUE

    fun reset() {
        validSamples = 0L
        lastUpdateSample = Long.MIN_VALUE
    }

    /**
     * @param measuredLuma measured linear relative luminance from the preview.
     * @param currentShutterNs shutter time currently applied, normally one of [allowedShuttersNs].
     * @param targetLuma target linear luminance.
     * @param allowedShuttersNs strictly increasing allowed shutter times in nanoseconds.
     */
    fun updateForTarget(
        measuredLuma: Double,
        currentShutterNs: Long,
        targetLuma: Double,
        allowedShuttersNs: List<Long>,
    ): ShutterDecision {
        require(allowedShuttersNs.isNotEmpty()) { "allowedShuttersNs must not be empty" }
        require(allowedShuttersNs.all { it > 0L }) { "allowed shutter times must be positive" }
        for (index in 1 until allowedShuttersNs.size) {
            require(allowedShuttersNs[index] > allowedShuttersNs[index - 1]) { "allowed shutter times must be strictly increasing" }
        }
        require(targetLuma.isFinite() && targetLuma > 0.0) { "targetLuma must be positive and finite" }

        val current = nearestAllowed(currentShutterNs, allowedShuttersNs)
        val target = targetLuma.coerceIn(MIN_LUMA, MAX_LUMA)
        if (!measuredLuma.isFinite() || measuredLuma < 0.0) {
            return ShutterDecision(current, target, 0.0, applied = false, limit = ExposureLimit.NONE, converged = false)
        }

        val luma = measuredLuma.coerceIn(MIN_LUMA, MAX_LUMA)
        val errorEv = ln(target / luma) / LN_2
        val neededShutter = current.toDouble() * 2.0.pow(errorEv)
        val allowedMin = allowedShuttersNs.first()
        val allowedMax = allowedShuttersNs.last()
        val atMin = current <= allowedMin
        val atMax = current >= allowedMax
        val limit = when {
            errorEv > 0.0 && (
                (errorEv > limitWarningEv && neededShutter > allowedMax.toDouble()) ||
                    (atMax && errorEv > settledEv)
                ) -> ExposureLimit.TOO_DARK
            errorEv < 0.0 && (
                (errorEv < -limitWarningEv && neededShutter < allowedMin.toDouble()) ||
                    (atMin && errorEv < -settledEv)
                ) -> ExposureLimit.TOO_BRIGHT
            else -> ExposureLimit.NONE
        }
        val converged = abs(errorEv) <= settledEv

        validSamples++
        val updateDue = lastUpdateSample == Long.MIN_VALUE || validSamples - lastUpdateSample >= updateEveryNSamples
        if (!updateDue) {
            return ShutterDecision(current, target, errorEv, applied = false, limit = limit, converged = converged)
        }
        lastUpdateSample = validSamples

        if (abs(errorEv) <= deadbandEv) {
            return ShutterDecision(current, target, errorEv, applied = false, limit = limit, converged = converged)
        }

        val correctionEv = (errorEv * gain).coerceIn(-maxStepEv, maxStepEv)
        val desired = current.toDouble() * 2.0.pow(correctionEv)
        val next = nearestAllowed(desired, allowedShuttersNs)
        if (next == current) {
            return ShutterDecision(current, target, errorEv, applied = false, limit = limit, converged = converged)
        }
        return ShutterDecision(next, target, errorEv, applied = true, limit = limit, converged = converged)
    }

    private fun nearestAllowed(valueNs: Number, allowed: List<Long>): Long {
        val target = ln(valueNs.toDouble())
        return allowed.minByOrNull { abs(ln(it.toDouble()) - target) }!!
    }

    companion object {
        const val DEFAULT_GAIN = 0.7
        const val DEFAULT_MAX_STEP_EV = 1.25
        const val DEFAULT_DEADBAND_EV = 0.10
        const val DEFAULT_LIMIT_WARNING_EV = 0.50
        const val DEFAULT_SETTLED_EV = 0.25
        const val DEFAULT_UPDATE_EVERY_N_SAMPLES = 2

        private const val MIN_LUMA = 1.0e-4
        private const val MAX_LUMA = 1.0
        private val LN_2 = ln(2.0)
    }
}
