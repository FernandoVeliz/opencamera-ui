package com.example.opencameraui.ui.compose

import android.content.Context
import android.content.SharedPreferences
import android.hardware.camera2.CameraExtensionCharacteristics
import android.os.Build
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
import net.sourceforge.opencamera.remotecontrol.DeviceScanner
import java.util.Locale

private const val SETTINGS_SEARCH_HISTORY_KEY = "ocui_settings_search_history"
private const val MAX_SETTINGS_SEARCH_HISTORY = 10

// Main-screen quick-controls strip. Visibility and per-shortcut enablement are app-side Compose
// preferences (not engine settings) so the strip customizes instantly without reconfiguring the
// camera. The last non-off value of each multi-value shortcut is remembered for one-tap toggling.
const val QUICK_CONTROLS_VISIBLE_KEY = "ocui_quick_controls_visible"
const val QUICK_CONTROLS_COLLAPSED_KEY = "ocui_quick_controls_collapsed"
const val CAMERA_CONTROLS_HIDDEN_KEY = "ocui_camera_controls_hidden"
const val LANDSCAPE_RAIL_LEFT_KEY = "ocui_landscape_rail_left"
private const val QUICK_CONTROL_KEY_PREFIX = "ocui_quick_control_"
private const val QUICK_HISTOGRAM_LAST_KEY = "ocui_quick_histogram_last"
private const val QUICK_GRID_LAST_KEY = "ocui_quick_grid_last"
private const val QUICK_FOCUS_PEAKING_LAST_KEY = "ocui_quick_focus_peaking_last"
private const val QUICK_ZEBRA_LAST_KEY = "ocui_quick_zebra_last"
private const val HISTOGRAM_OFF = "preference_histogram_off"
private const val GRID_NONE = "preference_grid_none"
private const val FOCUS_PEAKING_OFF = "preference_focus_peaking_off"
private const val ZEBRA_OFF = "0"

const val QUICK_CONTROL_HISTOGRAM = "histogram"
const val QUICK_CONTROL_GRID = "grid"
const val QUICK_CONTROL_TIMER = "timer"
const val QUICK_CONTROL_AUTO_LEVEL = "auto_level"
const val QUICK_CONTROL_FOCUS_PEAKING = "focus_peaking"
const val QUICK_CONTROL_ZEBRA_STRIPES = "zebra_stripes"
const val QUICK_CONTROL_LOCATION = "location"

fun quickControlEnabledKey(id: String): String = "$QUICK_CONTROL_KEY_PREFIX$id"

private fun parseSettingsSearchHistory(raw: String?): List<String> {
    if (raw.isNullOrEmpty()) return emptyList()
    return raw.split('\n')
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .distinctBy { it.lowercase(Locale.ROOT) }
        .take(MAX_SETTINGS_SEARCH_HISTORY)
}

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
    val enabled: Boolean = true,
)

/** One on/off UI preference shown on the Compose-native On-screen GUI settings screen. */
data class SettingsToggle(
    val key: String,
    val title: String,
    val summary: String,
    val checked: Boolean,
    val enabled: Boolean = true,
)

/** One configurable shortcut shown in the main camera screen's quick-controls strip. */
data class QuickControl(
    val id: String,
    val title: String,
    val active: Boolean,
    val valueLabel: String? = null,
)

/** One text-entry preference (legacy MyEditTextPreference) shown in a Compose dialog. */
data class SettingsText(
    val key: String,
    val title: String,
    val summary: String,
    val value: String,
    val dialogMessage: String,
)

/** One array seek-bar preference (quality, gamma, font size, noise sensitivity). */
data class SettingsStepper(
    val key: String,
    val title: String,
    val entries: List<String>,
    val values: List<String>,
    val selectedValue: String,
    val enabled: Boolean = true,
)

/** One action row (opens a dialog, chooser or nested screen). */
data class SettingsAction(
    val key: String,
    val title: String,
    val summary: String,
    val enabled: Boolean = true,
)

