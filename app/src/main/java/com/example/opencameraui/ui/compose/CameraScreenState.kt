package com.example.opencameraui.ui.compose

import android.content.Context
import com.example.opencameraui.capture.CaptureFormat
import com.example.opencameraui.lens.QuickLens
import com.example.opencameraui.ui.CaptureFormatControlView
import com.example.opencameraui.ui.ExposureUiSnapshot
import com.example.opencameraui.ui.QuickLensControlView
import com.example.opencameraui.ui.ShutterPriorityControlView
import net.sourceforge.opencamera.MainActivity
import net.sourceforge.opencamera.R
import net.sourceforge.opencamera.preview.Preview

/** Immutable state polled from the camera engine for the modern Compose camera screen. */
data class CameraScreenState(
    val ready: Boolean = false,
    val isVideo: Boolean = false,
    val isVideoRecording: Boolean = false,
    val isBusy: Boolean = false,
    val canSwitchCamera: Boolean = false,
    val supportsFlash: Boolean = false,
    val flashLabel: String = "",
    val flashIconRes: Int = R.drawable.flash_off,
    val quickLenses: List<QuickLens> = emptyList(),
    val availableLenses: List<QuickLens> = emptyList(),
    val selectedLensId: String? = null,
    val formatVisible: Boolean = false,
    val requestedFormat: CaptureFormat = CaptureFormat.JPG,
    val effectiveFormat: CaptureFormat = CaptureFormat.JPG,
    val rawAvailable: Boolean = false,
    val exposure: ExposureUiSnapshot? = null,
    val popupOpen: Boolean = false,
    val isPreviewPaused: Boolean = false,
    val pauseActionsVisible: Boolean = false,
)

/**
 * Thin bridge between the Compose camera screen and the existing Open Camera engine.
 *
 * Format, lens and exposure actions keep using the already-tested controllers attached to the
 * legacy overlay views, so both screens share one source of truth (preferences and Preview state).
 */
