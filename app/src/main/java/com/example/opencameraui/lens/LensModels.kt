package com.example.opencameraui.lens

/** A physical rear lens known to a logical multi-camera. */
data class LensDescriptor(
    val physicalId: String,
    val focalLengthMm: Double,
    val aperture: Double,
    val horizontalFovDegrees: Double,
    val isPrimary: Boolean,
)

/** A lens as shown in the simplified quick selector. */
data class QuickLens(
    val physicalId: String,
    val label: String,
    val horizontalFovDegrees: Double,
    val isPrimary: Boolean,
)

/** A logical back-facing camera and the physical lenses it exposes. */
data class BackLensCamera(
    val cameraIndex: Int,
    val logicalCameraId: String,
    val lenses: List<LensDescriptor>,
)
