package com.example.opencameraui.ui.compose

import android.content.Context
import android.hardware.camera2.CameraExtensionCharacteristics
import android.preference.PreferenceManager
import com.example.opencameraui.capture.CaptureFormat
import com.example.opencameraui.lens.QuickLens
import com.example.opencameraui.ui.CaptureFormatControlView
import com.example.opencameraui.ui.ExposureUiSnapshot
import com.example.opencameraui.ui.QuickLensControlView
import com.example.opencameraui.ui.ShutterPriorityControlView
import net.sourceforge.opencamera.MainActivity
import net.sourceforge.opencamera.MyApplicationInterface
import net.sourceforge.opencamera.PreferenceKeys
import net.sourceforge.opencamera.R
import net.sourceforge.opencamera.preview.Preview

/** One photo mode choice shown in the Compose More sheet. */
data class PhotoModeOption(
    val prefValue: String,
    val label: String,
    val description: String,
    val selected: Boolean,
)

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
    val photoModes: List<PhotoModeOption> = emptyList(),
    val timerEntries: List<String> = emptyList(),
    val timerIndex: Int = 0,
    val repeatEntries: List<String> = emptyList(),
    val repeatIndex: Int = 0,
    val focusEntries: List<String> = emptyList(),
    val focusIndex: Int = 0,
    val nrModeEntries: List<String> = emptyList(),
    val nrModeIndex: Int = 0,
    val gridEntries: List<String> = emptyList(),
    val gridIndex: Int = 0,
    val supportsAutoStabilise: Boolean = false,
    val autoStabilise: Boolean = false,
    val hudShowTime: Boolean = false,
    val hudShowFreeMemory: Boolean = false,
    val hudShowBattery: Boolean = false,
    val hudCameraId: String? = null,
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
    private val timerEntries = activity.resources.getStringArray(R.array.preference_timer_entries).toList()
    private val timerValues = activity.resources.getStringArray(R.array.preference_timer_values).toList()
    private val repeatEntries = activity.resources.getStringArray(R.array.preference_burst_mode_entries).toList()
    private val repeatValues = activity.resources.getStringArray(R.array.preference_burst_mode_values).toList()
    private val gridEntries = activity.resources.getStringArray(R.array.preference_grid_entries).toList()
    private val gridValues = activity.resources.getStringArray(R.array.preference_grid_values).toList()
    private val allFocusValues = activity.resources.getStringArray(R.array.focus_mode_values).toList()
    private val allFocusEntries = activity.resources.getStringArray(R.array.focus_mode_entries).toList()
    private val nrModeEntries = activity.resources.getStringArray(R.array.preference_nr_mode_entries).toList()
    private val nrModeValues = activity.resources.getStringArray(R.array.preference_nr_mode_values).toList()

    private data class PhotoModeDef(
        val mode: MyApplicationInterface.PhotoMode,
        val prefValue: String,
        val labelRes: Int,
        val descriptionRes: Int,
    )

    private val photoModeDefs = listOf(
        PhotoModeDef(MyApplicationInterface.PhotoMode.Standard, "preference_photo_mode_std", R.string.photo_mode_standard_full, R.string.photo_mode_desc_standard),
        PhotoModeDef(MyApplicationInterface.PhotoMode.NoiseReduction, "preference_photo_mode_noise_reduction", R.string.photo_mode_noise_reduction_full, R.string.photo_mode_desc_noise_reduction),
        PhotoModeDef(MyApplicationInterface.PhotoMode.DRO, "preference_photo_mode_dro", R.string.photo_mode_dro, R.string.photo_mode_desc_dro),
        PhotoModeDef(MyApplicationInterface.PhotoMode.HDR, "preference_photo_mode_hdr", R.string.photo_mode_hdr, R.string.photo_mode_desc_hdr),
        PhotoModeDef(MyApplicationInterface.PhotoMode.Panorama, "preference_photo_mode_panorama", R.string.photo_mode_panorama_full, R.string.photo_mode_desc_panorama),
        PhotoModeDef(MyApplicationInterface.PhotoMode.FastBurst, "preference_photo_mode_fast_burst", R.string.photo_mode_fast_burst_full, R.string.photo_mode_desc_fast_burst),
        PhotoModeDef(MyApplicationInterface.PhotoMode.ExpoBracketing, "preference_photo_mode_expo_bracketing", R.string.photo_mode_expo_bracketing_full, R.string.photo_mode_desc_expo_bracketing),
        PhotoModeDef(MyApplicationInterface.PhotoMode.FocusBracketing, "preference_photo_mode_focus_bracketing", R.string.photo_mode_focus_bracketing_full, R.string.photo_mode_desc_focus_bracketing),
        PhotoModeDef(MyApplicationInterface.PhotoMode.X_Auto, "preference_photo_mode_x_auto", R.string.photo_mode_x_auto_full, R.string.photo_mode_desc_x_auto),
        PhotoModeDef(MyApplicationInterface.PhotoMode.X_HDR, "preference_photo_mode_x_hdr", R.string.photo_mode_x_hdr_full, R.string.photo_mode_desc_x_hdr),
        PhotoModeDef(MyApplicationInterface.PhotoMode.X_Night, "preference_photo_mode_x_night", R.string.photo_mode_x_night_full, R.string.photo_mode_desc_x_night),
        PhotoModeDef(MyApplicationInterface.PhotoMode.X_Bokeh, "preference_photo_mode_x_bokeh", R.string.photo_mode_x_bokeh_full, R.string.photo_mode_desc_x_bokeh),
        PhotoModeDef(MyApplicationInterface.PhotoMode.X_Beauty, "preference_photo_mode_x_beauty", R.string.photo_mode_x_beauty_full, R.string.photo_mode_desc_x_beauty),
    )

    private fun focusOptions(
        isVideo: Boolean,
        photoMode: MyApplicationInterface.PhotoMode,
    ): Pair<List<String>, List<String>> {
        if (!isVideo && photoMode == MyApplicationInterface.PhotoMode.FocusBracketing) {
            return emptyList<String>() to emptyList()
        }
        val supported = preview.getSupportedFocusValues() ?: return emptyList<String>() to emptyList()
        val labels = mutableListOf<String>()
        val values = mutableListOf<String>()
        for (value in supported) {
            if (isVideo && value == "focus_mode_continuous_picture") continue
            if (!isVideo && value == "focus_mode_continuous_video") continue
            val index = allFocusValues.indexOf(value)
            values.add(value)
            labels.add(if (index >= 0) allFocusEntries[index] else value)
        }
        return labels to values
    }

    private fun photoModeSupported(def: PhotoModeDef): Boolean = when (def.mode) {
        MyApplicationInterface.PhotoMode.Standard -> true
        MyApplicationInterface.PhotoMode.NoiseReduction -> activity.supportsNoiseReduction()
        MyApplicationInterface.PhotoMode.DRO -> activity.supportsDRO()
        MyApplicationInterface.PhotoMode.HDR -> activity.supportsHDR()
        MyApplicationInterface.PhotoMode.Panorama -> activity.supportsPanorama()
        MyApplicationInterface.PhotoMode.FastBurst -> activity.supportsFastBurst()
        MyApplicationInterface.PhotoMode.ExpoBracketing -> activity.supportsExpoBracketing()
        MyApplicationInterface.PhotoMode.FocusBracketing -> activity.supportsFocusBracketing()
        MyApplicationInterface.PhotoMode.X_Auto -> activity.supportsCameraExtension(CameraExtensionCharacteristics.EXTENSION_AUTOMATIC)
        MyApplicationInterface.PhotoMode.X_HDR -> activity.supportsCameraExtension(CameraExtensionCharacteristics.EXTENSION_HDR)
        MyApplicationInterface.PhotoMode.X_Night -> activity.supportsCameraExtension(CameraExtensionCharacteristics.EXTENSION_NIGHT)
        MyApplicationInterface.PhotoMode.X_Bokeh -> activity.supportsCameraExtension(CameraExtensionCharacteristics.EXTENSION_BOKEH)
        MyApplicationInterface.PhotoMode.X_Beauty -> activity.supportsCameraExtension(CameraExtensionCharacteristics.EXTENSION_BEAUTY)
    }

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
        val sharedPrefs = PreferenceManager.getDefaultSharedPreferences(activity)
        val currentPhotoMode = activity.getApplicationInterface().getPhotoMode()
        val photoModes = if (isVideo) emptyList() else photoModeDefs
            .filter { photoModeSupported(it) }
            .map {
                PhotoModeOption(
                    prefValue = it.prefValue,
                    label = context.getString(it.labelRes),
                    description = context.getString(it.descriptionRes),
                    selected = it.mode == currentPhotoMode,
                )
            }
        val timerPref = sharedPrefs.getString(PreferenceKeys.TimerPreferenceKey, "0") ?: "0"
        val timerIndex = timerValues.indexOf(timerPref).coerceAtLeast(0)
        val repeatPref = sharedPrefs.getString(PreferenceKeys.RepeatModePreferenceKey, "1") ?: "1"
        val repeatIndex = repeatValues.indexOf(repeatPref).coerceAtLeast(0)
        val focusLabels: List<String>
        val focusValues: List<String>
        focusOptions(isVideo, currentPhotoMode).let { (labels, values) ->
            focusLabels = labels
            focusValues = values
        }
        val focusIndex = focusValues.indexOf(preview.getCurrentFocusValue()).coerceAtLeast(0)
        val showNrMode = !isVideo && currentPhotoMode == MyApplicationInterface.PhotoMode.NoiseReduction
        val nrModeIndex = nrModeValues.indexOf(activity.getApplicationInterface().getNRMode()).coerceAtLeast(0)
        val gridPref = sharedPrefs.getString(PreferenceKeys.ShowGridPreferenceKey, "preference_grid_none")
            ?: "preference_grid_none"
        val gridIndex = gridValues.indexOf(gridPref).coerceAtLeast(0)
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
            photoModes = photoModes,
            timerEntries = timerEntries,
            timerIndex = timerIndex,
            repeatEntries = repeatEntries,
            repeatIndex = repeatIndex,
            focusEntries = focusLabels,
            focusIndex = focusIndex,
            nrModeEntries = if (showNrMode) nrModeEntries else emptyList(),
            nrModeIndex = nrModeIndex,
            gridEntries = gridEntries,
            gridIndex = gridIndex,
            supportsAutoStabilise = activity.supportsAutoStabilise(),
            autoStabilise = sharedPrefs.getBoolean(PreferenceKeys.AutoStabilisePreferenceKey, false),
            hudShowTime = sharedPrefs.getBoolean(PreferenceKeys.ShowTimePreferenceKey, true),
            hudShowFreeMemory = sharedPrefs.getBoolean(PreferenceKeys.ShowFreeMemoryPreferenceKey, true),
            hudShowBattery = sharedPrefs.getBoolean(PreferenceKeys.ShowBatteryPreferenceKey, true),
            hudCameraId = if (
                cameraReady && activity.isMultiCam() &&
                sharedPrefs.getBoolean(PreferenceKeys.ShowCameraIDPreferenceKey, true)
            ) {
                context.getString(R.string.camera_id) + ":" + preview.getCameraId()
            } else {
                null
            },
        )
    }

    fun takePhoto() = activity.clickedTakePhoto(null)

    fun switchCamera() = activity.clickedSwitchCamera(null)

    fun toggleVideoMode() = activity.clickedSwitchVideo(null)

    fun openGallery() = activity.clickedGallery(null)

    fun openSettings() = activity.clickedSettings(null)

    /** Opens a single legacy preference sub-screen hosted by [PreferenceSubHostFragment]. */
    fun openSettingsSubScreen(fragmentClassName: String) = activity.openSettingsSubScreen(fragmentClassName)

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

    // ----- Compose More sheet actions -----------------------------------------------------

    fun setPhotoMode(prefValue: String) {
        val def = photoModeDefs.firstOrNull { it.prefValue == prefValue } ?: return
        activity.setPhotoModeForCompose(def.mode)
    }

    fun stepTimer(delta: Int) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        val current = timerValues.indexOf(prefs.getString(PreferenceKeys.TimerPreferenceKey, "0") ?: "0")
            .coerceAtLeast(0)
        val next = (current + delta).coerceIn(0, timerValues.lastIndex)
        prefs.edit().putString(PreferenceKeys.TimerPreferenceKey, timerValues[next]).apply()
    }

    fun stepRepeat(delta: Int) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        val current = repeatValues.indexOf(
            prefs.getString(PreferenceKeys.RepeatModePreferenceKey, "1") ?: "1",
        ).coerceAtLeast(0)
        val next = (current + delta).coerceIn(0, repeatValues.lastIndex)
        prefs.edit().putString(PreferenceKeys.RepeatModePreferenceKey, repeatValues[next]).apply()
    }

    fun stepFocus(delta: Int) {
        val values = focusOptions(
            preview.isVideo(),
            activity.getApplicationInterface().getPhotoMode(),
        ).second
        if (values.isEmpty()) return
        val current = values.indexOf(preview.getCurrentFocusValue()).coerceAtLeast(0)
        val next = (current + delta).coerceIn(0, values.lastIndex)
        if (next != current) {
            preview.updateFocus(values[next], false, true)
        }
    }

    fun stepNrMode(delta: Int) {
        val app = activity.getApplicationInterface()
        val current = nrModeValues.indexOf(app.getNRMode()).coerceAtLeast(0)
        val next = (current + delta).coerceIn(0, nrModeValues.lastIndex)
        if (next == current) return
        app.setNRMode(nrModeValues[next])
        preview.setupBurstMode()
    }

    fun stepGrid(delta: Int) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        val current = gridValues.indexOf(
            prefs.getString(PreferenceKeys.ShowGridPreferenceKey, "preference_grid_none")
                ?: "preference_grid_none",
        ).coerceAtLeast(0)
        val next = (current + delta).coerceIn(0, gridValues.lastIndex)
        prefs.edit().putString(PreferenceKeys.ShowGridPreferenceKey, gridValues[next]).apply()
        activity.getApplicationInterface().getDrawPreview().updateSettings()
    }

    fun setAutoStabilise(enabled: Boolean) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        prefs.edit().putBoolean(PreferenceKeys.AutoStabilisePreferenceKey, enabled).apply()
        activity.getApplicationInterface().getDrawPreview().updateSettings()
    }

    fun toggleAutoStabilise() {
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        setAutoStabilise(!prefs.getBoolean(PreferenceKeys.AutoStabilisePreferenceKey, false))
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