/** One entry in a Compose-native preference list, preserving legacy XML ordering. */
sealed class SettingsItem {
    data class Section(val title: String) : SettingsItem()
    data class Choice(val choice: SettingsChoice) : SettingsItem()
    data class Toggle(val toggle: SettingsToggle) : SettingsItem()
    data class Text(val field: SettingsText) : SettingsItem()
    data class Stepper(val stepper: SettingsStepper) : SettingsItem()
    data class Action(val action: SettingsAction) : SettingsItem()
}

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
    val videoResolutionEntries: List<String> = emptyList(),
    val videoResolutionIndex: Int = 0,
    val videoStabilizationLabel: String = "",
    val videoOutputFormatLabel: String = "",
    val videoMaxDurationLabel: String = "",
    val videoRecordAudio: Boolean = true,
    val whiteBalanceEntries: List<String> = emptyList(),
    val whiteBalanceIndex: Int = 0,
    val processingChoices: List<ProcessingChoice> = emptyList(),
    val guiChoices: List<SettingsChoice> = emptyList(),
    val guiToggles: List<SettingsToggle> = emptyList(),
    val quickControlToggles: List<SettingsToggle> = emptyList(),
    val quickControlsVisible: Boolean = true,
    val quickControlsCollapsed: Boolean = false,
    val cameraControlsHidden: Boolean = false,
    val landscapeRailLeft: Boolean = false,
    val quickControls: List<QuickControl> = emptyList(),
    val previewChoices: List<SettingsChoice> = emptyList(),
    val previewToggles: List<SettingsToggle> = emptyList(),
    val ghostImageAlpha: Int = 50,
    val locationToggles: List<SettingsToggle> = emptyList(),
    val cameraApiChoice: SettingsChoice? = null,
    val settingsSearchHistory: List<String> = emptyList(),
    val photoItems: List<SettingsItem> = emptyList(),
    val videoItems: List<SettingsItem> = emptyList(),
    val controlsItems: List<SettingsItem> = emptyList(),
    val remoteItems: List<SettingsItem> = emptyList(),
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
    private val histogramValues = activity.resources.getStringArray(R.array.preference_histogram_values).toList()
    private val focusPeakingValues = activity.resources.getStringArray(R.array.preference_focus_peaking_values).toList()
    private val zebraStripesValues = activity.resources.getStringArray(R.array.preference_zebra_stripes_values).toList()
    private val allFocusValues = activity.resources.getStringArray(R.array.focus_mode_values).toList()
    private val allFocusEntries = activity.resources.getStringArray(R.array.focus_mode_entries).toList()
    private val nrModeEntries = activity.resources.getStringArray(R.array.preference_nr_mode_entries).toList()
    private val nrModeValues = activity.resources.getStringArray(R.array.preference_nr_mode_values).toList()
    private val uiPlacementEntries = activity.resources.getStringArray(R.array.preference_ui_placement_entries).toList()
    private val uiPlacementValues = activity.resources.getStringArray(R.array.preference_ui_placement_values).toList()
    private val immersiveEntries = activity.resources.getStringArray(R.array.preference_immersive_mode_entries).toList()
    private val immersiveValues = activity.resources.getStringArray(R.array.preference_immersive_mode_values).toList()

    // Static preference arrays for the Compose-native Photo / Video / Camera controls screens.
    private val photoOptimiseFocusEntries = activity.resources.getStringArray(R.array.preference_photo_optimise_focus_entries).toList()
    private val photoOptimiseFocusValues = activity.resources.getStringArray(R.array.preference_photo_optimise_focus_values).toList()
    private val savePreshotsEntries = activity.resources.getStringArray(R.array.preference_save_preshots_entries).toList()
    private val savePreshotsValues = activity.resources.getStringArray(R.array.preference_save_preshots_values).toList()
    private val qualityEntries = (1..100).map { "$it%" }
    private val qualityValues = (1..100).map { it.toString() }
    private val imageFormatEntries = activity.resources.getStringArray(R.array.preference_image_format_entries).toList()
    private val imageFormatValues = activity.resources.getStringArray(R.array.preference_image_format_values).toList()
    private val imageFormatEntriesNoJpegR = activity.resources.getStringArray(R.array.preference_image_format_entries_nojpegr).toList()
    private val imageFormatValuesNoJpegR = activity.resources.getStringArray(R.array.preference_image_format_values_nojpegr).toList()
    private val rawEntries = activity.resources.getStringArray(R.array.preference_raw_entries).toList()
    private val rawValues = activity.resources.getStringArray(R.array.preference_raw_values).toList()
    private val nrSaveEntries = activity.resources.getStringArray(R.array.preference_nr_save_entries).toList()
    private val nrSaveValues = activity.resources.getStringArray(R.array.preference_nr_save_values).toList()
    private val hdrTonemappingEntries = activity.resources.getStringArray(R.array.preference_hdr_tonemapping_entries).toList()
    private val hdrTonemappingValues = activity.resources.getStringArray(R.array.preference_hdr_tonemapping_values).toList()
    private val hdrContrastEntries = activity.resources.getStringArray(R.array.preference_hdr_contrast_enhancement_entries).toList()
    private val hdrContrastValues = activity.resources.getStringArray(R.array.preference_hdr_contrast_enhancement_values).toList()
    private val expoBracketingNImagesEntries = activity.resources.getStringArray(R.array.preference_expo_bracketing_n_images_entries).toList()
    private val expoBracketingNImagesValues = activity.resources.getStringArray(R.array.preference_expo_bracketing_n_images_values).toList()
    private val expoBracketingStopsEntries = activity.resources.getStringArray(R.array.preference_expo_bracketing_stops_entries).toList()
    private val expoBracketingStopsValues = activity.resources.getStringArray(R.array.preference_expo_bracketing_stops_values).toList()
    private val panoramaCropEntries = activity.resources.getStringArray(R.array.preference_panorama_crop_entries).toList()
    private val panoramaCropValues = activity.resources.getStringArray(R.array.preference_panorama_crop_values).toList()
    private val panoramaSaveEntries = activity.resources.getStringArray(R.array.preference_panorama_save_entries).toList()
    private val panoramaSaveValues = activity.resources.getStringArray(R.array.preference_panorama_save_values).toList()
    private val frontCameraMirrorEntries = activity.resources.getStringArray(R.array.preference_front_camera_mirror_entries).toList()
    private val frontCameraMirrorValues = activity.resources.getStringArray(R.array.preference_front_camera_mirror_values).toList()
    private val removeDeviceExifEntries = activity.resources.getStringArray(R.array.preference_remove_device_exif_entries).toList()
    private val removeDeviceExifValues = activity.resources.getStringArray(R.array.preference_remove_device_exif_values).toList()
    private val stampEntries = activity.resources.getStringArray(R.array.preference_stamp_entries).toList()
    private val stampValues = activity.resources.getStringArray(R.array.preference_stamp_values).toList()
    private val stampDateFormatEntries = activity.resources.getStringArray(R.array.preference_stamp_dateformat_entries).toList()
    private val stampDateFormatValues = activity.resources.getStringArray(R.array.preference_stamp_dateformat_values).toList()
    private val stampTimeFormatEntries = activity.resources.getStringArray(R.array.preference_stamp_timeformat_entries).toList()
    private val stampTimeFormatValues = activity.resources.getStringArray(R.array.preference_stamp_timeformat_values).toList()
    private val stampGpsFormatEntries = activity.resources.getStringArray(R.array.preference_stamp_gpsformat_entries).toList()
    private val stampGpsFormatValues = activity.resources.getStringArray(R.array.preference_stamp_gpsformat_values).toList()
    private val unitsDistanceEntries = activity.resources.getStringArray(R.array.preference_units_distance_entries).toList()
    private val unitsDistanceValues = activity.resources.getStringArray(R.array.preference_units_distance_values).toList()
    private val stampFontSizeEntries = activity.resources.getStringArray(R.array.preference_stamp_fontsize_entries).toList()
    private val stampFontSizeValues = activity.resources.getStringArray(R.array.preference_stamp_fontsize_values).toList()
    private val angleHighlightColorEntries = activity.resources.getStringArray(R.array.preference_angle_highlight_color_entries).toList()
    private val angleHighlightColorValues = activity.resources.getStringArray(R.array.preference_angle_highlight_color_values).toList()
    private val stampStyleEntries = activity.resources.getStringArray(R.array.preference_stamp_style_entries).toList()
    private val stampStyleValues = activity.resources.getStringArray(R.array.preference_stamp_style_values).toList()
    private val touchCaptureEntries = activity.resources.getStringArray(R.array.preference_touch_capture_entries).toList()
    private val touchCaptureValues = activity.resources.getStringArray(R.array.preference_touch_capture_values).toList()
    private val volumeKeysEntries = activity.resources.getStringArray(R.array.preference_volume_keys_entries).toList()
    private val volumeKeysValues = activity.resources.getStringArray(R.array.preference_volume_keys_values).toList()
    private val audioControlEntries = activity.resources.getStringArray(R.array.preference_audio_control_entries).toList()
    private val audioControlValues = activity.resources.getStringArray(R.array.preference_audio_control_values).toList()
    private val audioNoiseSensitivityEntries = activity.resources.getStringArray(R.array.preference_audio_noise_control_sensitivity_entries).toList()
    private val audioNoiseSensitivityValues = activity.resources.getStringArray(R.array.preference_audio_noise_control_sensitivity_values).toList()
    private val lockOrientationEntries = activity.resources.getStringArray(R.array.preference_lock_orientation_entries).toList()
    private val lockOrientationValues = activity.resources.getStringArray(R.array.preference_lock_orientation_values).toList()
    private val zuluTimeEntries = activity.resources.getStringArray(R.array.preference_save_zulu_time_entries).toList()
    private val zuluTimeValues = activity.resources.getStringArray(R.array.preference_save_zulu_time_values).toList()
    private val galleryEntries = activity.resources.getStringArray(R.array.preference_gallery_entries).toList()
    private val galleryValues = activity.resources.getStringArray(R.array.preference_gallery_values).toList()
    private val remoteTypeEntries = activity.resources.getStringArray(R.array.preference_remote_type_entries).toList()
    private val remoteTypeValues = activity.resources.getStringArray(R.array.preference_remote_type_values).toList()
    private val remoteVideoModeEntries = activity.resources.getStringArray(R.array.preference_remote_video_mode_entries).toList()
    private val remoteVideoModeValues = activity.resources.getStringArray(R.array.preference_remote_video_mode_values).toList()
    private val videoOutputFormatEntries = activity.resources.getStringArray(R.array.preference_video_output_format_entries).toList()
    private val videoOutputFormatValues = activity.resources.getStringArray(R.array.preference_video_output_format_values).toList()
    private val videoLogEntries = activity.resources.getStringArray(R.array.preference_video_log_entries).toList()
    private val videoLogValues = activity.resources.getStringArray(R.array.preference_video_log_values).toList()
    private val videoProfileGammaEntries = activity.resources.getStringArray(R.array.preference_video_profile_gamma_entries).toList()
    private val videoProfileGammaValues = activity.resources.getStringArray(R.array.preference_video_profile_gamma_values).toList()
    private val videoMaxDurationEntries = activity.resources.getStringArray(R.array.preference_video_max_duration_entries).toList()
    private val videoMaxDurationValues = activity.resources.getStringArray(R.array.preference_video_max_duration_values).toList()
    private val videoRestartEntries = activity.resources.getStringArray(R.array.preference_video_restart_entries).toList()
    private val videoRestartValues = activity.resources.getStringArray(R.array.preference_video_restart_values).toList()
    private val videoMaxFilesizeEntries = activity.resources.getStringArray(R.array.preference_video_max_filesize_entries).toList()
    private val videoMaxFilesizeValues = activity.resources.getStringArray(R.array.preference_video_max_filesize_values).toList()
    private val recordAudioSrcEntries = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
        activity.resources.getStringArray(R.array.preference_record_audio_src_entries_preandroid7).toList()
    } else {
        activity.resources.getStringArray(R.array.preference_record_audio_src_entries).toList()
    }
    private val recordAudioSrcValues = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
        activity.resources.getStringArray(R.array.preference_record_audio_src_values_preandroid7).toList()
    } else {
        activity.resources.getStringArray(R.array.preference_record_audio_src_values).toList()
    }
    private val recordAudioChannelsEntries = activity.resources.getStringArray(R.array.preference_record_audio_channels_entries).toList()
    private val recordAudioChannelsValues = activity.resources.getStringArray(R.array.preference_record_audio_channels_values).toList()
    private val videoSubtitleEntries = activity.resources.getStringArray(R.array.preference_video_subtitle_entries).toList()
    private val videoSubtitleValues = activity.resources.getStringArray(R.array.preference_video_subtitle_values).toList()
    private val videoBitrateEntries = activity.resources.getStringArray(R.array.preference_video_bitrate_entries).toList()
    private val videoBitrateValues = activity.resources.getStringArray(R.array.preference_video_bitrate_values).toList()

    // Resolution stepper: keep the last known size list so the row does not disappear while the
    // camera controller is briefly null during reconfiguration. The delayed settings update
    // debounces rapid stepper taps, mirroring the legacy PopupView resolution stepper.
    private var cachedResolutionSizes: List<CameraController.Size> = emptyList()
    private var cachedCameraId = 0
    private var cachedCameraEverReady = false
    private var cachedPhotoResolutionSizes: List<CameraController.Size> = emptyList()
    private var cachedVideoQualityEntries: List<String> = emptyList()
    private var cachedVideoQualityValues: List<String> = emptyList()
    private var cachedVideoFpsEntries: List<String> = emptyList()
    private var cachedVideoFpsValues: List<String> = emptyList()
    private var cachedSupportsOptimiseFocusLatency = false
    private var cachedSupportsPreShots = false
    private var cachedSupportsRaw = false
    private var cachedSupportsBurstRaw = false
    private var cachedSupportsNoiseReduction = false
    private var cachedSupportsHDR = false
    private var cachedSupportsExpoBracketing = false
    private var cachedMaxExpoBracketingNImages = 3
    private var cachedSupportsPanorama = false
    private var cachedSupportsJpegR = false
    private var cachedSupportsVideoStabilization = false
    private var cachedSupportsTonemapCurve = false
    private var cachedSupportsPhotoVideoRecording = false
    private var cachedCanDisableShutterSound = false
    private var cachedSupportsForceVideo4K = false
    private var cachedSaveLocationUsingSaf: Boolean? = null
    private var cachedSaveLocationValue: String? = null
    private var cachedSaveLocationDisplay: String = ""
    private val resolutionHandler = Handler(Looper.getMainLooper())
    private val resolutionApplyRunnable = Runnable {
        if (!activity.isFinishing && !activity.isDestroyed) {
            activity.updateForSettings(true, "", true, false)
        }
    }

    private fun resolutionKey(): String = PreferenceKeys.getResolutionPreferenceKey(
        cachedCameraId,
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

    private fun refreshCapabilities() {
        if (preview.getCameraController() == null) return
        cachedCameraEverReady = true
        cachedSupportsOptimiseFocusLatency = activity.supportsOptimiseFocusLatency()
        cachedSupportsPreShots = activity.supportsPreShots()
        cachedSupportsRaw = preview.supportsRaw()
        cachedSupportsBurstRaw = activity.supportsBurstRaw()
        cachedSupportsNoiseReduction = activity.supportsNoiseReduction()
        cachedSupportsHDR = activity.supportsHDR()
        cachedSupportsExpoBracketing = activity.supportsExpoBracketing()
        cachedMaxExpoBracketingNImages = preview.maxExpoBracketingNImages()
        cachedSupportsPanorama = activity.supportsPanorama()
        cachedSupportsJpegR = preview.supportsJpegR()
        cachedSupportsVideoStabilization = preview.supportsVideoStabilization()
        cachedSupportsTonemapCurve = preview.supportsTonemapCurve()
        cachedSupportsPhotoVideoRecording = preview.supportsPhotoVideoRecording()
        cachedCanDisableShutterSound = preview.canDisableShutterSound()
        cachedSupportsForceVideo4K = activity.supportsForceVideo4K()
    }

    private fun saveLocationDisplay(prefs: SharedPreferences): String {
        val usingSaf = prefs.getBoolean(PreferenceKeys.UsingSAFPreferenceKey, false)
        val raw = if (usingSaf) {
            prefs.getString(PreferenceKeys.SaveLocationSAFPreferenceKey, "") ?: ""
        } else {
            prefs.getString(PreferenceKeys.SaveLocationPreferenceKey, "OpenCamera") ?: "OpenCamera"
        }
        if (cachedSaveLocationUsingSaf != usingSaf || cachedSaveLocationValue != raw) {
            cachedSaveLocationUsingSaf = usingSaf
            cachedSaveLocationValue = raw
            cachedSaveLocationDisplay = activity.getSaveLocationDisplay()
        }
        return cachedSaveLocationDisplay
    }

    private fun photoResolutionSizes(): List<CameraController.Size> {
        if (preview.getCameraController() != null) {
            val sizes = preview.getSupportedPictureSizes(false)
            if (!sizes.isNullOrEmpty()) {
                cachedPhotoResolutionSizes = sizes.toList()
            }
        }
        return cachedPhotoResolutionSizes
    }

    private fun refreshVideoCaches(fpsValue: String) {
        if (preview.getCameraController() == null) return
        var qualities = preview.getSupportedVideoQuality(fpsValue)
        if (qualities.isNullOrEmpty()) {
            qualities = preview.getVideoQualityHander().getSupportedVideoQuality()
        }
        if (!qualities.isNullOrEmpty()) {
            val descriptions = qualities.map { preview.getCamcorderProfileDescription(it) }
            if (descriptions.any { it.isNotEmpty() }) {
                cachedVideoQualityValues = qualities.toList()
                cachedVideoQualityEntries = descriptions
            }
        }
        val entries = ArrayList<String>()
        val values = ArrayList<String>()
        entries.add(activity.getString(R.string.preference_video_fps_default))
        values.add("default")
        val highSpeedSuffix = " [" + activity.getString(R.string.high_speed) + "]"
        if (preview.usingCamera2API()) {
            val candidates = intArrayOf(15, 24, 25, 30, 60, 96, 100, 120, 240)
            for (fps in candidates) {
                if (preview.fpsIsHighSpeed(fps.toString())) {
                    entries.add("$fps$highSpeedSuffix")
                    values.add(fps.toString())
                } else if (preview.getVideoQualityHander().videoSupportsFrameRate(fps)) {
                    entries.add(fps.toString())
                    values.add(fps.toString())
                }
            }
        } else {
            val candidates = intArrayOf(15, 24, 25, 30, 60, 96, 100, 120)
            for (fps in candidates) {
                entries.add(fps.toString())
                values.add(fps.toString())
            }
        }
        cachedVideoFpsEntries = entries
        cachedVideoFpsValues = values
    }

    private fun choiceItem(
        prefs: SharedPreferences,
        key: String,
        titleRes: Int,
        entries: List<String>,
        values: List<String>,
        default: String,
        enabled: Boolean = true,
    ): SettingsItem.Choice {
        val selected = prefs.getString(key, default) ?: default
        return SettingsItem.Choice(
            SettingsChoice(key, activity.getString(titleRes), entries, values, selected, enabled),
        )
    }

    private fun choiceItemWithTitle(
        key: String,
        title: String,
        entries: List<String>,
        values: List<String>,
        selected: String,
        enabled: Boolean = true,
    ): SettingsItem.Choice = SettingsItem.Choice(SettingsChoice(key, title, entries, values, selected, enabled))

    private fun toggleItem(
        prefs: SharedPreferences,
        key: String,
        titleRes: Int,
        summaryRes: Int,
        defaultValue: Boolean,
        enabled: Boolean = true,
    ): SettingsItem.Toggle = SettingsItem.Toggle(
        SettingsToggle(
            key = key,
            title = activity.getString(titleRes),
            summary = activity.getString(summaryRes),
            checked = prefs.getBoolean(key, defaultValue),
            enabled = enabled,
        ),
    )

    private fun textItem(
        prefs: SharedPreferences,
        key: String,
        titleRes: Int,
        summaryRes: Int,
        defaultValue: String,
    ): SettingsItem.Text {
        val current = prefs.getString(key, defaultValue) ?: defaultValue
        val summary = if (current == defaultValue) activity.getString(summaryRes) else current
        return SettingsItem.Text(
            SettingsText(
                key = key,
                title = activity.getString(titleRes),
                summary = summary,
                value = current,
                dialogMessage = activity.getString(summaryRes),
            ),
        )
    }

    private fun stepperItem(
        prefs: SharedPreferences,
        key: String,
        titleRes: Int,
        entries: List<String>,
        values: List<String>,
        defaultValue: String,
        enabled: Boolean = true,
    ): SettingsItem.Stepper {
        val stored = prefs.getString(key, defaultValue) ?: defaultValue
        val selected = if (stored in values) stored else defaultValue
        return SettingsItem.Stepper(
            SettingsStepper(key, activity.getString(titleRes), entries, values, selected, enabled),
        )
    }

    private fun buildPhotoItems(
        prefs: SharedPreferences,
        cameraId: Int,
        physical: String?,
    ): List<SettingsItem> {
        val items = ArrayList<SettingsItem>()
        val sizes = photoResolutionSizes()
        if (sizes.isNotEmpty()) {
            val entries = sizes.map {
                "${it.width} x ${it.height} ${Preview.getAspectRatioMPString(activity.resources, it.width, it.height, it.supports_burst)}"
            }
            val values = sizes.map { "${it.width} ${it.height}" }
            val resKey = PreferenceKeys.getResolutionPreferenceKey(cameraId, physical)
            val saved = prefs.getString(resKey, "") ?: ""
            val current = preview.getCurrentPictureSize()
            val selected = if (saved.isNotEmpty()) saved else current?.let { "${it.width} ${it.height}" } ?: ""
            items.add(
                SettingsItem.Choice(
                    SettingsChoice(resKey, activity.getString(R.string.preference_resolution), entries, values, selected),
                ),
            )
        }
        if (cachedSupportsOptimiseFocusLatency) {
            items.add(
                choiceItem(
                    prefs, PreferenceKeys.OptimiseFocusPreferenceKey, R.string.preference_photo_optimise_focus,
                    photoOptimiseFocusEntries, photoOptimiseFocusValues, "preference_photo_optimise_focus_latency",
                ),
            )
        }
        if (cachedSupportsPreShots) {
            items.add(
                choiceItem(
                    prefs, PreferenceKeys.PreShotsPreferenceKey, R.string.preference_save_preshots,
                    savePreshotsEntries, savePreshotsValues, "preference_save_preshots_off",
                ),
            )
        }
        items.add(
            stepperItem(
                prefs, PreferenceKeys.QualityPreferenceKey, R.string.preference_quality,
                qualityEntries, qualityValues, "90",
            ),
        )
        val jpegR = cachedSupportsJpegR
        items.add(
            choiceItem(
                prefs, PreferenceKeys.ImageFormatPreferenceKey, R.string.preference_image_format,
                if (jpegR) imageFormatEntries else imageFormatEntriesNoJpegR,
                if (jpegR) imageFormatValues else imageFormatValuesNoJpegR,
                "preference_image_format_jpeg",
            ),
        )
        if (cachedSupportsRaw) {
            items.add(
                choiceItem(
                    prefs, PreferenceKeys.RawPreferenceKey, R.string.preference_raw,
                    rawEntries, rawValues, "preference_raw_no",
                ),
            )
            if (cachedSupportsBurstRaw) {
                items.add(
                    toggleItem(
                        prefs, PreferenceKeys.AllowRawForExpoBracketingPreferenceKey,
                        R.string.preference_raw_expo_bracketing, R.string.preference_raw_expo_bracketing_summary, true,
                    ),
                )
                items.add(
                    toggleItem(
                        prefs, PreferenceKeys.AllowRawForFocusBracketingPreferenceKey,
                        R.string.preference_raw_focus_bracketing, R.string.preference_raw_focus_bracketing_summary, true,
                    ),
                )
            }
        }
        if (cachedSupportsNoiseReduction) {
            items.add(
                choiceItem(
                    prefs, PreferenceKeys.NRSaveExpoPreferenceKey, R.string.preference_nr_save,
                    nrSaveEntries, nrSaveValues, "preference_nr_save_no",
                ),
            )
        }
        if (cachedSupportsHDR) {
            items.add(
                toggleItem(
                    prefs, PreferenceKeys.HDRSaveExpoPreferenceKey, R.string.preference_hdr_save_expo,
                    R.string.preference_hdr_save_expo_summary, false,
                ),
            )
            items.add(
                choiceItem(
                    prefs, PreferenceKeys.HDRTonemappingPreferenceKey, R.string.preference_hdr_tonemapping,
                    hdrTonemappingEntries, hdrTonemappingValues, "preference_hdr_tonemapping_default",
                ),
            )
            items.add(
                choiceItem(
                    prefs, PreferenceKeys.HDRContrastEnhancementPreferenceKey,
                    R.string.preference_hdr_contrast_enhancement,
                    hdrContrastEntries, hdrContrastValues, "preference_hdr_contrast_enhancement_smart",
                ),
            )
        }
        val supportsExpo = cachedSupportsExpoBracketing
        if (supportsExpo && cachedMaxExpoBracketingNImages > 3) {
            items.add(
                choiceItem(
                    prefs, PreferenceKeys.ExpoBracketingNImagesPreferenceKey,
                    R.string.preference_expo_bracketing_n_images,
                    expoBracketingNImagesEntries, expoBracketingNImagesValues, "3",
                ),
            )
        }
        if (supportsExpo) {
            items.add(
                choiceItem(
                    prefs, PreferenceKeys.ExpoBracketingStopsPreferenceKey,
                    R.string.preference_expo_bracketing_stops,
                    expoBracketingStopsEntries, expoBracketingStopsValues, "2",
                ),
            )
        }
        if (cachedSupportsPanorama) {
            items.add(
                choiceItem(
                    prefs, PreferenceKeys.PanoramaCropPreferenceKey, R.string.preference_panorama_crop,
                    panoramaCropEntries, panoramaCropValues, "preference_panorama_crop_on",
                ),
            )
            items.add(
                choiceItem(
                    prefs, PreferenceKeys.PanoramaSaveExpoPreferenceKey, R.string.preference_panorama_save,
                    panoramaSaveEntries, panoramaSaveValues, "preference_panorama_save_no",
                ),
            )
        }
        items.add(
            choiceItem(
                prefs, PreferenceKeys.FrontCameraMirrorKey, R.string.preference_front_camera_mirror,
                frontCameraMirrorEntries, frontCameraMirrorValues, "preference_front_camera_mirror_no",
            ),
        )
        items.add(
            choiceItem(
                prefs, PreferenceKeys.RemoveDeviceExifPreferenceKey, R.string.preference_remove_device_exif,
                removeDeviceExifEntries, removeDeviceExifValues, "preference_remove_device_exif_off",
            ),
        )
        items.add(SettingsItem.Section(activity.getString(R.string.preference_category_exif_tags)))
        items.add(
            textItem(
                prefs, PreferenceKeys.ExifArtistPreferenceKey, R.string.preference_exif_artist,
                R.string.preference_exif_artist_summary, "",
            ),
        )
        items.add(
            textItem(
                prefs, PreferenceKeys.ExifCopyrightPreferenceKey, R.string.preference_exif_copyright,
                R.string.preference_exif_copyright_summary, "",
            ),
        )
        items.add(SettingsItem.Section(activity.getString(R.string.preference_category_stamp)))
        items.add(
            choiceItem(
                prefs, PreferenceKeys.StampPreferenceKey, R.string.preference_stamp,
                stampEntries, stampValues, "preference_stamp_no",
            ),
        )
        items.add(
            choiceItem(
                prefs, PreferenceKeys.StampDateFormatPreferenceKey, R.string.preference_stamp_dateformat,
                stampDateFormatEntries, stampDateFormatValues, "preference_stamp_dateformat_default",
            ),
        )
        items.add(
            choiceItem(
                prefs, PreferenceKeys.StampTimeFormatPreferenceKey, R.string.preference_stamp_timeformat,
                stampTimeFormatEntries, stampTimeFormatValues, "preference_stamp_timeformat_default",
            ),
        )
        items.add(
            choiceItem(
                prefs, PreferenceKeys.StampGPSFormatPreferenceKey, R.string.preference_stamp_gpsformat,
                stampGpsFormatEntries, stampGpsFormatValues, "preference_stamp_gpsformat_default",
            ),
        )
        items.add(
            choiceItem(
                prefs, PreferenceKeys.UnitsDistancePreferenceKey, R.string.preference_units_distance,
                unitsDistanceEntries, unitsDistanceValues, "preference_units_distance_m",
            ),
        )
        items.add(
            textItem(
                prefs, PreferenceKeys.TextStampPreferenceKey, R.string.preference_textstamp,
                R.string.preference_textstamp_summary, "",
            ),
        )
        items.add(
            stepperItem(
                prefs, PreferenceKeys.StampFontSizePreferenceKey, R.string.preference_stamp_fontsize,
                stampFontSizeEntries, stampFontSizeValues, "12",
            ),
        )
        items.add(
            choiceItem(
                prefs, PreferenceKeys.StampFontColorPreferenceKey, R.string.preference_stamp_font_color,
                angleHighlightColorEntries, angleHighlightColorValues, "#ffffff",
            ),
        )
        items.add(
            choiceItem(
                prefs, PreferenceKeys.StampStyleKey, R.string.preference_stamp_style,
                stampStyleEntries, stampStyleValues, "preference_stamp_style_shadowed",
            ),
        )
        val debugItems = ArrayList<SettingsItem>()
        if (preview.usingCamera2API()) {
            debugItems.add(
                toggleItem(
                    prefs, PreferenceKeys.Camera2FakeFlashPreferenceKey, R.string.preference_camera2_fake_flash,
                    R.string.preference_camera2_fake_flash_summary, false,
                ),
            )
            debugItems.add(
                toggleItem(
                    prefs, PreferenceKeys.Camera2DummyCaptureHackPreferenceKey,
                    R.string.preference_camera2_dummy_capture_hack,
                    R.string.preference_camera2_dummy_capture_hack_summary, false,
                ),
            )
            debugItems.add(
                toggleItem(
                    prefs, PreferenceKeys.Camera2FastBurstPreferenceKey, R.string.preference_camera2_fast_burst,
                    R.string.preference_camera2_fast_burst_summary, true,
                ),
            )
            if (cachedSupportsPhotoVideoRecording) {
                debugItems.add(
                    toggleItem(
                        prefs, PreferenceKeys.Camera2PhotoVideoRecordingPreferenceKey,
                        R.string.preference_camera2_photo_video_recording,
                        R.string.preference_camera2_photo_video_recording_summary, true,
                    ),
                )
            }
        }
        if (debugItems.isNotEmpty()) {
            items.add(SettingsItem.Section(activity.getString(R.string.preference_category_debugging)))
            items.addAll(debugItems)
        }
        return items
    }

    private fun currentVideoQualityKey(): String {
        val app = activity.getApplicationInterface()
        val fpsValue = app.getVideoFPSPref()
        return PreferenceKeys.getVideoQualityPreferenceKey(
            cachedCameraId,
            app.getCameraIdSPhysicalPref(),
            preview.fpsIsHighSpeed(fpsValue),
        )
    }

    private fun videoQualitySelectedValue(prefs: SharedPreferences, key: String): String {
        val saved = prefs.getString(key, "") ?: ""
        if (saved.isNotEmpty()) return saved
        return preview.getVideoQualityHander().getCurrentVideoQuality() ?: ""
    }

    private fun videoResolutionIndexFor(prefs: SharedPreferences, key: String, values: List<String>): Int {
        if (values.isEmpty()) return 0
        val index = values.indexOf(videoQualitySelectedValue(prefs, key))
        return if (index < 0) 0 else index
    }

    private fun buildVideoItems(
        prefs: SharedPreferences,
        videoQualityKey: String,
        videoFpsKey: String,
        isHighSpeed: Boolean,
    ): List<SettingsItem> {
        val items = ArrayList<SettingsItem>()
        if (cachedVideoQualityValues.isNotEmpty()) {
            val title = activity.getString(R.string.video_quality) + if (isHighSpeed) {
                " [" + activity.getString(R.string.high_speed) + "]"
            } else {
                ""
            }
            val selected = videoQualitySelectedValue(prefs, videoQualityKey)
            items.add(
                SettingsItem.Choice(
                    SettingsChoice(videoQualityKey, title, cachedVideoQualityEntries, cachedVideoQualityValues, selected),
                ),
            )
        }
        if (cachedSupportsVideoStabilization) {
            items.add(
                toggleItem(
                    prefs, PreferenceKeys.VideoStabilizationPreferenceKey, R.string.preference_video_stabilization,
                    R.string.preference_video_stabilization_summary, false,
                ),
            )
        }
        var outputEntries = videoOutputFormatEntries
        var outputValues = videoOutputFormatValues
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
            val hevc = "preference_video_output_format_mpeg4_hevc"
            val filtered = outputValues.zip(outputEntries).filter { it.first != hevc }
            outputValues = filtered.map { it.first }
            outputEntries = filtered.map { it.second }
        }
        items.add(
            choiceItem(
                prefs, PreferenceKeys.VideoFormatPreferenceKey, R.string.preference_video_output_format,
                outputEntries, outputValues, "preference_video_output_format_default",
            ),
        )
        val cameraOpen = cachedCameraEverReady
        val videoLog = prefs.getString(PreferenceKeys.VideoLogPreferenceKey, "off") ?: "off"
        if (cachedSupportsTonemapCurve || (!cameraOpen && videoLog != "off")) {
            items.add(
                choiceItem(
                    prefs, PreferenceKeys.VideoLogPreferenceKey, R.string.preference_video_log,
                    videoLogEntries, videoLogValues, "off",
                ),
            )
            items.add(
                stepperItem(
                    prefs, PreferenceKeys.VideoProfileGammaPreferenceKey, R.string.preference_video_profile_gamma,
                    videoProfileGammaEntries, videoProfileGammaValues, "2.2", enabled = videoLog == "gamma",
                ),
            )
        }
        items.add(
            choiceItem(
                prefs, PreferenceKeys.VideoMaxDurationPreferenceKey, R.string.preference_video_max_duration,
                videoMaxDurationEntries, videoMaxDurationValues, "0",
            ),
        )
        items.add(
            choiceItem(
                prefs, PreferenceKeys.VideoRestartPreferenceKey, R.string.preference_video_restart,
                videoRestartEntries, videoRestartValues, "0",
            ),
        )
        items.add(
            choiceItem(
                prefs, PreferenceKeys.VideoMaxFileSizePreferenceKey, R.string.preference_video_max_filesize,
                videoMaxFilesizeEntries, videoMaxFilesizeValues, "0",
            ),
        )
        items.add(
            toggleItem(
                prefs, PreferenceKeys.VideoRestartMaxFileSizePreferenceKey,
                R.string.preference_video_restart_max_filesize,
                R.string.preference_video_restart_max_filesize_summary, true,
            ),
        )
        val recordAudio = prefs.getBoolean(PreferenceKeys.RecordAudioPreferenceKey, true)
        items.add(
            toggleItem(
                prefs, PreferenceKeys.RecordAudioPreferenceKey, R.string.preference_record_audio,
                R.string.preference_record_audio_summary, true,
            ),
        )
        items.add(
            choiceItem(
                prefs, PreferenceKeys.RecordAudioSourcePreferenceKey, R.string.preference_record_audio_src,
                recordAudioSrcEntries, recordAudioSrcValues, "audio_src_camcorder", enabled = recordAudio,
            ),
        )
        items.add(
            choiceItem(
                prefs, PreferenceKeys.RecordAudioChannelsPreferenceKey, R.string.preference_record_audio_channels,
                recordAudioChannelsEntries, recordAudioChannelsValues, "audio_default", enabled = recordAudio,
            ),
        )
        items.add(
            toggleItem(
                prefs, PreferenceKeys.LockVideoPreferenceKey, R.string.preference_lock_video,
                R.string.preference_lock_video_summary, false,
            ),
        )
        items.add(
            choiceItem(
                prefs, PreferenceKeys.VideoSubtitlePref, R.string.preference_video_subtitle,
                videoSubtitleEntries, videoSubtitleValues, "preference_video_subtitle_no",
                enabled = activity.isVideoSubtitlePreferenceEnabled(),
            ),
        )
        items.add(SettingsItem.Section(activity.getString(R.string.preference_category_debugging)))
        items.add(
            choiceItem(
                prefs, PreferenceKeys.VideoBitratePreferenceKey, R.string.preference_video_bitrate,
                videoBitrateEntries, videoBitrateValues, "default",
            ),
        )
        val fpsEntries = cachedVideoFpsEntries.ifEmpty {
            listOf(activity.getString(R.string.preference_video_fps_default))
        }
        val fpsValues = cachedVideoFpsValues.ifEmpty { listOf("default") }
        val savedFps = prefs.getString(videoFpsKey, "default") ?: "default"
        items.add(
            choiceItemWithTitle(
                videoFpsKey, activity.getString(R.string.preference_video_fps), fpsEntries, fpsValues, savedFps,
            ),
        )
        if (cachedSupportsForceVideo4K && cachedVideoQualityValues.isNotEmpty()) {
            items.add(
                toggleItem(
                    prefs, PreferenceKeys.ForceVideo4KPreferenceKey, R.string.preference_force_video_4k,
                    R.string.preference_force_video_4k_summary, false,
                ),
            )
        }
        items.add(
            toggleItem(
                prefs, PreferenceKeys.VideoLowPowerCheckPreferenceKey, R.string.preference_video_low_power_check,
                R.string.preference_video_low_power_check_summary, true,
            ),
        )
        items.add(
            toggleItem(
                prefs, PreferenceKeys.VideoFlashPreferenceKey, R.string.preference_video_flash,
                R.string.preference_video_flash_summary, false,
            ),
        )
        return items
    }

    private fun buildControlsItems(prefs: SharedPreferences): List<SettingsItem> {
        val items = ArrayList<SettingsItem>()
        items.add(
            choiceItem(
                prefs, PreferenceKeys.TouchCapturePreferenceKey, R.string.preference_touch_capture,
                touchCaptureEntries, touchCaptureValues, "none",
            ),
        )
        items.add(
            toggleItem(
                prefs, PreferenceKeys.PausePreviewPreferenceKey, R.string.preference_pause_preview,
                R.string.preference_pause_preview_summary, false,
            ),
        )
        if (cachedCanDisableShutterSound) {
            items.add(
                toggleItem(
                    prefs, PreferenceKeys.ShutterSoundPreferenceKey, R.string.preference_shutter_sound,
                    R.string.preference_shutter_sound_summary, true,
                ),
            )
        }
        items.add(
            toggleItem(
                prefs, PreferenceKeys.TimerBeepPreferenceKey, R.string.preference_timer_beep,
                R.string.preference_timer_beep_summary, true,
            ),
        )
        items.add(
            toggleItem(
                prefs, PreferenceKeys.TimerSpeakPreferenceKey, R.string.preference_timer_speak,
                R.string.preference_timer_speak_summary, false,
            ),
        )
        items.add(
            choiceItem(
                prefs, PreferenceKeys.VolumeKeysPreferenceKey, R.string.preference_volume_keys,
                volumeKeysEntries, volumeKeysValues, "volume_take_photo",
            ),
        )
        val audioControl = prefs.getString(PreferenceKeys.AudioControlPreferenceKey, "none") ?: "none"
        items.add(
            choiceItem(
                prefs, PreferenceKeys.AudioControlPreferenceKey, R.string.preference_audio_control,
                audioControlEntries, audioControlValues, "none",
            ),
        )
        items.add(
            stepperItem(
                prefs, PreferenceKeys.AudioNoiseControlSensitivityPreferenceKey,
                R.string.preference_audio_noise_control_sensitivity,
                audioNoiseSensitivityEntries, audioNoiseSensitivityValues, "0",
                enabled = audioControl == "noise",
            ),
        )
        if (DeviceScanner.useAndroid12BluetoothPermissions()) {
            items.add(
                SettingsItem.Action(
                    SettingsAction(
                        "preference_screen_remote_control",
                        activity.getString(R.string.preference_screen_remote_control),
                        activity.getString(R.string.preference_enable_remote_summary),
                    ),
                ),
            )
        }
        items.add(
            choiceItem(
                prefs, PreferenceKeys.LockOrientationPreferenceKey, R.string.preference_lock_orientation,
                lockOrientationEntries, lockOrientationValues, "none",
            ),
        )
        val folder = saveLocationDisplay(prefs)
        val saveLocationSummary = activity.getString(R.string.preference_save_location_summary) +
            if (folder.isNotEmpty()) "\n$folder" else ""
        items.add(
            SettingsItem.Action(
                SettingsAction(
                    PreferenceKeys.SaveLocationPreferenceKey,
                    activity.getString(R.string.preference_save_location),
                    saveLocationSummary,
                ),
            ),
        )
        items.add(
            toggleItem(
                prefs, PreferenceKeys.UsingSAFPreferenceKey, R.string.preference_using_saf,
                R.string.preference_using_saf_summary, false,
            ),
        )
        items.add(
            textItem(
                prefs, PreferenceKeys.SavePhotoPrefixPreferenceKey, R.string.preference_save_photo_prefix,
                R.string.preference_save_photo_prefix_summary, "IMG_",
            ),
        )
        items.add(
            textItem(
                prefs, PreferenceKeys.SaveVideoPrefixPreferenceKey, R.string.preference_save_video_prefix,
                R.string.preference_save_video_prefix_summary, "VID_",
            ),
        )
        items.add(
            choiceItem(
                prefs, PreferenceKeys.SaveZuluTimePreferenceKey, R.string.preference_save_zulu_time,
                zuluTimeEntries, zuluTimeValues, "local",
            ),
        )
        items.add(
            toggleItem(
                prefs, PreferenceKeys.SaveIncludeMillisecondsPreferenceKey,
                R.string.preference_save_include_milliseconds,
                R.string.preference_save_include_milliseconds_summary, false,
            ),
        )
        items.add(
            toggleItem(
                prefs, PreferenceKeys.AllowHapticFeedbackPreferenceKey, R.string.preference_allow_haptic_feedback,
                R.string.preference_allow_haptic_feedback_summary, true,
            ),
        )
        items.add(
            toggleItem(
                prefs, PreferenceKeys.ShowWhenLockedPreferenceKey, R.string.preference_show_when_locked,
                R.string.preference_show_when_locked_summary, false,
            ),
        )
        items.add(
            toggleItem(
                prefs, PreferenceKeys.StartupFocusPreferenceKey, R.string.preference_startup_focus,
                R.string.preference_startup_focus_summary, true,
            ),
        )
        items.add(
            toggleItem(
                prefs, PreferenceKeys.AllowLongPressPreferenceKey, R.string.preference_allow_long_press,
                R.string.preference_allow_long_press_summary, true,
            ),
        )
        items.add(
            SettingsItem.Action(
                SettingsAction(
                    "preference_calibrate_level",
                    activity.getString(R.string.preference_calibrate_level),
                    activity.getString(R.string.preference_calibrate_level_summary),
                ),
            ),
        )
        items.add(SettingsItem.Section(activity.getString(R.string.preference_category_debugging)))
        items.add(
            choiceItem(
                prefs, PreferenceKeys.GalleryPreferenceKey, R.string.preference_gallery,
                galleryEntries, galleryValues, "preference_gallery_include_legacy",
            ),
        )
        return items
    }

    private fun buildRemoteItems(prefs: SharedPreferences): List<SettingsItem> {
        val items = ArrayList<SettingsItem>()
        val enabled = prefs.getBoolean(PreferenceKeys.EnableRemote, false)
        items.add(
            toggleItem(
                prefs, PreferenceKeys.EnableRemote, R.string.preference_enable_remote,
                R.string.preference_enable_remote_summary, false,
            ),
        )
        items.add(
            choiceItem(
                prefs, PreferenceKeys.RemoteType, R.string.preference_remote_type,
                remoteTypeEntries, remoteTypeValues, "preference_remote_type_kraken", enabled = enabled,
            ),
        )
        val remoteName = prefs.getString(PreferenceKeys.RemoteName, "none") ?: "none"
        items.add(
            SettingsItem.Action(
                SettingsAction(
                    PreferenceKeys.RemoteName,
                    activity.getString(R.string.preference_select_remote),
                    activity.getString(R.string.bluetooth_current_remote) + " " + remoteName,
                    enabled = enabled,
                ),
            ),
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            items.add(
                choiceItem(
                    prefs, PreferenceKeys.RemoteVideoMode, R.string.preference_remote_video_mode,
                    remoteVideoModeEntries, remoteVideoModeValues, "preference_remote_video_mode_standard",
                    enabled = enabled,
                ),
            )
        }
        items.add(
            toggleItem(
                prefs, PreferenceKeys.DimWhenDisconnectedPreferenceKey,
                R.string.preference_remote_disconnect_screen_dim,
                R.string.preference_remote_disconnect_screen_dim_summary, false, enabled = enabled,
            ),
        )
        items.add(
            toggleItem(
                prefs, PreferenceKeys.WaterType, R.string.preference_water_type,
                R.string.preference_water_type_summary, true, enabled = enabled,
            ),
        )
        return items
    }

    fun readState(): CameraScreenState {
        val context: Context = activity
        val controller = preview.getCameraController()
        val cameraReady = controller != null
        if (cameraReady) {
            cachedCameraId = preview.getCameraId()
            refreshCapabilities()
        }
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
        val physical = activity.getApplicationInterface().getCameraIdSPhysicalPref()
        val fpsValue = activity.getApplicationInterface().getVideoFPSPref()
        val videoHighSpeed = preview.fpsIsHighSpeed(fpsValue)
        val videoQualityKey = PreferenceKeys.getVideoQualityPreferenceKey(cachedCameraId, physical, videoHighSpeed)
        val videoFpsKey = PreferenceKeys.getVideoFPSPreferenceKey(cachedCameraId, physical)
        if (cameraReady) {
            refreshVideoCaches(fpsValue)
        }
        val videoResolutionIndex = videoResolutionIndexFor(sharedPrefs, videoQualityKey, cachedVideoQualityValues)
        val videoRecordAudio = sharedPrefs.getBoolean(PreferenceKeys.RecordAudioPreferenceKey, true)
        val videoStabilizationLabel = if (
            sharedPrefs.getBoolean(PreferenceKeys.VideoStabilizationPreferenceKey, false)
        ) "On" else "Off"
        val videoFormatPref = sharedPrefs.getString(
            PreferenceKeys.VideoFormatPreferenceKey, "preference_video_output_format_default",
        ) ?: "preference_video_output_format_default"
        val videoOutputFormatLabel = videoOutputFormatEntries.getOrNull(
            videoOutputFormatValues.indexOf(videoFormatPref),
        ) ?: videoFormatPref
        val videoMaxDurationPref = sharedPrefs.getString(
            PreferenceKeys.VideoMaxDurationPreferenceKey, "0",
        ) ?: "0"
        val videoMaxDurationLabel = if (videoMaxDurationPref == "0") {
            "unlimited"
        } else {
            videoMaxDurationEntries.getOrNull(videoMaxDurationValues.indexOf(videoMaxDurationPref))
                ?: videoMaxDurationPref
        }
        val photoItems = buildPhotoItems(sharedPrefs, cachedCameraId, physical)
        val videoItems = buildVideoItems(sharedPrefs, videoQualityKey, videoFpsKey, videoHighSpeed)
        val controlsItems = buildControlsItems(sharedPrefs)
        val remoteItems = buildRemoteItems(sharedPrefs)
        // Main-screen quick-controls strip: ordered shortcuts, capability-gated the same way as
        // the Preview/GUI settings that own them. Defaults show Histogram, Grid, Timer, Auto-level
        // and Focus peaking (where supported); Zebra and Location are opt-in.
        val quickControlsVisible = sharedPrefs.getBoolean(QUICK_CONTROLS_VISIBLE_KEY, true)
        val quickControlsCollapsed = sharedPrefs.getBoolean(QUICK_CONTROLS_COLLAPSED_KEY, false)
        val cameraControlsHidden = sharedPrefs.getBoolean(CAMERA_CONTROLS_HIDDEN_KEY, false)
        val landscapeRailLeft = sharedPrefs.getBoolean(LANDSCAPE_RAIL_LEFT_KEY, false)
        val histogramPref = sharedPrefs.getString(PreferenceKeys.HistogramPreferenceKey, HISTOGRAM_OFF)
            ?: HISTOGRAM_OFF
        val focusPeakingPref = sharedPrefs.getString(PreferenceKeys.FocusPeakingPreferenceKey, FOCUS_PEAKING_OFF)
            ?: FOCUS_PEAKING_OFF
        val zebraPref = sharedPrefs.getString(PreferenceKeys.ZebraStripesPreferenceKey, ZEBRA_OFF) ?: ZEBRA_OFF
        val autoStabilisePref = sharedPrefs.getBoolean(PreferenceKeys.AutoStabilisePreferenceKey, false)
        val quickControls = ArrayList<QuickControl>()
        val quickControlToggles = ArrayList<SettingsToggle>()
        quickControlToggles.add(
            SettingsToggle(
                key = QUICK_CONTROLS_VISIBLE_KEY,
                title = context.getString(R.string.ocui_quick_controls_show),
                summary = context.getString(R.string.ocui_quick_controls_show_summary),
                checked = quickControlsVisible,
            ),
        )
        fun addQuickControl(
            id: String,
            title: String,
            supported: Boolean,
            defaultEnabled: Boolean,
            active: Boolean,
            valueLabel: String? = null,
        ) {
            if (!supported) return
            val enabled = sharedPrefs.getBoolean(quickControlEnabledKey(id), defaultEnabled)
            quickControlToggles.add(
                SettingsToggle(
                    key = quickControlEnabledKey(id),
                    title = context.getString(R.string.ocui_quick_control_toggle_title, title),
                    summary = context.getString(R.string.ocui_quick_control_toggle_summary, title),
                    checked = enabled,
                ),
            )
            if (enabled) {
                quickControls.add(QuickControl(id, title, active, valueLabel))
            }
        }
        addQuickControl(
            QUICK_CONTROL_HISTOGRAM, context.getString(R.string.ocui_quick_control_histogram),
            supported = previewBitmaps,
            defaultEnabled = true,
            active = histogramPref != HISTOGRAM_OFF,
        )
        addQuickControl(
            QUICK_CONTROL_GRID, context.getString(R.string.ocui_quick_control_grid),
            supported = true,
            defaultEnabled = true,
            active = gridPref != GRID_NONE,
        )
        addQuickControl(
            QUICK_CONTROL_TIMER, context.getString(R.string.preference_timer),
            supported = true,
            defaultEnabled = true,
            active = timerPref != "0",
            valueLabel = if (timerPref != "0") timerEntries.getOrNull(timerIndex) else null,
        )
        addQuickControl(
            QUICK_CONTROL_AUTO_LEVEL, context.getString(R.string.preference_auto_stabilise),
            supported = activity.supportsAutoStabilise(),
            defaultEnabled = true,
            active = autoStabilisePref,
        )
        addQuickControl(
            QUICK_CONTROL_FOCUS_PEAKING, context.getString(R.string.preference_focus_peaking),
            supported = previewBitmaps,
            defaultEnabled = true,
            active = focusPeakingPref != FOCUS_PEAKING_OFF,
        )
        addQuickControl(
            QUICK_CONTROL_ZEBRA_STRIPES, context.getString(R.string.ocui_quick_control_zebra_stripes),
            supported = previewBitmaps,
            defaultEnabled = false,
            active = zebraPref != ZEBRA_OFF,
        )
        addQuickControl(
            QUICK_CONTROL_LOCATION, context.getString(R.string.ocui_quick_control_location),
            supported = true,
            defaultEnabled = false,
            active = locationEnabled,
        )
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
            videoResolutionEntries = cachedVideoQualityEntries,
            videoResolutionIndex = videoResolutionIndex,
            videoStabilizationLabel = videoStabilizationLabel,
            videoOutputFormatLabel = videoOutputFormatLabel,
            videoMaxDurationLabel = videoMaxDurationLabel,
            videoRecordAudio = videoRecordAudio,
            whiteBalanceEntries = whiteBalanceLabels,
            whiteBalanceIndex = whiteBalanceIndex,
            processingChoices = processingChoices,
            guiChoices = guiChoices,
            guiToggles = guiToggles,
            quickControlToggles = quickControlToggles,
            quickControlsVisible = quickControlsVisible,
            quickControlsCollapsed = quickControlsCollapsed,
            cameraControlsHidden = cameraControlsHidden,
            landscapeRailLeft = landscapeRailLeft,
            quickControls = quickControls,
            previewChoices = previewChoices,
            previewToggles = previewToggles,
            ghostImageAlpha = ghostImageAlpha,
            locationToggles = locationToggles,
            cameraApiChoice = cameraApiChoice,
            settingsSearchHistory = parseSettingsSearchHistory(
                sharedPrefs.getString(SETTINGS_SEARCH_HISTORY_KEY, null),
            ),
            photoItems = photoItems,
            videoItems = videoItems,
            controlsItems = controlsItems,
            remoteItems = remoteItems,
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
        if (next != current) selectTimer(next)
    }

    fun selectTimer(index: Int) {
        if (index !in timerValues.indices) return
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        prefs.edit().putString(PreferenceKeys.TimerPreferenceKey, timerValues[index]).apply()
    }

    fun stepRepeat(delta: Int) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        val current = repeatValues.indexOf(
            prefs.getString(PreferenceKeys.RepeatModePreferenceKey, "1") ?: "1",
        ).coerceAtLeast(0)
        val next = (current + delta).coerceIn(0, repeatValues.lastIndex)
        if (next != current) selectRepeat(next)
    }

    fun selectRepeat(index: Int) {
        if (index !in repeatValues.indices) return
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        prefs.edit().putString(PreferenceKeys.RepeatModePreferenceKey, repeatValues[index]).apply()
    }

    fun stepFocus(delta: Int) {
        val values = focusOptions(
            preview.isVideo(),
            activity.getApplicationInterface().getPhotoMode(),
        ).second
        if (values.isEmpty()) return
        val current = values.indexOf(preview.getCurrentFocusValue()).coerceAtLeast(0)
        val next = (current + delta).coerceIn(0, values.lastIndex)
        if (next != current) selectFocus(next)
    }

    fun selectFocus(index: Int) {
        val values = focusOptions(
            preview.isVideo(),
            activity.getApplicationInterface().getPhotoMode(),
        ).second
        if (index !in values.indices) return
        val value = values[index]
        if (value != preview.getCurrentFocusValue()) {
            preview.updateFocus(value, false, true)
        }
    }

    fun stepNrMode(delta: Int) {
        val app = activity.getApplicationInterface()
        val current = nrModeValues.indexOf(app.getNRMode()).coerceAtLeast(0)
        val next = (current + delta).coerceIn(0, nrModeValues.lastIndex)
        if (next != current) selectNrMode(next)
    }

    fun selectNrMode(index: Int) {
        if (index !in nrModeValues.indices) return
        val app = activity.getApplicationInterface()
        if (nrModeValues[index] == app.getNRMode()) return
        app.setNRMode(nrModeValues[index])
        preview.setupBurstMode()
    }

    private fun currentResolutionIndex(sizes: List<CameraController.Size>): Int {
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        val saved = parseResolution(prefs.getString(resolutionKey(), null))
        val current = preview.getCurrentPictureSize()
        var index = sizes.indexOfFirst { size ->
            saved != null && size.width == saved.first && size.height == saved.second
        }
        if (index < 0) {
            index = sizes.indexOfFirst { size ->
                current != null && size.width == current.width && size.height == current.height
            }
        }
        return if (index < 0) 0 else index
    }

    fun stepResolution(delta: Int) {
        val sizes = resolutionSizes()
        if (sizes.isEmpty()) return
        val index = currentResolutionIndex(sizes)
        val next = (index + delta).coerceIn(0, sizes.lastIndex)
        if (next != index) selectResolution(next)
    }

    fun selectResolution(index: Int) {
        val sizes = resolutionSizes()
        if (index !in sizes.indices) return
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        val key = resolutionKey()
        val size = sizes[index]
        prefs.edit().putString(key, "${size.width} ${size.height}").apply()
        resolutionHandler.removeCallbacks(resolutionApplyRunnable)
        resolutionHandler.postDelayed(
            resolutionApplyRunnable,
            if (activity.getApplicationInterface().isCameraExtensionPref()) 800L else 400L,
        )
    }

    /** Change video resolution from the main camera screen More sheet. */
    fun stepVideoResolution(delta: Int) {
        val values = cachedVideoQualityValues
        if (values.isEmpty()) return
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        val index = videoResolutionIndexFor(prefs, currentVideoQualityKey(), values)
        val next = (index + delta).coerceIn(0, values.lastIndex)
        if (next != index) selectVideoResolution(next)
    }

    fun selectVideoResolution(index: Int) {
        val values = cachedVideoQualityValues
        if (index !in values.indices) return
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        val key = currentVideoQualityKey()
        val current = videoResolutionIndexFor(prefs, key, values)
        if (index == current) return
        prefs.edit().putString(key, values[index]).apply()
        applyVideoPreferenceChange(key)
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
        val editor = prefs.edit().putString(key, value)
        // Remember the last non-off mode for the quick-controls strip one-tap toggles.
        when (key) {
            PreferenceKeys.HistogramPreferenceKey -> if (value != HISTOGRAM_OFF) {
                editor.putString(QUICK_HISTOGRAM_LAST_KEY, value)
            }
            PreferenceKeys.ZebraStripesPreferenceKey -> if (value != ZEBRA_OFF) {
                editor.putString(QUICK_ZEBRA_LAST_KEY, value)
            }
            PreferenceKeys.FocusPeakingPreferenceKey -> if (value != FOCUS_PEAKING_OFF) {
                editor.putString(QUICK_FOCUS_PEAKING_LAST_KEY, value)
            }
            PreferenceKeys.ShowGridPreferenceKey -> if (value != GRID_NONE) {
                editor.putString(QUICK_GRID_LAST_KEY, value)
            }
        }
        editor.apply()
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
        setGhostImageAlpha(current + delta * 5)
    }

    fun setGhostImageAlpha(value: Int) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        val next = value.coerceIn(5, 80)
        val current = (prefs.getString(PreferenceKeys.GhostImageAlphaPreferenceKey, "50") ?: "50")
            .toIntOrNull() ?: 50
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

    fun recordSettingsSearch(query: String) {
        val term = query.trim()
        if (term.isEmpty()) return
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        val existing = parseSettingsSearchHistory(prefs.getString(SETTINGS_SEARCH_HISTORY_KEY, null))
        val updated = (listOf(term) + existing.filterNot { it.equals(term, ignoreCase = true) })
            .take(MAX_SETTINGS_SEARCH_HISTORY)
        prefs.edit().putString(SETTINGS_SEARCH_HISTORY_KEY, updated.joinToString("\n")).apply()
    }

    fun clearSettingsSearchHistory() {
        PreferenceManager.getDefaultSharedPreferences(activity).edit()
            .remove(SETTINGS_SEARCH_HISTORY_KEY)
            .apply()
    }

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
                refreshUiForSettingsChange()
            }
        }
    }

    // ----- Compose-native Photo settings --------------------------------------------------

    private fun refreshUiForSettingsChange() {
        activity.getMainUI().getOnScreenIcons().updateOnScreenIcons()
        activity.getMainUI().layoutUI()
        activity.getApplicationInterface().getDrawPreview().updateSettings()
    }

    private fun currentListPreferenceIndex(
        prefs: SharedPreferences,
        key: String,
        values: List<String>,
        default: String,
    ): Int {
        if (values.isEmpty()) return -1
        val stored = prefs.getString(key, default) ?: default
        val index = values.indexOf(stored)
        return if (index < 0) values.indexOf(default).coerceAtLeast(0) else index
    }

    private fun setListPreferenceIndex(
        prefs: SharedPreferences,
        key: String,
        values: List<String>,
        default: String,
        targetIndex: Int,
    ): Boolean {
        if (targetIndex !in values.indices) return false
        val current = currentListPreferenceIndex(prefs, key, values, default)
        if (targetIndex == current) return false
        prefs.edit().putString(key, values[targetIndex]).apply()
        return true
    }

    private fun stepListPreference(
        prefs: SharedPreferences,
        key: String,
        values: List<String>,
        default: String,
        delta: Int,
    ): Boolean {
        val current = currentListPreferenceIndex(prefs, key, values, default)
        if (current < 0) return false
        val next = (current + delta).coerceIn(0, values.lastIndex)
        return setListPreferenceIndex(prefs, key, values, default, next)
    }

    fun setPhotoChoice(key: String, value: String) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        if (prefs.getString(key, null) == value) return
        prefs.edit().putString(key, value).apply()
        applyPhotoPreferenceChange(key)
    }

    fun setPhotoToggle(key: String, checked: Boolean) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        prefs.edit().putBoolean(key, checked).apply()
        applyPhotoPreferenceChange(key)
    }

    fun setPhotoText(key: String, text: String) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        if (prefs.getString(key, null) == text) return
        prefs.edit().putString(key, text).apply()
        refreshUiForSettingsChange()
    }

    fun stepPhotoStepper(key: String, delta: Int) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        val changed = when (key) {
            PreferenceKeys.QualityPreferenceKey -> stepListPreference(
                prefs, key, qualityValues, "90", delta,
            )
            PreferenceKeys.StampFontSizePreferenceKey -> stepListPreference(
                prefs, key, stampFontSizeValues, "12", delta,
            )
            else -> false
        }
        if (changed) applyPhotoPreferenceChange(key)
    }

    fun setPhotoStepperIndex(key: String, index: Int) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        val changed = when (key) {
            PreferenceKeys.QualityPreferenceKey -> setListPreferenceIndex(
                prefs, key, qualityValues, "90", index,
            )
            PreferenceKeys.StampFontSizePreferenceKey -> setListPreferenceIndex(
                prefs, key, stampFontSizeValues, "12", index,
            )
            else -> false
        }
        if (changed) applyPhotoPreferenceChange(key)
    }

    fun hasRawInfoBeenShown(): Boolean = PreferenceManager.getDefaultSharedPreferences(activity)
        .contains(PreferenceKeys.RawInfoPreferenceKey)

    fun markRawInfoShown() {
        PreferenceManager.getDefaultSharedPreferences(activity).edit()
            .putBoolean(PreferenceKeys.RawInfoPreferenceKey, true).apply()
    }

    private fun applyPhotoPreferenceChange(key: String) {
        val cameraUpdate = key.startsWith("camera_resolution_") ||
            key == "preference_resolution" ||
            key == PreferenceKeys.OptimiseFocusPreferenceKey ||
            key == PreferenceKeys.QualityPreferenceKey ||
            key == PreferenceKeys.ImageFormatPreferenceKey ||
            key == PreferenceKeys.RawPreferenceKey ||
            key == PreferenceKeys.AllowRawForExpoBracketingPreferenceKey ||
            key == PreferenceKeys.AllowRawForFocusBracketingPreferenceKey ||
            key == PreferenceKeys.HDRSaveExpoPreferenceKey ||
            key == PreferenceKeys.ExpoBracketingNImagesPreferenceKey ||
            key == PreferenceKeys.ExpoBracketingStopsPreferenceKey ||
            key == PreferenceKeys.Camera2FakeFlashPreferenceKey ||
            key == PreferenceKeys.Camera2DummyCaptureHackPreferenceKey ||
            key == PreferenceKeys.Camera2FastBurstPreferenceKey ||
            key == PreferenceKeys.Camera2PhotoVideoRecordingPreferenceKey
        val significant = key == PreferenceKeys.PreShotsPreferenceKey ||
            key == PreferenceKeys.NRSaveExpoPreferenceKey ||
            key == PreferenceKeys.PanoramaSaveExpoPreferenceKey ||
            key == PreferenceKeys.RemoveDeviceExifPreferenceKey
        refreshUiForSettingsChange()
        when {
            cameraUpdate -> activity.updateForSettings(true, "", true, false)
            significant -> activity.updateForSettings(false, "", true, false)
        }
    }

    // ----- Compose-native Video settings --------------------------------------------------

    fun setVideoChoice(key: String, value: String) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        if (prefs.getString(key, null) == value) return
        prefs.edit().putString(key, value).apply()
        applyVideoPreferenceChange(key)
    }

    fun setVideoToggle(key: String, checked: Boolean) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        prefs.edit().putBoolean(key, checked).apply()
        applyVideoPreferenceChange(key)
    }

    fun stepVideoStepper(key: String, delta: Int) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        val changed = if (key == PreferenceKeys.VideoProfileGammaPreferenceKey) {
            stepListPreference(prefs, key, videoProfileGammaValues, "2.2", delta)
        } else {
            false
        }
        if (changed) applyVideoPreferenceChange(key)
    }

    fun setVideoStepperIndex(key: String, index: Int) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        val changed = if (key == PreferenceKeys.VideoProfileGammaPreferenceKey) {
            setListPreferenceIndex(prefs, key, videoProfileGammaValues, "2.2", index)
        } else {
            false
        }
        if (changed) applyVideoPreferenceChange(key)
    }

    private fun applyVideoPreferenceChange(key: String) {
        val cameraUpdate = key.startsWith("video_quality_") ||
            key == "preference_video_quality" ||
            key == PreferenceKeys.VideoStabilizationPreferenceKey ||
            key == PreferenceKeys.VideoFormatPreferenceKey ||
            key == PreferenceKeys.VideoLogPreferenceKey ||
            key == PreferenceKeys.VideoProfileGammaPreferenceKey ||
            key == PreferenceKeys.VideoBitratePreferenceKey ||
            key.startsWith("preference_video_fps") ||
            key == PreferenceKeys.ForceVideo4KPreferenceKey
        val significant = key == PreferenceKeys.VideoMaxDurationPreferenceKey ||
            key == PreferenceKeys.VideoRestartPreferenceKey ||
            key == PreferenceKeys.VideoMaxFileSizePreferenceKey ||
            key == PreferenceKeys.VideoRestartMaxFileSizePreferenceKey
        refreshUiForSettingsChange()
        when {
            cameraUpdate -> activity.updateForSettings(true, "", true, false)
            significant -> activity.updateForSettings(false, "", true, false)
        }
    }

    // ----- Compose-native Camera controls settings ----------------------------------------

    fun setControlsChoice(key: String, value: String) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        if (prefs.getString(key, null) == value) return
        prefs.edit().putString(key, value).apply()
        applyControlsPreferenceChange(key)
    }

    fun setControlsToggle(key: String, checked: Boolean) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        if (key == PreferenceKeys.UsingSAFPreferenceKey) {
            if (checked) {
                activity.requestSafSaveLocation()
            } else {
                prefs.edit().putBoolean(key, false).apply()
                refreshUiForSettingsChange()
            }
            return
        }
        prefs.edit().putBoolean(key, checked).apply()
        applyControlsPreferenceChange(key)
    }

    fun setControlsText(key: String, text: String) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        if (prefs.getString(key, null) == text) return
        prefs.edit().putString(key, text).apply()
        refreshUiForSettingsChange()
    }

    fun stepControlsStepper(key: String, delta: Int) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        val changed = if (key == PreferenceKeys.AudioNoiseControlSensitivityPreferenceKey) {
            stepListPreference(prefs, key, audioNoiseSensitivityValues, "0", delta)
        } else {
            false
        }
        if (changed) applyControlsPreferenceChange(key)
    }

    fun setControlsStepperIndex(key: String, index: Int) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        val changed = if (key == PreferenceKeys.AudioNoiseControlSensitivityPreferenceKey) {
            setListPreferenceIndex(prefs, key, audioNoiseSensitivityValues, "0", index)
        } else {
            false
        }
        if (changed) applyControlsPreferenceChange(key)
    }

    fun openSaveLocationPicker() = activity.openSaveLocationPicker()

    fun calibrateLevelAngle() = activity.calibrateLevelAngle()

    fun resetLevelAngleCalibration() = activity.resetLevelAngleCalibration()

    private fun applyControlsPreferenceChange(key: String) {
        when (key) {
            PreferenceKeys.ShowWhenLockedPreferenceKey -> {
                activity.applyShowWhenLockedPreference()
                refreshUiForSettingsChange()
            }
            PreferenceKeys.LockOrientationPreferenceKey -> {
                activity.getPreview().setCameraDisplayOrientation()
                refreshUiForSettingsChange()
            }
            PreferenceKeys.AudioControlPreferenceKey -> {
                activity.stopAudioListeners()
                refreshUiForSettingsChange()
                activity.updateForSettings(false, "", true, false)
            }
            PreferenceKeys.GalleryPreferenceKey,
            PreferenceKeys.SaveIncludeMillisecondsPreferenceKey,
            PreferenceKeys.AllowHapticFeedbackPreferenceKey,
            PreferenceKeys.AllowLongPressPreferenceKey -> {
                refreshUiForSettingsChange()
                activity.updateForSettings(false, "", true, false)
            }
            else -> refreshUiForSettingsChange()
        }
    }

    // ----- Compose-native Bluetooth remote control settings -------------------------------

    fun setRemoteChoice(key: String, value: String) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        if (prefs.getString(key, null) == value) return
        prefs.edit().putString(key, value).apply()
        refreshUiForSettingsChange()
        if (key == PreferenceKeys.RemoteType) {
            activity.updateForSettings(false, "", true, false)
        }
    }

    fun setRemoteToggle(key: String, checked: Boolean) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        prefs.edit().putBoolean(key, checked).apply()
        when (key) {
            PreferenceKeys.EnableRemote -> {
                activity.getBluetoothRemoteControl().startRemoteControl()
                refreshUiForSettingsChange()
            }
            PreferenceKeys.WaterType -> {
                activity.updateWaterDensity()
                refreshUiForSettingsChange()
            }
            PreferenceKeys.DimWhenDisconnectedPreferenceKey -> {
                refreshUiForSettingsChange()
                activity.updateForSettings(false, "", true, false)
            }
            else -> refreshUiForSettingsChange()
        }
    }

    fun onRemoteAction(key: String) {
        if (key == PreferenceKeys.RemoteName) {
            activity.openRemoteDeviceScanner()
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
        if (next != current) selectWhiteBalance(next)
    }

    fun selectWhiteBalance(index: Int) {
        val (_, values) = whiteBalanceOptions()
        if (index !in values.indices) return
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        val value = values[index]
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
        if (next != current) selectGrid(next)
    }

    fun selectGrid(index: Int) {
        if (index !in gridValues.indices) return
        setPreviewChoice(PreferenceKeys.ShowGridPreferenceKey, gridValues[index])
    }

    // ----- Main-screen quick-controls strip ----------------------------------------------

    fun setQuickControlsVisible(visible: Boolean) {
        PreferenceManager.getDefaultSharedPreferences(activity).edit()
            .putBoolean(QUICK_CONTROLS_VISIBLE_KEY, visible)
            .apply()
    }

    fun setQuickControlsCollapsed(collapsed: Boolean) {
        PreferenceManager.getDefaultSharedPreferences(activity).edit()
            .putBoolean(QUICK_CONTROLS_COLLAPSED_KEY, collapsed)
            .apply()
    }

    fun setCameraControlsHidden(hidden: Boolean) {
        PreferenceManager.getDefaultSharedPreferences(activity).edit()
            .putBoolean(CAMERA_CONTROLS_HIDDEN_KEY, hidden)
            .apply()
    }

    fun setLandscapeRailLeft(left: Boolean) {
        PreferenceManager.getDefaultSharedPreferences(activity).edit()
            .putBoolean(LANDSCAPE_RAIL_LEFT_KEY, left)
            .apply()
    }

    fun setQuickControlToggle(key: String, checked: Boolean) {
        if (key != QUICK_CONTROLS_VISIBLE_KEY && !key.startsWith(QUICK_CONTROL_KEY_PREFIX)) return
        PreferenceManager.getDefaultSharedPreferences(activity).edit()
            .putBoolean(key, checked)
            .apply()
    }

    private fun lastQuickControlValue(
        prefs: SharedPreferences,
        lastKey: String,
        values: List<String>,
        offValue: String,
    ): String {
        val stored = prefs.getString(lastKey, null)
        if (stored != null && stored != offValue && stored in values) return stored
        return values.firstOrNull { it != offValue } ?: offValue
    }

    private fun toggleQuickOffValue(
        key: String,
        offValue: String,
        values: List<String>,
        lastKey: String,
    ) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        val current = prefs.getString(key, offValue) ?: offValue
        if (current == offValue) {
            setPreviewChoice(key, lastQuickControlValue(prefs, lastKey, values, offValue))
        } else {
            prefs.edit().putString(lastKey, current).apply()
            setPreviewChoice(key, offValue)
        }
    }

    /** One-tap action for a quick-controls strip chip (Timer opens a value picker in the UI). */
    fun toggleQuickControl(id: String) {
        when (id) {
            QUICK_CONTROL_HISTOGRAM -> toggleQuickOffValue(
                PreferenceKeys.HistogramPreferenceKey, HISTOGRAM_OFF, histogramValues, QUICK_HISTOGRAM_LAST_KEY,
            )
            QUICK_CONTROL_GRID -> {
                val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
                val current = prefs.getString(PreferenceKeys.ShowGridPreferenceKey, GRID_NONE) ?: GRID_NONE
                if (current == GRID_NONE) {
                    setPreviewChoice(
                        PreferenceKeys.ShowGridPreferenceKey,
                        lastQuickControlValue(prefs, QUICK_GRID_LAST_KEY, gridValues, GRID_NONE),
                    )
                } else {
                    prefs.edit().putString(QUICK_GRID_LAST_KEY, current).apply()
                    setPreviewChoice(PreferenceKeys.ShowGridPreferenceKey, GRID_NONE)
                }
            }
            QUICK_CONTROL_AUTO_LEVEL -> toggleAutoStabilise()
            QUICK_CONTROL_FOCUS_PEAKING -> toggleQuickOffValue(
                PreferenceKeys.FocusPeakingPreferenceKey, FOCUS_PEAKING_OFF,
                focusPeakingValues, QUICK_FOCUS_PEAKING_LAST_KEY,
            )
            QUICK_CONTROL_ZEBRA_STRIPES -> toggleQuickOffValue(
                PreferenceKeys.ZebraStripesPreferenceKey, ZEBRA_OFF,
                zebraStripesValues, QUICK_ZEBRA_LAST_KEY,
            )
            QUICK_CONTROL_LOCATION -> {
                val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
                setLocationToggle(
                    PreferenceKeys.LocationPreferenceKey,
                    !prefs.getBoolean(PreferenceKeys.LocationPreferenceKey, false),
                )
            }
        }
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