class CameraScreenBridge(
    val activity: MainActivity,
    val preview: Preview,
    private val exposureControl: ShutterPriorityControlView,
    private val formatControl: CaptureFormatControlView,
    private val quickLensControl: QuickLensControlView,
) {
    // Keep the format UI stable while the camera controller is briefly absent during a lens or
    // mode switch: show the requested raw format instead of flashing JPG for a polling tick.
    private var cachedEffectiveFormat: CaptureFormat? = null
    private var cachedRawAvailable: Boolean = true

    fun readState(): CameraScreenState {
        val context: Context = activity
        val controller = preview.getCameraController()
        val cameraReady = controller != null
        val isVideo = preview.isVideo()
        val selectedLens = activity.getSelectedBackLensId()
        val showLens = !isVideo && selectedLens != null
        val flashValue = preview.getCurrentFlashValue()
        val flashLabel = flashLabel(context, flashValue)

        val requested = formatControl.getRequestedFormat()
        val rawAvailableNow = formatControl.isRawAvailable()
        val effectiveNow = formatControl.getEffectiveFormat()
        if (cameraReady) {
            cachedEffectiveFormat = effectiveNow
            cachedRawAvailable = rawAvailableNow
        }
        val formatVisible = !isVideo
        val rawAvailable = if (cameraReady) rawAvailableNow else cachedRawAvailable
        val effective = when {
            cameraReady -> effectiveNow
            !requested.savesRaw -> CaptureFormat.JPG
            cachedRawAvailable -> requested
            else -> cachedEffectiveFormat ?: CaptureFormat.JPG
        }
        val paused = preview.isPreviewPaused()
        val savingDone = paused &&
            activity.getApplicationInterface().getImageSaver().getNRealImagesToSave() == 0
        return CameraScreenState(
            ready = cameraReady,
            isVideo = isVideo,
            isVideoRecording = preview.isVideoRecording(),
            isBusy = preview.isTakingPhotoOrOnTimer(),
            canSwitchCamera = preview.canSwitchCamera(),
            supportsFlash = preview.supportsFlash(),
            flashLabel = flashLabel,
            flashIconRes = flashIcon(flashValue),
            quickLenses = if (showLens) activity.getQuickBackLenses() else emptyList(),
            availableLenses = if (showLens) activity.getAvailableBackQuickLenses() else emptyList(),
            selectedLensId = selectedLens,
            formatVisible = formatVisible,
            requestedFormat = requested,
            effectiveFormat = effective,
            rawAvailable = rawAvailable,
            exposure = if (!isVideo) exposureControl.snapshot() else null,
            popupOpen = activity.popupIsOpen(),
            isPreviewPaused = paused,
            pauseActionsVisible = savingDone,
        )
    }

    fun takePhoto() = activity.clickedTakePhoto(null)

    fun switchCamera() = activity.clickedSwitchCamera(null)

    fun toggleVideoMode() = activity.clickedSwitchVideo(null)

    fun openGallery() = activity.clickedGallery(null)

    fun openSettings() = activity.clickedSettings(null)

    fun togglePopup() = activity.clickedPopupSettings(null)

    fun closePopup() = activity.closePopup()

    fun cycleFlash() = preview.cycleFlash(true, true)

    fun selectLens(physicalId: String) {
        quickLensControl.selectLens(physicalId)
    }

    fun setLensIncluded(physicalId: String, included: Boolean) {
        quickLensControl.setLensIncluded(physicalId, included)
    }

    fun resetLenses() = quickLensControl.resetLensDefaults()

    fun selectFormat(format: CaptureFormat): Boolean = formatControl.selectFormat(format)

    /** Cycle JPG -> RAW -> JPG+RAW -> JPG for the top format button. */
    fun cycleFormat() {
        val rawAllowed = formatControl.isRawAvailable()
        val requested = formatControl.getRequestedFormat()
        val current = if (requested.savesRaw && !rawAllowed) CaptureFormat.JPG else requested
        val next = when (current) {
            CaptureFormat.JPG -> CaptureFormat.RAW
            CaptureFormat.RAW -> CaptureFormat.JPG_RAW
            CaptureFormat.JPG_RAW -> CaptureFormat.JPG
        }
        formatControl.selectFormat(next)
    }

    fun trashLastImage() = activity.clickedTrash(null)

    fun shareLastImage() = activity.clickedShare(null)

    fun updateThumbnailAnimationTarget(windowX: Float, windowY: Float, size: Float) {
        activity.updateModernThumbnailAnimationTarget(windowX, windowY, size)
    }

    fun selectShutter(ns: Long) {
        exposureControl.selectShutterSpeed(ns)
    }

    fun selectIso(iso: Int) {
        exposureControl.selectIso(iso)
    }

    fun toggleShutterAuto() = exposureControl.toggleShutterAuto()

    fun toggleIsoAuto() = exposureControl.toggleIsoAuto()

    private fun flashLabel(context: Context, value: String?): String = when (value) {
        "flash_auto", "flash_frontscreen_auto" -> context.getString(R.string.ocui_modern_flash_auto)
        "flash_on", "flash_frontscreen_on" -> context.getString(R.string.ocui_modern_flash_on)
        "flash_torch", "flash_frontscreen_torch" -> context.getString(R.string.ocui_modern_flash_torch)
        "flash_red_eye" -> context.getString(R.string.ocui_modern_flash_red_eye)
        else -> context.getString(R.string.ocui_modern_flash_off)
    }

    private fun flashIcon(value: String?): Int = when (value) {
        "flash_auto", "flash_frontscreen_auto", "flash_red_eye" -> R.drawable.flash_auto
        "flash_on", "flash_frontscreen_on" -> R.drawable.flash_on
        "flash_torch", "flash_frontscreen_torch" -> R.drawable.baseline_highlight_white_48
        else -> R.drawable.flash_off
    }
}
