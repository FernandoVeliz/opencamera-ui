package com.example.opencameraui.lens

/**
 * Decides whether a selected rear lens is captured through its physical camera or through the
 * logical multi-camera zoom.
 *
 * JPG keeps the logical-camera zoom path so pinch-to-zoom stays available. When RAW output is
 * requested (RAW or JPG+RAW), non-primary lenses are opened as physical cameras so the DNG comes
 * from that lens's own RAW sensor instead of the logical camera's main sensor. The primary lens
 * stays on the logical camera, and lenses that do not report RAW fall back to the zoom path.
 */
object LensCapturePolicy {
    @JvmStatic
    fun shouldUsePhysicalCamera(
        rawRequested: Boolean,
        rawAllowed: Boolean,
        isPrimaryLens: Boolean,
        physicalSupportsRaw: Boolean,
    ): Boolean = rawRequested && rawAllowed && !isPrimaryLens && physicalSupportsRaw
}
