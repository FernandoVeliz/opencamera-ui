package com.example.opencameraui.lens

import android.content.Context
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import kotlin.math.abs
import kotlin.math.atan2

/**
 * Builds the rear lens catalog from Camera2 characteristics.
 *
 * The camera index is the position in CameraManager.getCameraIdList(), matching Open Camera's
 * integer camera IDs and its userSwitchToCamera(cameraId, physicalId) API. Physical lenses are the
 * IDs exposed by CameraCharacteristics.getPhysicalCameraIds() on logical multi-camera devices.
 */
class BackLensCatalog(context: Context) {
    private val appContext = context.applicationContext
    private val cameraManager = appContext.getSystemService(Context.CAMERA_SERVICE) as CameraManager

    private val cameras: List<BackLensCamera> by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { buildCatalog() }

    fun getBackCameras(): List<BackLensCamera> = cameras

    fun findCamera(cameraIndex: Int): BackLensCamera? = cameras.firstOrNull { it.cameraIndex == cameraIndex }

    /** The first back-facing logical camera with multiple physical lenses. */
    fun defaultBackCamera(): BackLensCamera? = cameras.firstOrNull()

    private fun buildCatalog(): List<BackLensCamera> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return emptyList()
        val cameraIds = try {
            cameraManager.cameraIdList
        } catch (e: CameraAccessException) {
            return emptyList()
        }

        val result = ArrayList<BackLensCamera>()
        for ((index, cameraId) in cameraIds.withIndex()) {
            val logical = try {
                cameraManager.getCameraCharacteristics(cameraId)
            } catch (e: CameraAccessException) {
                continue
            }
            if (logical.get(CameraCharacteristics.LENS_FACING) != CameraCharacteristics.LENS_FACING_BACK) continue

            val physicalIds = try {
                logical.physicalCameraIds
            } catch (e: RuntimeException) {
                emptySet()
            }
            if (physicalIds.size < 2) continue

            val logicalFocal = logical.firstFocalLength() ?: continue
            val logicalAperture = logical.firstAperture() ?: continue
            val logicalFov = horizontalFov(logical) ?: continue

            val lenses = physicalIds.mapNotNull { physicalId ->
                val physical = try {
                    cameraManager.getCameraCharacteristics(physicalId)
                } catch (e: CameraAccessException) {
                    return@mapNotNull null
                }
                val focal = physical.firstFocalLength() ?: return@mapNotNull null
                val aperture = physical.firstAperture() ?: return@mapNotNull null
                val fov = horizontalFov(physical) ?: return@mapNotNull null
                val sameFocal = abs(focal - logicalFocal) / logicalFocal <= PRIMARY_RELATIVE_TOLERANCE
                val sameAperture = abs(aperture - logicalAperture) / logicalAperture <= PRIMARY_RELATIVE_TOLERANCE
                val similarFov = abs(fov - logicalFov) <= PRIMARY_FOV_TOLERANCE_DEGREES
                LensDescriptor(
                    physicalId = physicalId,
                    focalLengthMm = focal,
                    aperture = aperture,
                    horizontalFovDegrees = fov,
                    isPrimary = sameFocal && sameAperture && similarFov,
                )
            }
            if (lenses.size < 2) continue

            val withPrimary = if (lenses.any { it.isPrimary }) {
                lenses
            } else {
                // Logical characteristics usually mirror the main lens. If no physical lens
                // matches exactly, treat the physically closest one as the 1x reference.
                val closest = lenses.minByOrNull { abs(it.horizontalFovDegrees - logicalFov) }!!
                lenses.map { if (it.physicalId == closest.physicalId) it.copy(isPrimary = true) else it }
            }
            result.add(BackLensCamera(cameraIndex = index, logicalCameraId = cameraId, lenses = withPrimary))
        }
        return result
    }

    private fun CameraCharacteristics.firstFocalLength(): Double? =
        get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.firstOrNull()?.takeIf { it > 0f }?.toDouble()

    private fun CameraCharacteristics.firstAperture(): Double? =
        get(CameraCharacteristics.LENS_INFO_AVAILABLE_APERTURES)?.firstOrNull()?.takeIf { it > 0f }?.toDouble()

    private fun horizontalFov(characteristics: CameraCharacteristics): Double? {
        val active = characteristics.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE) ?: return null
        val pixelArray = characteristics.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE) ?: return null
        val sensorSize = characteristics.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE) ?: return null
        val focal = characteristics.firstFocalLength() ?: return null
        if (pixelArray.width <= 0) return null
        val activeFraction = active.width().toDouble() / pixelArray.width.toDouble()
        val activeSensorWidth = sensorSize.width * activeFraction
        return Math.toDegrees(2.0 * atan2(activeSensorWidth, 2.0 * focal))
    }

    private companion object {
        const val PRIMARY_RELATIVE_TOLERANCE = 0.03
        const val PRIMARY_FOV_TOLERANCE_DEGREES = 2.0
    }
}
