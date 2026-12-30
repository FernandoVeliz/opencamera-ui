package com.example.opencameraui.ui.compose

import android.content.Context
import android.content.SharedPreferences
import android.hardware.camera2.CameraExtensionCharacteristics
import android.os.Handler
import android.os.Looper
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
import net.sourceforge.opencamera.cameracontroller.CameraController
import net.sourceforge.opencamera.preview.Preview

/** One photo mode choice shown in the Compose More sheet. */
data class PhotoModeOption(
    val prefValue: String,
    val shortLabel: String,
    val label: String,
    val description: String,
    val selected: Boolean,
)

/** One single-choice camera processing setting shown on the Compose-native Processing screen. */
data class ProcessingChoice(
    val key: String,
    val title: String,
    val entries: List<String>,
    val values: List<String>,
    val selectedValue: String,
)

/** One single-choice UI preference shown on the Compose-native On-screen GUI settings screen. */
data class SettingsChoice(
    val key: String,
    val title: String,
    val entries: List<String>,
    val values: List<String>,
    val selectedValue: String,
)

/** One on/off UI preference shown on the Compose-native On-screen GUI settings screen. */
data class SettingsToggle(
    val key: String,
    val title: String,
    val summary: String,
    val checked: Boolean,
    val enabled: Boolean = true,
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
    val resolutionEntries: List<String> = emptyList(),
    val resolutionIndex: Int = 0,
    val whiteBalanceEntries: List<String> = emptyList(),
    val whiteBalanceIndex: Int = 0,
    val processingChoices: List<ProcessingChoice> = emptyList(),
    val guiChoices: List<SettingsChoice> = emptyList(),
    val guiToggles: List<SettingsToggle> = emptyList(),
    val previewChoices: List<SettingsChoice> = emptyList(),
    val previewToggles: List<SettingsToggle> = emptyList(),
    val ghostImageAlpha: Int = 50,
    val locationToggles: List<SettingsToggle> = emptyList(),
    val cameraApiChoice: SettingsChoice? = null,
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
    private val uiPlacementEntries = activity.resources.getStringArray(R.array.preference_ui_placement_entries).toList()
    private val uiPlacementValues = activity.resources.getStringArray(R.array.preference_ui_placement_values).toList()
    private val immersiveEntries = activity.resources.getStringArray(R.array.preference_immersive_mode_entries).toList()
    private val immersiveValues = activity.resources.getStringArray(R.array.preference_immersive_mode_values).toList()

    // Resolution stepper: keep the last known size list so the row does not disappear while the
    // camera controller is briefly null during reconfiguration. The delayed settings update
    // debounces rapid stepper taps, mirroring the legacy PopupView resolution stepper.
    private var cachedResolutionSizes: List<CameraController.Size> = emptyList()
    private val resolutionHandler = Handler(Looper.getMainLooper())
    private val resolutionApplyRunnable = Runnable {
        if (!activity.isFinishing && !activity.isDestroyed) {
            activity.updateForSettings(true, "", true, false)
        }
    }

    private fun resolutionKey(): String = PreferenceKeys.getResolutionPreferenceKey(
        preview.getCameraId(),
        activity.getApplicationInterface().getCameraIdSPhysicalPref(),
    )

    private fun resolutionSizes(): List<CameraController.Size> {
        val sizes = if (preview.getCameraController() != null) {
            preview.getSupportedPictureSizes(true)
        } else {
            null
        }
        if (!sizes.isNullOrEmpty()) {
            // Legacy PopupView lists resolutions low to high.
            cachedResolutionSizes = sizes.toMutableList().apply { reverse() }
        }
        return cachedResolutionSizes
    }

    private fun parseResolution(value: String?): Pair<Int, Int>? {
        val parts = value?.trim()?.split(" ") ?: return null
        if (parts.size != 2) return null
        val width = parts[0].toIntOrNull() ?: return null
        val height = parts[1].toIntOrNull() ?: return null
        return width to height
    }

    // Processing screen (Compose-native Processing category). Keep the last non-empty option
    // lists so the choices stay visible while the camera briefly reconfigures after a change.
    private var cachedAntiBanding: List<String>? = null
    private var cachedEdgeModes: List<String>? = null
    private var cachedNoiseReductionModes: List<String>? = null

    private fun processingChoice(
        sharedPrefs: SharedPreferences,
        key: String,
        titleRes: Int,
        defaultValue: String,
        supported: List<String>?,
        labelFor: (String) -> String,
    ): ProcessingChoice? {
        val current = sharedPrefs.getString(key, defaultValue) ?: defaultValue
        val cameraOpen = preview.getCameraController() != null
        val values: List<String>
        val entries: List<String>
        if (!supported.isNullOrEmpty()) {
            values = supported
            entries = supported.map(labelFor)
        } else {
            // Mirrors PreferenceSubProcessing: hide an unsupported option list unless the camera is
            // closed and a non-default value is already saved (so the user can restore the default).
            if (cameraOpen || current == defaultValue) return null
            values = listOf(current)
            entries = listOf(labelFor(current))
        }
        return ProcessingChoice(
            key = key,
            title = activity.getString(titleRes),
            entries = entries,
            values = values,
            selectedValue = current,
        )
    }

    /** White-balance entries + raw values, matching the legacy PopupView white-balance list. */
    private fun whiteBalanceOptions(): Pair<List<String>, List<String>> {
        if (preview.getCameraController() == null) return emptyList<String>() to emptyList()
        if (activity.getApplicationInterface().isCameraExtensionPref()) return emptyList<String>() to emptyList()
        val values = preview.getSupportedWhiteBalances() ?: return emptyList<String>() to emptyList()
        if (values.isEmpty()) return emptyList<String>() to emptyList()
        val mainUI = activity.getMainUI()
        val labels = values.map { mainUI.getEntryForWhiteBalance(it) }
        return labels to values
    }

    private data class PhotoModeDef(
        val mode: MyApplicationInterface.PhotoMode,
        val prefValue: String,
        val shortLabelRes: Int,
        val labelRes: Int,
        val descriptionRes: Int,
    )

    private val photoModeDefs = listOf(
        PhotoModeDef(MyApplicationInterface.PhotoMode.Standard, "preference_photo_mode_std", R.string.photo_mode_standard, R.string.photo_mode_standard_full, R.string.photo_mode_desc_standard),
        PhotoModeDef(MyApplicationInterface.PhotoMode.NoiseReduction, "preference_photo_mode_noise_reduction", R.string.photo_mode_noise_reduction, R.string.photo_mode_noise_reduction_full, R.string.photo_mode_desc_noise_reduction),
        PhotoModeDef(MyApplicationInterface.PhotoMode.DRO, "preference_photo_mode_dro", R.string.photo_mode_dro, R.string.photo_mode_dro, R.string.photo_mode_desc_dro),
        PhotoModeDef(MyApplicationInterface.PhotoMode.HDR, "preference_photo_mode_hdr", R.string.photo_mode_hdr, R.string.photo_mode_hdr, R.string.photo_mode_desc_hdr),
        PhotoModeDef(MyApplicationInterface.PhotoMode.Panorama, "preference_photo_mode_panorama", R.string.photo_mode_panorama, R.string.photo_mode_panorama_full, R.string.photo_mode_desc_panorama),
        PhotoModeDef(MyApplicationInterface.PhotoMode.FastBurst, "preference_photo_mode_fast_burst", R.string.photo_mode_fast_burst, R.string.photo_mode_fast_burst_full, R.string.photo_mode_desc_fast_burst),
        PhotoModeDef(MyApplicationInterface.PhotoMode.ExpoBracketing, "preference_photo_mode_expo_bracketing", R.string.photo_mode_expo_bracketing, R.string.photo_mode_expo_bracketing_full, R.string.photo_mode_desc_expo_bracketing),
        PhotoModeDef(MyApplicationInterface.PhotoMode.FocusBracketing, "preference_photo_mode_focus_bracketing", R.string.photo_mode_focus_bracketing, R.string.photo_mode_focus_bracketing_full, R.string.photo_mode_desc_focus_bracketing),
        PhotoModeDef(MyApplicationInterface.PhotoMode.X_Auto, "preference_photo_mode_x_auto", R.string.photo_mode_x_auto, R.string.photo_mode_x_auto_full, R.string.photo_mode_desc_x_auto),
        PhotoModeDef(MyApplicationInterface.PhotoMode.X_HDR, "preference_photo_mode_x_hdr", R.string.photo_mode_x_hdr, R.string.photo_mode_x_hdr_full, R.string.photo_mode_desc_x_hdr),
        PhotoModeDef(MyApplicationInterface.PhotoMode.X_Night, "preference_photo_mode_x_night", R.string.photo_mode_x_night, R.string.photo_mode_x_night_full, R.string.photo_mode_desc_x_night),
        PhotoModeDef(MyApplicationInterface.PhotoMode.X_Bokeh, "preference_photo_mode_x_bokeh", R.string.photo_mode_x_bokeh, R.string.photo_mode_x_bokeh_full, R.string.photo_mode_desc_x_bokeh),
        PhotoModeDef(MyApplicationInterface.PhotoMode.X_Beauty, "preference_photo_mode_x_beauty", R.string.photo_mode_x_beauty, R.string.photo_mode_x_beauty_full, R.string.photo_mode_desc_x_beauty),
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
                    shortLabel = context.getString(it.shortLabelRes),
                    label = context.getString(it.labelRes),
                    description = context.getString(it.descriptionRes),
                    selected = it.mode == currentPhotoMode,
                )
            }
        val showResolution = !isVideo && currentPhotoMode != MyApplicationInterface.PhotoMode.Panorama
        val resolutionList = if (showResolution) resolutionSizes() else emptyList()
        val resolutionLabels = resolutionList.map {
            "${it.width} x ${it.height} (${Preview.getMPString(it.width, it.height)})"
        }
        val savedResolution = parseResolution(sharedPrefs.getString(resolutionKey(), null))
        val currentPicture = preview.getCurrentPictureSize()
        var resolutionIndex = resolutionList.indexOfFirst { size ->
            savedResolution != null &&
                size.width == savedResolution.first && size.height == savedResolution.second
        }
        if (resolutionIndex < 0) {
            resolutionIndex = resolutionList.indexOfFirst { size ->
                currentPicture != null &&
                    size.width == currentPicture.width && size.height == currentPicture.height
            }
        }
        resolutionIndex = resolutionIndex.coerceAtLeast(0)
        val whiteBalanceLabels: List<String>
        val whiteBalanceValues: List<String>
        whiteBalanceOptions().let { (labels, values) ->
            whiteBalanceLabels = labels
            whiteBalanceValues = values
        }
        val whiteBalancePref = sharedPrefs.getString(
            PreferenceKeys.WhiteBalancePreferenceKey,
            CameraController.WHITE_BALANCE_DEFAULT,
        ) ?: CameraController.WHITE_BALANCE_DEFAULT
        val whiteBalanceIndex = whiteBalanceValues.indexOf(whiteBalancePref).coerceAtLeast(0)
        if (cameraReady) {
            preview.getSupportedAntiBanding()?.takeIf { it.isNotEmpty() }?.let { cachedAntiBanding = it.toList() }
            preview.getSupportedEdgeModes()?.takeIf { it.isNotEmpty() }?.let { cachedEdgeModes = it.toList() }
            preview.getSupportedNoiseReductionModes()?.takeIf { it.isNotEmpty() }?.let { cachedNoiseReductionModes = it.toList() }
        }
        val mainUI = activity.getMainUI()
        val processingChoices = listOfNotNull(
            processingChoice(
                sharedPrefs, PreferenceKeys.AntiBandingPreferenceKey, R.string.preference_antibanding,
                CameraController.ANTIBANDING_DEFAULT, cachedAntiBanding,
            ) { mainUI.getEntryForAntiBanding(it) },
            processingChoice(
                sharedPrefs, PreferenceKeys.EdgeModePreferenceKey, R.string.preference_edge_mode,
                CameraController.EDGE_MODE_DEFAULT, cachedEdgeModes,
            ) { mainUI.getEntryForNoiseReductionMode(it) },
            processingChoice(
                sharedPrefs, PreferenceKeys.CameraNoiseReductionModePreferenceKey, R.string.preference_noise_reduction_mode,
                CameraController.NOISE_REDUCTION_MODE_DEFAULT, cachedNoiseReductionModes,
            ) { mainUI.getEntryForNoiseReductionMode(it) },
        )
        // Compose-native On-screen GUI category: lists in PreferenceSubGUI order with the same
        // capability gating.
        val guiChoices = listOf(
            SettingsChoice(
                key = PreferenceKeys.UIPlacementPreferenceKey,
                title = context.getString(R.string.preference_ui_placement),
                entries = uiPlacementEntries,
                values = uiPlacementValues,
                selectedValue = sharedPrefs.getString(PreferenceKeys.UIPlacementPreferenceKey, "ui_top") ?: "ui_top",
            ),
            SettingsChoice(
                key = PreferenceKeys.ImmersiveModePreferenceKey,
                title = context.getString(R.string.preference_immersive_mode),
                entries = immersiveEntries,
                values = immersiveValues,
                selectedValue = sharedPrefs.getString(PreferenceKeys.ImmersiveModePreferenceKey, "immersive_mode_off") ?: "immersive_mode_off",
            ),
        )
        fun guiToggle(key: String, titleRes: Int, summaryRes: Int, defaultValue: Boolean): SettingsToggle =
            SettingsToggle(
                key = key,
                title = context.getString(titleRes),
                summary = context.getString(summaryRes),
                checked = sharedPrefs.getBoolean(key, defaultValue),
            )
        val guiToggles = ArrayList<SettingsToggle>()
        val showFaceDetectionToggle = preview.supportsFaceDetection() ||
            (!cameraReady && sharedPrefs.getBoolean(PreferenceKeys.ShowFaceDetectionPreferenceKey, false))
        if (showFaceDetectionToggle) {
            guiToggles.add(guiToggle(PreferenceKeys.ShowFaceDetectionPreferenceKey, R.string.preference_show_face_detection, R.string.preference_show_face_detection_summary, false))
        }
        if (preview.supportsFlash()) {
            guiToggles.add(guiToggle(PreferenceKeys.ShowCycleFlashPreferenceKey, R.string.preference_show_cycle_flash, R.string.preference_show_cycle_flash_summary, false))
        }
        if (activity.supportsPreviewBitmaps()) {
            guiToggles.add(guiToggle(PreferenceKeys.ShowFocusPeakingPreferenceKey, R.string.preference_show_focus_peaking, R.string.preference_show_focus_peaking_summary, false))
        }
        if (activity.supportsAutoStabilise()) {
            guiToggles.add(guiToggle(PreferenceKeys.ShowAutoLevelPreferenceKey, R.string.preference_show_auto_level, R.string.preference_show_auto_level_summary, false))
        }
        guiToggles.add(guiToggle(PreferenceKeys.ShowStampPreferenceKey, R.string.preference_show_stamp, R.string.preference_show_stamp_summary, false))
        guiToggles.add(guiToggle(PreferenceKeys.ShowTextStampPreferenceKey, R.string.preference_show_textstamp, R.string.preference_show_textstamp_summary, false))
        guiToggles.add(guiToggle(PreferenceKeys.ShowStoreLocationPreferenceKey, R.string.preference_show_store_location, R.string.preference_show_store_location_summary, false))
        if (preview.supportsRaw()) {
            guiToggles.add(guiToggle(PreferenceKeys.ShowCycleRawPreferenceKey, R.string.preference_show_cycle_raw, R.string.preference_show_cycle_raw_summary, false))
        }
        if (preview.supportsWhiteBalanceLock()) {
            guiToggles.add(guiToggle(PreferenceKeys.ShowWhiteBalanceLockPreferenceKey, R.string.preference_show_white_balance_lock, R.string.preference_show_white_balance_lock_summary, false))
        }
        if (preview.supportsExposureLock()) {
            guiToggles.add(guiToggle(PreferenceKeys.ShowExposureLockPreferenceKey, R.string.preference_show_exposure_lock, R.string.preference_show_exposure_lock_summary, true))
        }
        guiToggles.add(guiToggle(PreferenceKeys.ShowCycleLockOrientationPreferenceKey, R.string.preference_show_cycle_lock_orientation, R.string.preference_show_cycle_lock_orientation_summary, false))
        if (activity.supportsPreShots()) {
            guiToggles.add(guiToggle(PreferenceKeys.ShowPreviewShotsPreferenceKey, R.string.preference_show_preview_shots, R.string.preference_show_preview_shots_summary, false))
        }
        guiToggles.add(guiToggle(PreferenceKeys.ShowZoomSliderControlsPreferenceKey, R.string.preference_show_zoom_slider_controls, R.string.preference_show_zoom_slider_controls_summary, true))
        guiToggles.add(guiToggle(PreferenceKeys.ShowTakePhotoPreferenceKey, R.string.preference_show_take_photo, R.string.preference_show_take_photo_summary, true))
        guiToggles.add(guiToggle(PreferenceKeys.ShowToastsPreferenceKey, R.string.preference_show_toasts, R.string.preference_show_toasts_summary, true))
        guiToggles.add(guiToggle(PreferenceKeys.ShowWhatsNewPreferenceKey, R.string.preference_show_whats_new, R.string.preference_show_whats_new_summary, true))
        if (activity.isMultiCam() || preview.hasPhysicalCameras()) {
            guiToggles.add(guiToggle(PreferenceKeys.MultiCamButtonPreferenceKey, R.string.preference_multi_cam_button, R.string.preference_multi_cam_button_summary, true))
        }
        guiToggles.add(guiToggle(PreferenceKeys.KeepDisplayOnPreferenceKey, R.string.preference_keep_display_on, R.string.preference_keep_display_on_summary, true))
        guiToggles.add(guiToggle(PreferenceKeys.MaxBrightnessPreferenceKey, R.string.preference_max_brightness, R.string.preference_max_brightness_summary, false))
        // Compose-native Camera preview settings category.
        fun previewChoice(key: String, titleRes: Int, entriesRes: Int, valuesRes: Int, default: String): SettingsChoice =
            SettingsChoice(
                key = key,
                title = context.getString(titleRes),
                entries = activity.resources.getStringArray(entriesRes).toList(),
                values = activity.resources.getStringArray(valuesRes).toList(),
                selectedValue = sharedPrefs.getString(key, default) ?: default,
            )
        fun previewToggle(key: String, titleRes: Int, summaryRes: Int, defaultValue: Boolean): SettingsToggle =
            SettingsToggle(
                key = key,
                title = context.getString(titleRes),
                summary = context.getString(summaryRes),
                checked = sharedPrefs.getBoolean(key, defaultValue),
            )
        val useCamera2 = preview.usingCamera2API()
        val previewBitmaps = activity.supportsPreviewBitmaps()
        val previewChoices = ArrayList<SettingsChoice>()
        previewChoices.add(previewChoice(PreferenceKeys.PreviewSizePreferenceKey, R.string.preference_preview_size, R.array.preference_preview_size_entries, R.array.preference_preview_size_values, "preference_preview_size_wysiwyg"))
        previewChoices.add(previewChoice(PreferenceKeys.GhostImagePreferenceKey, R.string.preference_ghost_image, R.array.preference_ghost_image_entries, R.array.preference_ghost_image_values, "preference_ghost_image_off"))
        if (useCamera2) {
            previewChoices.add(previewChoice(PreferenceKeys.FocusAssistPreferenceKey, R.string.preference_focus_assist, R.array.preference_focus_assist_entries, R.array.preference_focus_assist_values, "0"))
        }
        previewChoices.add(previewChoice(PreferenceKeys.ShowAngleHighlightColorPreferenceKey, R.string.preference_angle_highlight_color, R.array.preference_angle_highlight_color_entries, R.array.preference_angle_highlight_color_values, "#14e715"))
        if (previewBitmaps) {
            previewChoices.add(previewChoice(PreferenceKeys.HistogramPreferenceKey, R.string.preference_histogram, R.array.preference_histogram_entries, R.array.preference_histogram_values, "preference_histogram_off"))
            previewChoices.add(previewChoice(PreferenceKeys.ZebraStripesPreferenceKey, R.string.preference_zebra_stripes, R.array.preference_zebra_stripes_entries, R.array.preference_zebra_stripes_values, "0"))
            previewChoices.add(previewChoice(PreferenceKeys.ZebraStripesForegroundColorPreferenceKey, R.string.preference_zebra_stripes_foreground_color, R.array.preference_zebra_stripes_foreground_color_entries, R.array.preference_zebra_stripes_foreground_color_values, "#ff000000"))
            previewChoices.add(previewChoice(PreferenceKeys.ZebraStripesBackgroundColorPreferenceKey, R.string.preference_zebra_stripes_background_color, R.array.preference_zebra_stripes_background_color_entries, R.array.preference_zebra_stripes_background_color_values, "#ffffffff"))
            previewChoices.add(previewChoice(PreferenceKeys.FocusPeakingPreferenceKey, R.string.preference_focus_peaking, R.array.preference_focus_peaking_entries, R.array.preference_focus_peaking_values, "preference_focus_peaking_off"))
            previewChoices.add(previewChoice(PreferenceKeys.FocusPeakingColorPreferenceKey, R.string.preference_focus_peaking_color, R.array.preference_angle_highlight_color_entries, R.array.preference_angle_highlight_color_values, "#ffffff"))
        }
        previewChoices.add(SettingsChoice(PreferenceKeys.ShowGridPreferenceKey, context.getString(R.string.preference_grid), gridEntries, gridValues, sharedPrefs.getString(PreferenceKeys.ShowGridPreferenceKey, "preference_grid_none") ?: "preference_grid_none"))
        previewChoices.add(previewChoice(PreferenceKeys.ShowCropGuidePreferenceKey, R.string.preference_crop_guide, R.array.preference_crop_guide_entries, R.array.preference_crop_guide_values, "crop_guide_none"))
        previewChoices.add(previewChoice(PreferenceKeys.RotatePreviewPreferenceKey, R.string.preference_rotate_preview, R.array.preference_rotate_preview_entries, R.array.preference_rotate_preview_values, "0"))
        val previewToggles = ArrayList<SettingsToggle>()
        previewToggles.add(previewToggle(PreferenceKeys.ShowZoomPreferenceKey, R.string.preference_show_zoom, R.string.preference_show_zoom_summary, true))
        previewToggles.add(previewToggle(PreferenceKeys.ShowAnglePreferenceKey, R.string.preference_show_angle, R.string.preference_show_angle_summary, false))
        previewToggles.add(previewToggle(PreferenceKeys.ShowAngleLinePreferenceKey, R.string.preference_show_angle_line, R.string.preference_show_angle_line_summary, false))
        previewToggles.add(previewToggle(PreferenceKeys.ShowPitchLinesPreferenceKey, R.string.preference_show_pitch_lines, R.string.preference_show_pitch_lines_summary, false))
        previewToggles.add(previewToggle(PreferenceKeys.ShowGeoDirectionPreferenceKey, R.string.preference_show_geo_direction, R.string.preference_show_geo_direction_summary, false))
        previewToggles.add(previewToggle(PreferenceKeys.ShowGeoDirectionLinesPreferenceKey, R.string.preference_show_geo_direction_lines, R.string.preference_show_geo_direction_lines_summary, false))
        previewToggles.add(previewToggle(PreferenceKeys.ShowBatteryPreferenceKey, R.string.preference_show_battery, R.string.preference_show_battery_summary, true))
        previewToggles.add(previewToggle(PreferenceKeys.ShowTimePreferenceKey, R.string.preference_show_time, R.string.preference_show_time_summary, true))
        if (activity.isMultiCam()) {
            previewToggles.add(previewToggle(PreferenceKeys.ShowCameraIDPreferenceKey, R.string.preference_show_camera_id, R.string.preference_show_camera_id_summary, true))
        }
        previewToggles.add(previewToggle(PreferenceKeys.ShowFreeMemoryPreferenceKey, R.string.preference_free_memory, R.string.preference_free_memory_summary, true))
        if (useCamera2) {
            previewToggles.add(previewToggle(PreferenceKeys.ShowISOPreferenceKey, R.string.preference_show_iso, R.string.preference_show_iso_summary, true))
        }
        previewToggles.add(previewToggle(PreferenceKeys.ShowVideoMaxAmpPreferenceKey, R.string.preference_show_video_max_amp, R.string.preference_show_video_max_amp_summary, false))
        previewToggles.add(previewToggle(PreferenceKeys.ThumbnailAnimationPreferenceKey, R.string.preference_thumbnail_animation, R.string.preference_thumbnail_animation_summary, true))
        previewToggles.add(previewToggle(PreferenceKeys.TakePhotoBorderPreferenceKey, R.string.preference_take_photo_border, R.string.preference_take_photo_border_summary, true))
        val ghostImageAlpha = (sharedPrefs.getString(PreferenceKeys.GhostImageAlphaPreferenceKey, "50") ?: "50")
            .toIntOrNull()?.coerceIn(5, 80) ?: 50
        // Compose-native Location settings category.
        val locationEnabled = sharedPrefs.getBoolean(PreferenceKeys.LocationPreferenceKey, false)
        val locationToggles = listOf(
            SettingsToggle(
                PreferenceKeys.LocationPreferenceKey,
                context.getString(R.string.preference_location),
                context.getString(R.string.preference_location_summary),
                locationEnabled,
            ),
            SettingsToggle(
                PreferenceKeys.GPSDirectionPreferenceKey,
                context.getString(R.string.preference_gps_direction),
                context.getString(R.string.preference_gps_direction_summary),
                sharedPrefs.getBoolean(PreferenceKeys.GPSDirectionPreferenceKey, false),
            ),
            SettingsToggle(
                PreferenceKeys.AddYPRToComments,
                context.getString(R.string.preference_comment_ypr),
                context.getString(R.string.preference_comment_ypr_summary),
                sharedPrefs.getBoolean(PreferenceKeys.AddYPRToComments, false),
            ),
            SettingsToggle(
                PreferenceKeys.RequireLocationPreferenceKey,
                context.getString(R.string.preference_require_location),
                context.getString(R.string.preference_require_location_summary),
                sharedPrefs.getBoolean(PreferenceKeys.RequireLocationPreferenceKey, false),
                enabled = locationEnabled,
            ),
        )
        // Compose-native Misc category: Camera API choice (only when both APIs are supported).
        val cameraApiValues = ArrayList<String>()
        val cameraApiEntries = ArrayList<String>()
        cameraApiValues.add("preference_camera_api_old")
        cameraApiEntries.add(context.getString(R.string.preference_camera_api_old))
        if (activity.supportsCamera2()) {
            cameraApiValues.add("preference_camera_api_camera2")
            cameraApiEntries.add(context.getString(R.string.preference_camera_api_camera2))
        }
        val cameraApiChoice = if (cameraApiValues.size >= 2) {
            SettingsChoice(
                key = "preference_camera_api",
                title = context.getString(R.string.preference_camera_api),
                entries = cameraApiEntries,
                values = cameraApiValues,
                selectedValue = sharedPrefs.getString("preference_camera_api", PreferenceKeys.CameraAPIPreferenceDefault)
                    ?: PreferenceKeys.CameraAPIPreferenceDefault,
            )
        } else {
            null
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
            resolutionEntries = resolutionLabels,
            resolutionIndex = resolutionIndex,
            whiteBalanceEntries = whiteBalanceLabels,
            whiteBalanceIndex = whiteBalanceIndex,
            processingChoices = processingChoices,
            guiChoices = guiChoices,
            guiToggles = guiToggles,
            previewChoices = previewChoices,
            previewToggles = previewToggles,
            ghostImageAlpha = ghostImageAlpha,
            locationToggles = locationToggles,
            cameraApiChoice = cameraApiChoice,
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

    fun stepResolution(delta: Int) {
        val sizes = resolutionSizes()
        if (sizes.isEmpty()) return
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        val key = resolutionKey()
        val saved = parseResolution(prefs.getString(key, null))
        val current = preview.getCurrentPictureSize()
        var index = sizes.indexOfFirst { size ->
            saved != null && size.width == saved.first && size.height == saved.second
        }
        if (index < 0) {
            index = sizes.indexOfFirst { size ->
                current != null && size.width == current.width && size.height == current.height
            }
        }
        if (index < 0) index = 0
        val next = (index + delta).coerceIn(0, sizes.lastIndex)
        if (next == index) return
        val size = sizes[next]
        prefs.edit().putString(key, "${size.width} ${size.height}").apply()
        resolutionHandler.removeCallbacks(resolutionApplyRunnable)
        resolutionHandler.postDelayed(
            resolutionApplyRunnable,
            if (activity.getApplicationInterface().isCameraExtensionPref()) 800L else 400L,
        )
    }

    /** Apply one Processing setting choice (anti-banding / edge mode / noise reduction mode). */
    fun setProcessingChoice(key: String, value: String) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        if (prefs.getString(key, null) == value) return
        prefs.edit().putString(key, value).apply()
        // Processing preferences reconfigure the camera driver; keep the Compose settings screen open.
        activity.updateForSettings(true, "", true, false)
    }

    // ----- Compose-native On-screen GUI settings ------------------------------------------

    fun setSettingsChoice(key: String, value: String) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        if (prefs.getString(key, null) == value) return
        prefs.edit().putString(key, value).apply()
        applyGuiPreferenceChange(key)
    }

    fun setSettingsToggle(key: String, checked: Boolean) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        prefs.edit().putBoolean(key, checked).apply()
        applyGuiPreferenceChange(key)
    }

    // ----- Compose-native Camera preview settings ------------------------------------------

    fun setPreviewChoice(key: String, value: String) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        if (prefs.getString(key, null) == value) return
        prefs.edit().putString(key, value).apply()
        if (key == PreferenceKeys.GhostImagePreferenceKey) {
            activity.getApplicationInterface().getDrawPreview().updateSettings()
            if (value == "preference_ghost_image_selected") {
                activity.openGhostImageChooserDialogSAF(true)
            }
            return
        }
        applyPreviewPreferenceChange(key)
    }

    fun setPreviewToggle(key: String, checked: Boolean) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        prefs.edit().putBoolean(key, checked).apply()
        applyPreviewPreferenceChange(key)
    }

    fun stepGhostImageAlpha(delta: Int) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        val current = (prefs.getString(PreferenceKeys.GhostImageAlphaPreferenceKey, "50") ?: "50")
            .toIntOrNull() ?: 50
        val next = (current + delta * 5).coerceIn(5, 80)
        if (next == current) return
        prefs.edit().putString(PreferenceKeys.GhostImageAlphaPreferenceKey, next.toString()).apply()
        activity.getApplicationInterface().getDrawPreview().updateSettings()
    }

    private fun applyPreviewPreferenceChange(key: String) {
        when (key) {
            PreferenceKeys.PreviewSizePreferenceKey -> {
                // Preview size requires the camera/preview to be reconfigured.
                activity.updateForSettings(true, "", true, false)
                activity.getApplicationInterface().getDrawPreview().updateSettings()
            }
            PreferenceKeys.RotatePreviewPreferenceKey -> {
                activity.getPreview().setCameraDisplayOrientation()
                activity.getMainUI().layoutUI()
                activity.getApplicationInterface().getDrawPreview().updateSettings()
            }
            PreferenceKeys.ShowGeoDirectionPreferenceKey,
            PreferenceKeys.ShowGeoDirectionLinesPreferenceKey -> {
                activity.getApplicationInterface().getDrawPreview().updateSettings()
                activity.updateForSettings(false, "", true, false)
            }
            else -> activity.getApplicationInterface().getDrawPreview().updateSettings()
        }
    }

    // ----- Compose-native Settings manager / Licences / Misc ------------------------------

    fun defaultSettingsFilename(): String = activity.getDefaultSettingsFilename()

    fun saveSettings(filename: String) = activity.getSettingsManager().saveSettings(filename)

    fun showLoadSettingsChooser() = activity.showLoadSettingsFileChooser()

    fun resetAllSettings() = activity.resetAllSettingsAndRestart()

    fun openOnlineLicences() = activity.launchOnlineLicences()

    fun openOnlineHelp() = activity.launchOnlineHelp()

    fun openOnlinePrivacyPolicy() = activity.launchOnlinePrivacyPolicy()

    fun setCameraApi(value: String) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        if (prefs.getString("preference_camera_api", null) == value) return
        prefs.edit().putString("preference_camera_api", value).apply()
        activity.restartOpenCamera()
    }

    // ----- Compose-native Location settings -----------------------------------------------

    fun setLocationToggle(key: String, checked: Boolean) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        prefs.edit().putBoolean(key, checked).apply()
        when (key) {
            PreferenceKeys.LocationPreferenceKey,
            PreferenceKeys.GPSDirectionPreferenceKey -> {
                // Enable/disable GPS listeners (may request location permission like the legacy
                // Location settings screen when geotagging is turned on).
                activity.initLocation()
                activity.getMainUI().getOnScreenIcons().updateOnScreenIcons()
            }
        }
        activity.getApplicationInterface().getDrawPreview().updateSettings()
    }

    private fun applyGuiPreferenceChange(key: String) {
        when (key) {
            PreferenceKeys.KeepDisplayOnPreferenceKey,
            PreferenceKeys.MaxBrightnessPreferenceKey -> activity.applyGuiWindowPreferences()
            PreferenceKeys.ImmersiveModePreferenceKey -> {
                activity.applyGuiWindowPreferences()
                activity.getApplicationInterface().getDrawPreview().updateSettings()
            }
            else -> {
                // Mirrors the legacy settings close path for UI-only preferences: refresh the
                // on-screen icon state, legacy layout and cached preview settings without
                // reopening the camera.
                activity.getMainUI().getOnScreenIcons().updateOnScreenIcons()
                activity.getMainUI().layoutUI()
                activity.getApplicationInterface().getDrawPreview().updateSettings()
            }
        }
    }

    fun stepWhiteBalance(delta: Int) {
        val (_, values) = whiteBalanceOptions()
        if (values.isEmpty()) return
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        val currentValue = prefs.getString(
            PreferenceKeys.WhiteBalancePreferenceKey,
            CameraController.WHITE_BALANCE_DEFAULT,
        ) ?: CameraController.WHITE_BALANCE_DEFAULT
        val current = values.indexOf(currentValue).coerceAtLeast(0)
        val next = (current + delta).coerceIn(0, values.lastIndex)
        if (next == current) return
        val value = values[next]
        prefs.edit().putString(PreferenceKeys.WhiteBalancePreferenceKey, value).apply()
        val controller = preview.getCameraController() ?: return
        var temperature = -1
        if (value == "manual") {
            val currentWhiteBalance = controller.getWhiteBalance()
            if (currentWhiteBalance == null || currentWhiteBalance != "manual") {
                // Mirror PopupView.switchToWhiteBalance: seed manual WB from the live capture
                // result temperature when the device reports one.
                if (controller.captureResultHasWhiteBalanceTemperature()) {
                    temperature = controller.captureResultWhiteBalanceTemperature()
                    prefs.edit().putInt(PreferenceKeys.WhiteBalanceTemperaturePreferenceKey, temperature).apply()
                }
            }
        }
        controller.setWhiteBalance(value)
        if (temperature > 0) {
            controller.setWhiteBalanceTemperature(temperature)
            activity.setManualWBSeekbar()
        }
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
