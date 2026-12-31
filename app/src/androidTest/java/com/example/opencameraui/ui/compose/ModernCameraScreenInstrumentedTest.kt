package com.example.opencameraui.ui.compose

import android.os.ParcelFileDescriptor
import android.preference.PreferenceManager
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.opencameraui.capture.CaptureFormat
import com.example.opencameraui.ui.CaptureFormatControlView
import com.example.opencameraui.ui.ShutterPriorityControlView
import net.sourceforge.opencamera.MainActivity
import net.sourceforge.opencamera.R
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream

/** On-device tests for the modern Compose camera screen layered over Open Camera's Preview. */
@RunWith(AndroidJUnit4::class)
class ModernCameraScreenInstrumentedTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private val activity: MainActivity
        get() = composeRule.activity

    private fun prefs() = PreferenceManager.getDefaultSharedPreferences(activity.applicationContext)

    private fun previewReady(): Boolean {
        val preview = activity.getPreview() ?: return false
        return preview.isPreviewStarted() && preview.getCameraController() != null
    }

    private fun waitPreview() {
        composeRule.waitUntil(25_000) { previewReady() }
    }

    private fun waitNode(tag: String) {
        composeRule.waitUntil(8_000) {
            composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun waitNoNode(tag: String) {
        composeRule.waitUntil(8_000) {
            composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isEmpty()
        }
    }

    private fun waitEnabled(tag: String) {
        composeRule.waitUntil(8_000) {
            composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().firstOrNull()?.let {
                it.config.getOrNull(SemanticsProperties.Disabled) == null
            } == true
        }
    }

    private fun waitSelected(tag: String, selected: Boolean) {
        composeRule.waitUntil(8_000) {
            composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().firstOrNull()
                ?.config?.getOrNull(SemanticsProperties.Selected) == selected
        }
    }

    private fun waitDescription(tag: String, expected: String) {
        composeRule.waitUntil(8_000) {
            composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().firstOrNull()
                ?.config?.getOrNull(SemanticsProperties.ContentDescription)
                ?.any { it == expected } == true
        }
    }

    private fun quickControlPrefKeys(): List<String> = listOf(
        quickControlEnabledKey(QUICK_CONTROL_HISTOGRAM),
        quickControlEnabledKey(QUICK_CONTROL_GRID),
        quickControlEnabledKey(QUICK_CONTROL_TIMER),
        quickControlEnabledKey(QUICK_CONTROL_AUTO_LEVEL),
        quickControlEnabledKey(QUICK_CONTROL_FOCUS_PEAKING),
        quickControlEnabledKey(QUICK_CONTROL_ZEBRA_STRIPES),
        quickControlEnabledKey(QUICK_CONTROL_LOCATION),
    )

    private fun normalizeState() {
        composeRule.waitUntil(25_000) {
            activity.getPreview()?.getCameraController() != null
        }
        composeRule.runOnUiThread {
            val preview = activity.getPreview()
            if (preview.isVideo() && !preview.isVideoRecording()) {
                activity.clickedSwitchVideo(null)
            }
        }
        Thread.sleep(1800)
        composeRule.waitUntil(25_000) {
            val preview = activity.getPreview()
            preview != null && !preview.isVideo() && preview.getCameraController() != null
        }
        composeRule.runOnUiThread {
            activity.userSwitchToCamera(0, null)
        }
        waitPreview()
        waitNode("shutter")
        composeRule.runOnUiThread {
            activity.findViewById<ShutterPriorityControlView>(R.id.shutter_priority_control).selectAuto()
            activity.resetQuickBackLenses()
            activity.findViewById<CaptureFormatControlView>(R.id.capture_format_control)
                .selectFormat(CaptureFormat.JPG)
        }
        Thread.sleep(1600)
        waitPreview()
        waitNode("exposure_panel")
        waitNode("format_cycle")
        waitNode("quick_lens_pill")
        // The flash pill only exists once the polled preview state reports flash support for the
        // reopened back camera; without this wait the first assertion can race reconfiguration.
        waitNode("modern_flash")
    }

    private fun waitThumbnailTargetMatchesGallery() {
        val galleryCenter = composeRule.onNodeWithTag("gallery").fetchSemanticsNode().boundsInWindow.center
        composeRule.waitUntil(6_000) {
            val drawPreview = activity.getApplicationInterface().drawPreview
            drawPreview.modernThumbnailAnimationTargetSize > 0f &&
                kotlin.math.abs(drawPreview.modernThumbnailAnimationTargetX - galleryCenter.x) < 16f &&
                kotlin.math.abs(drawPreview.modernThumbnailAnimationTargetY - galleryCenter.y) < 16f
        }
    }

    @Test
    fun modernControlsDriveLensSheetExposureSheetAndPopup() {
        normalizeState()

        // Camera-facing controls are all present over the real preview.
        composeRule.onNodeWithTag("modern_flash").assertExists()
        composeRule.onNodeWithTag("mode_photo").assertExists()
        composeRule.onNodeWithTag("mode_video").assertExists()
        composeRule.onNodeWithTag("modern_more").assertExists()
        composeRule.onNodeWithTag("modern_settings").assertExists()
        composeRule.onNodeWithTag("gallery").assertExists()
        composeRule.onNodeWithTag("switch_camera").assertExists()
        composeRule.onNodeWithText("0.6x").assertExists()
        composeRule.onNodeWithText("1x").assertExists()
        composeRule.onNodeWithText("3x").assertExists()
        composeRule.onNodeWithTag("format_cycle").assertExists()
        // The Compose HUD pill is shown for the default legacy HUD preferences (time, battery, storage).
        waitNode("camera_hud")
        // Thumbnail animation target follows the Compose gallery button (bottom-left).
        waitThumbnailTargetMatchesGallery()

        // Long-press on the top format pill opens the three-option dialog.
        composeRule.onNodeWithTag("format_cycle").performTouchInput { longClick() }
        waitNode("format_sheet")
        composeRule.onNodeWithTag("format_option_JPG").assertExists()
        composeRule.onNodeWithTag("format_option_RAW").assertExists()
        composeRule.onNodeWithTag("format_option_JPG_RAW").assertExists()
        composeRule.onNodeWithTag("sheet_done").performClick()
        waitNoNode("format_sheet")
        waitNode("format_cycle")

        // Quick-lens sheet: hide 3x, reset all, close.
        composeRule.onNodeWithText("Edit").performClick()
        waitNode("lens_sheet")
        composeRule.onNodeWithTag("lens_row_5").assertExists()
        composeRule.onNodeWithTag("lens_row_5").performClick()
        composeRule.waitUntil(8_000) {
            activity.getQuickBackLenses().map { it.physicalId } == listOf("3", "2")
        }
        composeRule.onNodeWithTag("lens_reset").performClick()
        composeRule.waitUntil(8_000) {
            activity.getQuickBackLenses().map { it.physicalId } == listOf("3", "2", "5")
        }
        composeRule.onNodeWithTag("sheet_done").performClick()
        waitNoNode("lens_sheet")
        waitNode("quick_lens_pill")

        // Exposure sliders are always visible in the viewfinder (no sheet).
        composeRule.onNodeWithTag("exposure_panel").assertExists()
        composeRule.onNodeWithTag("shutter_slider").assertExists()
        composeRule.onNodeWithTag("iso_slider").assertExists()
        composeRule.onNodeWithTag("shutter_auto").assertExists()
        composeRule.onNodeWithTag("iso_auto").assertExists()
        composeRule.onNodeWithTag("shutter_slider").performTouchInput {
            swipe(start = centerRight, end = center, durationMillis = 350)
        }
        composeRule.waitUntil(8_000) {
            !prefs().getBoolean("preference_exposure_auto_shutter", true)
        }
        composeRule.waitUntil(12_000) {
            val preview = activity.getPreview()
            preview.isShutterPriorityActive() || preview.isShutterPriorityWaitingForBaseline()
        }
        waitEnabled("shutter_auto")
        composeRule.onNodeWithTag("shutter_auto").performClick()
        composeRule.waitUntil(8_000) {
            prefs().getBoolean("preference_exposure_auto_shutter", true) &&
                prefs().getBoolean("preference_exposure_auto_iso", true)
        }

        // ISO AUTO toggle seeds manual ISO (ISO priority) and toggling again restores Auto.
        composeRule.onNodeWithTag("iso_auto").performClick()
        composeRule.waitUntil(8_000) {
            !prefs().getBoolean("preference_exposure_auto_iso", true) &&
                prefs().getBoolean("preference_exposure_auto_shutter", true)
        }
        composeRule.waitUntil(12_000) {
            val preview = activity.getPreview()
            preview.isIsoPriorityActive() || preview.isIsoPriorityWaitingForBaseline()
        }
        composeRule.onNodeWithTag("iso_auto").performClick()
        composeRule.waitUntil(8_000) {
            prefs().getBoolean("preference_exposure_auto_iso", true) &&
                prefs().getBoolean("preference_exposure_auto_shutter", true)
        }
        waitNode("exposure_panel")

        // More opens the Compose quick-options sheet with photo mode, timer, grid, auto-level
        // and an All settings shortcut.
        composeRule.onNodeWithTag("modern_more").performClick()
        waitNode("more_sheet")
        composeRule.onNodeWithTag("photo_mode_std").assertExists()
        composeRule.onNodeWithContentDescription("Standard: Standard single photo").assertExists()
        // The info button opens the help sheet explaining each photo mode; Done closes it.
        composeRule.onNodeWithTag("photo_mode_help").performClick()
        waitNode("photo_mode_help_sheet")
        composeRule.onNodeWithTag("photo_mode_help_row_std").assertExists()
        composeRule.onNodeWithText("Standard single photo").assertExists()
        composeRule.onNodeWithTag("photo_mode_help_done").performClick()
        waitNoNode("photo_mode_help_sheet")
        waitNode("more_sheet")
        composeRule.onNodeWithTag("resolution_next").performScrollTo().assertExists()
        composeRule.onNodeWithTag("timer_next").assertExists()
        composeRule.onNodeWithTag("focus_next").performScrollTo().assertExists()
        composeRule.onNodeWithTag("grid_next").assertExists()
        composeRule.onNodeWithTag("more_all_settings").assertExists()
        val timerBefore = prefs().getString("preference_timer", "0")
        composeRule.onNodeWithTag("timer_next").performScrollTo().performClick()
        composeRule.waitUntil(8_000) {
            prefs().getString("preference_timer", "0") != timerBefore
        }
        waitEnabled("timer_prev")
        composeRule.onNodeWithTag("timer_prev").performScrollTo().performClick()
        composeRule.waitUntil(8_000) {
            prefs().getString("preference_timer", "0") == timerBefore
        }
        // Tapping the value opens the full list; selecting an option applies it directly.
        composeRule.onNodeWithTag("timer_value").performScrollTo().performClick()
        waitNode("timer_picker")
        composeRule.onNodeWithTag("timer_option_2").performClick()
        composeRule.waitUntil(8_000) {
            prefs().getString("preference_timer", "0") == "2"
        }
        waitNoNode("timer_picker")
        composeRule.waitUntil(8_000) {
            composeRule.onAllNodesWithTag("timer_value").fetchSemanticsNodes().firstOrNull()
                ?.config?.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text == "2s"
        }
        composeRule.onNodeWithTag("timer_value").performScrollTo().performClick()
        waitNode("timer_picker")
        val timerValues = listOf("0", "1", "2", "3", "5", "10", "15", "20", "30", "60", "120", "300")
        val restoreIndex = timerValues.indexOf(timerBefore).coerceAtLeast(0)
        composeRule.onNodeWithTag("timer_option_$restoreIndex").performClick()
        composeRule.waitUntil(8_000) {
            prefs().getString("preference_timer", "0") == timerBefore
        }
        waitNoNode("timer_picker")
        if (composeRule.onAllNodesWithTag("repeat_next").fetchSemanticsNodes().isNotEmpty()) {
            val repeatBefore = prefs().getString("preference_burst_mode", "1")
            composeRule.onNodeWithTag("repeat_next").performScrollTo().performClick()
            composeRule.waitUntil(8_000) {
                prefs().getString("preference_burst_mode", "1") != repeatBefore
            }
            waitEnabled("repeat_prev")
            composeRule.onNodeWithTag("repeat_prev").performScrollTo().performClick()
            composeRule.waitUntil(8_000) {
                prefs().getString("preference_burst_mode", "1") == repeatBefore
            }
        }
        val gridBefore = prefs().getString("preference_grid", "preference_grid_none")
        composeRule.onNodeWithTag("grid_next").performScrollTo().performClick()
        composeRule.waitUntil(8_000) {
            prefs().getString("preference_grid", "preference_grid_none") != gridBefore
        }
        waitEnabled("grid_prev")
        composeRule.onNodeWithTag("grid_prev").performScrollTo().performClick()
        composeRule.waitUntil(8_000) {
            prefs().getString("preference_grid", "preference_grid_none") == gridBefore
        }
        if (composeRule.onAllNodesWithTag("more_auto_level").fetchSemanticsNodes().isNotEmpty()) {
            val autoBefore = prefs().getBoolean("preference_auto_stabilise", false)
            composeRule.onNodeWithTag("more_auto_level").performScrollTo().performClick()
            composeRule.waitUntil(8_000) {
                prefs().getBoolean("preference_auto_stabilise", false) != autoBefore
            }
            composeRule.onNodeWithTag("more_auto_level").performScrollTo().performClick()
            composeRule.waitUntil(8_000) {
                prefs().getBoolean("preference_auto_stabilise", false) == autoBefore
            }
        }
        composeRule.onNodeWithTag("sheet_done").performScrollTo().performClick()
        waitNoNode("more_sheet")
        waitNode("modern_more")
    }

    @Test
    fun settingsHubOpensLegacyCategoriesAndReturnsToCamera() {
        normalizeState()

        // Settings opens the Compose hub instead of the legacy preference list directly.
        composeRule.onNodeWithTag("modern_settings").performClick()
        waitNode("settings_hub")
        val categories = listOf(
            "settings_item_photo",
            "settings_item_video",
            "settings_item_controls",
            "settings_item_preview",
            "settings_item_gui",
            "settings_item_location",
            "settings_item_processing",
            "settings_item_manager",
            "settings_item_licences",
            "settings_item_legacy",
        )
        categories.forEach { tag ->
            composeRule.onNodeWithTag(tag).performScrollTo().assertExists()
        }

        // Settings search finds settings across categories, shows breadcrumbs, and opens the result.
        composeRule.onNodeWithTag("settings_search").performTextInput("shutter sound")
        waitNode("settings_search_result_controls_preference_shutter_sound")
        composeRule.onNodeWithContentDescription("Shutter sound. Settings › Camera controls").assertExists()
        composeRule.onNodeWithTag("settings_search_result_controls_preference_shutter_sound")
            .performScrollTo().performClick()
        waitNode("settings_controls")
        composeRule.onNodeWithTag("settings_back").performScrollTo().performClick()
        waitNoNode("settings_controls")
        waitNode("settings_hub")

        // Tapping the search bar shows previous searches; choosing one reruns it.
        composeRule.onNodeWithTag("settings_search").performClick()
        waitNode("settings_search_history_0")
        Thread.sleep(400) // let the IME settle after focusing the field
        composeRule.onNodeWithContentDescription("shutter sound").assertExists()
        composeRule.onNodeWithTag("settings_search_history_0")
            .performSemanticsAction(SemanticsActions.OnClick)
        waitNode("settings_search_result_controls_preference_shutter_sound")
        composeRule.onNodeWithTag("settings_search_clear").performClick()
        waitNoNode("settings_search_result_controls_preference_shutter_sound")
        composeRule.onNodeWithTag("settings_search").performClick()
        waitNode("settings_search_history_clear")
        Thread.sleep(400)
        composeRule.onNodeWithTag("settings_search_history_clear")
            .performSemanticsAction(SemanticsActions.OnClick)
        waitNoNode("settings_search_history_0")

        // A search result jumps to that section on the category page instead of the top.
        composeRule.onNodeWithTag("settings_search").performClick()
        composeRule.onNodeWithTag("settings_search").performTextInput("histogram")
        waitNode("settings_search_result_preview_preference_histogram")
        composeRule.onNodeWithTag("settings_search_result_preview_preference_histogram")
            .performScrollTo().performClick()
        waitNode("settings_preview")
        composeRule.waitUntil(8_000) {
            try {
                composeRule.onNodeWithText("Show a histogram").assertIsDisplayed()
                true
            } catch (e: AssertionError) {
                false
            }
        }
        composeRule.onNodeWithTag("settings_back").performScrollTo().performClick()
        waitNoNode("settings_preview")
        waitNode("settings_hub")
        composeRule.onNodeWithTag("settings_search").performClick()
        waitNode("settings_search_history_0")
        Thread.sleep(400)
        composeRule.onNodeWithTag("settings_search_history_clear")
            .performSemanticsAction(SemanticsActions.OnClick)
        waitNoNode("settings_search_history_0")

        // Duplicate setting names show distinct breadcrumbs (Preview vs Main screen More options).
        composeRule.onNodeWithTag("settings_search").performClick()
        composeRule.onNodeWithTag("settings_search").performTextInput("grid")
        waitNode("settings_search_result_preview_preference_grid")
        waitNode("settings_search_result_more_grid")
        composeRule.onNodeWithContentDescription("Show a grid. Settings › Preview › GUIDES, HUD AND OVERLAYS")
            .assertExists()
        composeRule.onNodeWithContentDescription("Show a grid. Main screen › More options").assertExists()
        composeRule.onNodeWithTag("settings_search_clear").performClick()
        waitNoNode("settings_search_result_more_grid")
        composeRule.onNodeWithTag("settings_item_photo").performScrollTo().assertExists()

        // Photo is Compose-native: open it in place, check representative rows, Back to hub.
        composeRule.onNodeWithTag("settings_item_photo").performScrollTo().performClick()
        waitNode("settings_photo")
        composeRule.onNodeWithTag("photo_choice_preference_image_format_preference_image_format_jpeg").assertExists()
        // Choice-card titles must sit above their option cards, not overlap them.
        composeRule.onNodeWithTag("photo_choice_preference_image_format_preference_image_format_jpeg")
            .performScrollTo()
        val imageFormatTitle = composeRule.onNodeWithText("Image format").fetchSemanticsNode().boundsInRoot
        val imageFormatOption = composeRule.onNodeWithTag(
            "photo_choice_preference_image_format_preference_image_format_jpeg",
        ).fetchSemanticsNode().boundsInRoot
        assertTrue(
            "Choice title should be above its options: title=$imageFormatTitle option=$imageFormatOption",
            imageFormatTitle.height > 0f && imageFormatOption.height > 0f &&
                imageFormatTitle.bottom <= imageFormatOption.top + 1f,
        )
        composeRule.onNodeWithTag("photo_step_preference_quality_next").performScrollTo().assertExists()
        composeRule.onNodeWithTag("photo_step_preference_quality_value").performScrollTo().performClick()
        waitNode("photo_step_preference_quality_picker")
        composeRule.onNodeWithTag("photo_step_preference_quality_picker_close").performClick()
        waitNoNode("photo_step_preference_quality_picker")
        composeRule.onNodeWithTag("photo_text_preference_exif_artist").performScrollTo().assertExists()
        composeRule.onNodeWithTag("settings_back").performScrollTo().performClick()
        waitNoNode("settings_photo")
        waitNode("settings_hub")

        // Video is Compose-native too.
        composeRule.onNodeWithTag("settings_item_video").performScrollTo().performClick()
        waitNode("settings_video")
        composeRule.onNodeWithTag("video_choice_preference_video_output_format_preference_video_output_format_default").assertExists()
        composeRule.onNodeWithTag("video_toggle_preference_record_audio").performScrollTo().assertExists()
        composeRule.onNodeWithTag("settings_back").performScrollTo().performClick()
        waitNoNode("settings_video")
        waitNode("settings_hub")

        // Camera controls and the nested Bluetooth remote control screen are Compose-native;
        // Back from remote returns to Camera controls, then Back returns to the hub.
        composeRule.onNodeWithTag("settings_item_controls").performScrollTo().performClick()
        waitNode("settings_controls")
        composeRule.onNodeWithTag("controls_toggle_preference_pause_preview").assertExists()
        composeRule.onNodeWithTag("controls_action_preference_save_location").performScrollTo().assertExists()
        composeRule.onNodeWithTag("controls_action_preference_screen_remote_control").performScrollTo().performClick()
        waitNode("settings_remote_control")
        composeRule.onNodeWithTag("remote_toggle_preference_enable_remote").assertExists()
        composeRule.runOnUiThread { activity.onBackPressedDispatcher.onBackPressed() }
        waitNoNode("settings_remote_control")
        waitNode("settings_controls")
        composeRule.onNodeWithTag("settings_back").performScrollTo().performClick()
        waitNoNode("settings_controls")
        waitNode("settings_hub")

        // Processing is Compose-native: it opens in place and Back returns to the settings hub.
        composeRule.onNodeWithTag("settings_item_processing").performScrollTo().performClick()
        waitNode("settings_processing")
        composeRule.onNodeWithTag("settings_back").performScrollTo().performClick()
        waitNoNode("settings_processing")
        waitNode("settings_hub")

        // On-screen GUI is Compose-native too: open it, round-trip a harmless toggle, Back to hub.
        composeRule.onNodeWithTag("settings_item_gui").performScrollTo().performClick()
        waitNode("settings_gui")
        val whatsNewBefore = prefs().getBoolean("preference_show_whats_new", true)
        composeRule.onNodeWithTag("gui_toggle_preference_show_whats_new").performScrollTo().assertExists()
        composeRule.onNodeWithTag("gui_toggle_preference_show_whats_new").performScrollTo().performClick()
        composeRule.waitUntil(8_000) {
            prefs().getBoolean("preference_show_whats_new", true) != whatsNewBefore
        }
        // Wait for the 110 ms bridge poll to refresh the Compose state before clicking again,
        // otherwise the second click would resend the same value from the stale checked state.
        composeRule.waitUntil(8_000) {
            composeRule.onAllNodesWithTag("gui_toggle_preference_show_whats_new")
                .fetchSemanticsNodes().firstOrNull()
                ?.config?.getOrNull(SemanticsProperties.Selected) == !whatsNewBefore
        }
        composeRule.onNodeWithTag("gui_toggle_preference_show_whats_new").performScrollTo().performClick()
        composeRule.waitUntil(8_000) {
            prefs().getBoolean("preference_show_whats_new", true) == whatsNewBefore
        }
        composeRule.waitUntil(8_000) {
            composeRule.onAllNodesWithTag("gui_toggle_preference_show_whats_new")
                .fetchSemanticsNodes().firstOrNull()
                ?.config?.getOrNull(SemanticsProperties.Selected) == whatsNewBefore
        }
        composeRule.onNodeWithTag("settings_back").performScrollTo().performClick()
        waitNoNode("settings_gui")
        waitNode("settings_hub")

        // Camera preview is Compose-native too: open it, check a few controls, Back to hub.
        composeRule.onNodeWithTag("settings_item_preview").performScrollTo().performClick()
        waitNode("settings_preview")
        composeRule.onNodeWithTag("preview_ghost_alpha_next").performScrollTo().assertExists()
        composeRule.onNodeWithTag("preview_ghost_alpha_value").performScrollTo().performClick()
        waitNode("preview_ghost_alpha_picker")
        composeRule.onNodeWithTag("preview_ghost_alpha_picker_close").performClick()
        waitNoNode("preview_ghost_alpha_picker")
        composeRule.onNodeWithTag("preview_toggle_preference_thumbnail_animation").performScrollTo().assertExists()
        composeRule.onNodeWithTag("settings_back").performScrollTo().performClick()
        waitNoNode("settings_preview")
        waitNode("settings_hub")

        // Location is Compose-native too: open it, check its toggle rows, Back to hub.
        composeRule.onNodeWithTag("settings_item_location").performScrollTo().performClick()
        waitNode("settings_location")
        composeRule.onNodeWithTag("location_toggle_preference_location").assertExists()
        composeRule.onNodeWithTag("location_toggle_preference_require_location").assertExists()
        composeRule.onNodeWithTag("settings_back").performScrollTo().performClick()
        waitNoNode("settings_location")
        waitNode("settings_hub")

        // Settings manager, Licences and About & misc are Compose-native too.
        composeRule.onNodeWithTag("settings_item_manager").performScrollTo().performClick()
        waitNode("settings_manager")
        composeRule.onNodeWithTag("settings_manager_action_preference_save_settings").assertExists()
        composeRule.onNodeWithTag("settings_back").performScrollTo().performClick()
        waitNoNode("settings_manager")
        waitNode("settings_hub")
        composeRule.onNodeWithTag("settings_item_licences").performScrollTo().performClick()
        waitNode("settings_licences")
        composeRule.onNodeWithTag("licences_row_preference_licence_open_camera").assertExists()
        composeRule.onNodeWithTag("settings_back").performScrollTo().performClick()
        waitNoNode("settings_licences")
        waitNode("settings_hub")

        // Back inside the hub returns to the camera without opening any legacy screen.
        composeRule.onNodeWithTag("settings_back").performScrollTo().performClick()
        waitNoNode("settings_hub")
        waitNode("modern_more")
        composeRule.waitUntil(25_000) { previewReady() }

        // "About & misc" replaces the legacy root settings list with a Compose screen.
        composeRule.onNodeWithTag("modern_settings").performClick()
        waitNode("settings_hub")
        composeRule.onNodeWithTag("settings_item_legacy").performScrollTo().performClick()
        waitNode("settings_misc")
        composeRule.onNodeWithTag("misc_action_preference_online_help").assertExists()
        composeRule.onNodeWithTag("misc_action_preference_about").assertExists()
        // System Back closes About & misc and returns to the settings hub (not the camera).
        composeRule.runOnUiThread { activity.onBackPressedDispatcher.onBackPressed() }
        waitNoNode("settings_misc")
        waitNode("settings_hub")
        composeRule.onNodeWithTag("settings_back").performScrollTo().performClick()
        waitNoNode("settings_hub")
        waitNode("modern_more")
        composeRule.waitUntil(25_000) { previewReady() }
    }

    @Test
    fun modernControlsSwitchFormatLensCameraVideoAndCapture() {
        normalizeState()
        val before = captureFiles()
        var created: Set<String> = emptySet()
        try {
            // Top format pill cycles JPG -> RAW -> JPG+RAW -> JPG on tap.
            composeRule.onNodeWithTag("format_cycle").performClick()
            composeRule.waitUntil(10_000) {
                prefs().getString(CaptureFormat.PREF_KEY, "") == "preference_raw_only"
            }
            waitPreview()
            composeRule.waitUntil(8_000) {
                activity.findViewById<CaptureFormatControlView>(R.id.capture_format_control)
                    .getEffectiveFormat() == CaptureFormat.RAW
            }
            Thread.sleep(1300)
            composeRule.onNodeWithTag("format_cycle").performClick()
            composeRule.waitUntil(10_000) {
                prefs().getString(CaptureFormat.PREF_KEY, "") == "preference_raw_yes"
            }
            composeRule.waitUntil(8_000) {
                activity.findViewById<CaptureFormatControlView>(R.id.capture_format_control)
                    .getEffectiveFormat() == CaptureFormat.JPG_RAW
            }
            composeRule.onNodeWithTag("format_cycle").performClick()
            composeRule.waitUntil(10_000) {
                prefs().getString(CaptureFormat.PREF_KEY, "") == "preference_raw_no"
            }
            Thread.sleep(1500)
            waitPreview()
            composeRule.onNodeWithTag("format_cycle").assertExists()

            // Quick lens switch 1x -> 0.6x -> 1x. The top format pill must stay visible while
            // the camera controller is torn down and reopened for the new lens.
            composeRule.onNodeWithText("0.6x").performClick()
            composeRule.onNodeWithTag("format_cycle").assertExists()
            composeRule.waitUntil(12_000) {
                previewReady() && activity.getSelectedBackLensId() == "3"
            }
            composeRule.onNodeWithTag("format_cycle").assertExists()
            Thread.sleep(500)
            composeRule.onNodeWithText("1x").performClick()
            composeRule.waitUntil(12_000) {
                previewReady() && activity.getSelectedBackLensId() == "2"
            }
            Thread.sleep(500)

            // Capture through the Compose shutter in JPG mode.
            Thread.sleep(350)
            waitEnabled("shutter")
            composeRule.onNodeWithTag("shutter").performClick()
            composeRule.waitUntil(20_000) {
                captureFiles().minus(before).isNotEmpty()
            }
            created = captureFiles().minus(before)
            Thread.sleep(800)
            waitPreview()
            composeRule.waitUntil(8_000) {
                val p = activity.getPreview()
                !p.isTakingPhotoOrOnTimer() && previewReady()
            }

            // Video mode hides photo-only controls and shows the red record shutter.
            // Let Compose poll pick up the end of the capture before clicking the mode switch.
            Thread.sleep(450)
            waitEnabled("mode_video")
            composeRule.onNodeWithTag("mode_video").performClick()
            composeRule.waitUntil(12_000) {
                activity.getPreview().isVideo() && previewReady()
            }
            waitNoNode("quick_lens_pill")
            waitNoNode("format_cycle")
            waitNoNode("exposure_panel")
            waitNode("shutter")
            // Video resolution is available from the main screen More sheet in video mode;
            // tapping its value opens the full quality list.
            composeRule.onNodeWithTag("modern_more").performClick()
            waitNode("more_sheet")
            composeRule.onNodeWithTag("video_resolution_next").performScrollTo().assertExists()
            composeRule.onNodeWithTag("video_resolution_value").performScrollTo().performClick()
            waitNode("video_resolution_picker")
            composeRule.onNodeWithTag("video_resolution_picker_close").performClick()
            waitNoNode("video_resolution_picker")
            composeRule.onNodeWithTag("sheet_done").performScrollTo().performClick()
            waitNoNode("more_sheet")
            waitNode("modern_more")
            Thread.sleep(350)
            waitEnabled("mode_photo")
            composeRule.onNodeWithTag("mode_photo").performClick()
            composeRule.waitUntil(12_000) {
                !activity.getPreview().isVideo() && previewReady()
            }
            Thread.sleep(600)
            waitNode("format_cycle")
            waitNode("exposure_panel")
            waitNode("quick_lens_pill")

            // Front camera hides the rear-lens row; switching back restores it.
            composeRule.onNodeWithTag("switch_camera").performClick()
            composeRule.waitUntil(15_000) {
                previewReady() && activity.getSelectedBackLensId() == null
            }
            waitNoNode("quick_lens_pill")
            waitNode("switch_camera")
            composeRule.onNodeWithTag("switch_camera").performClick()
            composeRule.waitUntil(15_000) {
                previewReady() && activity.getSelectedBackLensId() != null
            }
            waitNode("quick_lens_pill")
        } finally {
            // Restore a neutral UI state and remove any capture created by this test.
            composeRule.runOnUiThread {
                val preview = activity.getPreview()
                if (preview.isVideo() && !preview.isVideoRecording()) {
                    activity.clickedSwitchVideo(null)
                }
                activity.findViewById<ShutterPriorityControlView>(R.id.shutter_priority_control).selectAuto()
                activity.resetQuickBackLenses()
                activity.findViewById<CaptureFormatControlView>(R.id.capture_format_control)
                    .selectFormat(CaptureFormat.JPG)
            }
            created.forEach { name -> deleteCapture(name) }
        }
    }

    @Test
    fun quickControlsStripTogglesCollapsesAndCustomizesFromGui() {
        normalizeState()
        // Use fresh-install defaults for the quick-controls strip so the assertions are stable.
        prefs().edit()
            .remove(QUICK_CONTROLS_VISIBLE_KEY)
            .remove(QUICK_CONTROLS_COLLAPSED_KEY)
            .remove(CAMERA_CONTROLS_HIDDEN_KEY)
            .putString("preference_histogram", "preference_histogram_off")
            .putString("preference_grid", "preference_grid_none")
            .putString("preference_timer", "0")
            .putBoolean("preference_auto_stabilise", false)
            .apply()
        for (key in quickControlPrefKeys()) prefs().edit().remove(key).apply()
        try {
            waitNode("quick_controls_strip")
            waitNode("quick_control_histogram")
            waitNode("quick_control_grid")
            waitNode("quick_control_timer")
            waitNoNode("quick_control_zebra_stripes")
            waitNoNode("quick_control_location")
            waitSelected("quick_control_histogram", false)
            waitSelected("quick_control_timer", false)
            waitDescription("quick_control_histogram", "Histogram, off")

            // Histogram chip toggles the existing preview preference live and remembers on/off.
            composeRule.onNodeWithTag("quick_control_histogram").performClick()
            composeRule.waitUntil(8_000) {
                prefs().getString("preference_histogram", "preference_histogram_off") != "preference_histogram_off"
            }
            waitSelected("quick_control_histogram", true)
            composeRule.onNodeWithTag("quick_control_histogram").performClick()
            composeRule.waitUntil(8_000) {
                prefs().getString("preference_histogram", "preference_histogram_off") == "preference_histogram_off"
            }
            waitSelected("quick_control_histogram", false)

            // Grid chip toggles grid on/off; long-press opens the full grid-style picker.
            composeRule.onNodeWithTag("quick_control_grid").performClick()
            composeRule.waitUntil(8_000) {
                prefs().getString("preference_grid", "preference_grid_none") != "preference_grid_none"
            }
            waitSelected("quick_control_grid", true)
            composeRule.onNodeWithTag("quick_control_grid").performClick()
            composeRule.waitUntil(8_000) {
                prefs().getString("preference_grid", "preference_grid_none") == "preference_grid_none"
            }
            waitSelected("quick_control_grid", false)
            composeRule.onNodeWithTag("quick_control_grid").performTouchInput { longClick() }
            waitNode("quick_grid_picker")
            composeRule.onNodeWithTag("quick_grid_picker_close").performClick()
            waitNoNode("quick_grid_picker")

            // Timer chip shows its current value and opens the value picker.
            composeRule.onNodeWithTag("quick_control_timer").performClick()
            waitNode("quick_timer_picker")
            composeRule.onNodeWithTag("quick_timer_option_2").performClick()
            composeRule.waitUntil(8_000) { prefs().getString("preference_timer", "0") == "2" }
            waitNoNode("quick_timer_picker")
            waitSelected("quick_control_timer", true)
            waitDescription("quick_control_timer", "Timer · 2s, tap to change")
            composeRule.onNodeWithTag("quick_control_timer").performClick()
            waitNode("quick_timer_picker")
            composeRule.onNodeWithTag("quick_timer_option_0").performClick()
            composeRule.waitUntil(8_000) { prefs().getString("preference_timer", "0") == "0" }
            waitNoNode("quick_timer_picker")
            waitSelected("quick_control_timer", false)

            // Auto-level chip toggles the shared auto-stabilise preference. It sits further along
            // the horizontal rail, so invoke its semantics click directly.
            if (composeRule.onAllNodesWithTag("quick_control_auto_level").fetchSemanticsNodes().isNotEmpty()) {
                composeRule.onNodeWithTag("quick_control_auto_level")
                    .performSemanticsAction(SemanticsActions.OnClick)
                composeRule.waitUntil(8_000) {
                    prefs().getBoolean("preference_auto_stabilise", false)
                }
                waitSelected("quick_control_auto_level", true)
                composeRule.onNodeWithTag("quick_control_auto_level")
                    .performSemanticsAction(SemanticsActions.OnClick)
                composeRule.waitUntil(8_000) {
                    !prefs().getBoolean("preference_auto_stabilise", true)
                }
                waitSelected("quick_control_auto_level", false)
            }

            // The strip collapses to a compact header and expands again.
            composeRule.onNodeWithTag("quick_controls_collapse").performClick()
            waitNode("quick_controls_expand")
            waitNoNode("quick_controls_strip")
            composeRule.waitUntil(8_000) { prefs().getBoolean(QUICK_CONTROLS_COLLAPSED_KEY, false) }
            composeRule.onNodeWithTag("quick_controls_expand").performClick()
            waitNode("quick_controls_strip")
            waitNode("quick_control_histogram")
            composeRule.waitUntil(8_000) { !prefs().getBoolean(QUICK_CONTROLS_COLLAPSED_KEY, true) }

            // The eye toggle hides the secondary controls while the top row and capture stay.
            composeRule.onNodeWithTag("modern_controls_toggle").performClick()
            waitNoNode("quick_controls_strip")
            waitNoNode("exposure_panel")
            composeRule.onNodeWithTag("format_cycle").assertExists()
            composeRule.onNodeWithTag("shutter").assertExists()
            waitSelected("modern_controls_toggle", true)
            composeRule.onNodeWithTag("modern_controls_toggle").performClick()
            waitNode("quick_controls_strip")
            waitNode("exposure_panel")
            waitSelected("modern_controls_toggle", false)

            // Customization lives under On-screen GUI > Quick controls and is searchable.
            composeRule.onNodeWithTag("modern_settings").performClick()
            waitNode("settings_hub")
            composeRule.onNodeWithTag("settings_search").performTextInput("histogram shortcut")
            waitNode("settings_search_result_gui_ocui_quick_control_histogram")
            composeRule.onNodeWithContentDescription(
                "Histogram shortcut. Settings › On-screen GUI › QUICK CONTROLS",
            ).assertExists()
            composeRule.onNodeWithTag("settings_search_result_gui_ocui_quick_control_histogram")
                .performScrollTo().performClick()
            waitNode("settings_gui")
            composeRule.onNodeWithTag("gui_toggle_ocui_quick_control_histogram")
                .performScrollTo().assertIsDisplayed()
            val zebraToggleTag = "gui_toggle_ocui_quick_control_zebra_stripes"
            if (composeRule.onAllNodesWithTag(zebraToggleTag).fetchSemanticsNodes().isNotEmpty()) {
                composeRule.onNodeWithTag(zebraToggleTag).performScrollTo().performClick()
                composeRule.waitUntil(8_000) {
                    prefs().getBoolean("ocui_quick_control_zebra_stripes", false)
                }
                waitSelected(zebraToggleTag, true)
                composeRule.onNodeWithTag("settings_back").performScrollTo().performClick()
                waitNoNode("settings_gui")
                waitNode("settings_hub")
                composeRule.onNodeWithTag("settings_back").performScrollTo().performClick()
                waitNoNode("settings_hub")
                waitNode("quick_control_zebra_stripes")
                waitSelected("quick_control_zebra_stripes", false)
            } else {
                composeRule.onNodeWithTag("settings_back").performScrollTo().performClick()
                waitNoNode("settings_gui")
                waitNode("settings_hub")
                composeRule.onNodeWithTag("settings_back").performScrollTo().performClick()
                waitNoNode("settings_hub")
            }
        } finally {
            prefs().edit()
                .remove(QUICK_CONTROLS_VISIBLE_KEY)
                .remove(QUICK_CONTROLS_COLLAPSED_KEY)
                .remove(CAMERA_CONTROLS_HIDDEN_KEY)
                .remove("ocui_settings_search_history")
                .remove("ocui_quick_histogram_last")
                .remove("ocui_quick_grid_last")
                .remove("ocui_quick_focus_peaking_last")
                .remove("ocui_quick_zebra_last")
                .putString("preference_histogram", "preference_histogram_off")
                .putString("preference_grid", "preference_grid_none")
                .putString("preference_timer", "0")
                .putBoolean("preference_auto_stabilise", false)
                .apply()
            for (key in quickControlPrefKeys()) prefs().edit().remove(key).apply()
        }
    }

    @Test
    fun pausePreviewShowsComposeTrashActionAndDeletesTheCapture() {
        normalizeState()
        val before = captureFiles()
        var created: Set<String> = emptySet()
        prefs().edit().putBoolean("preference_pause_preview", true).apply()
        try {
            waitEnabled("shutter")
            composeRule.onNodeWithTag("shutter").performClick()
            composeRule.waitUntil(20_000) { activity.getPreview().isPreviewPaused() }
            waitNode("pause_trash")
            composeRule.onNodeWithTag("pause_share").assertExists()
            created = captureFiles().minus(before)
            composeRule.onNodeWithTag("pause_trash").performClick()
            composeRule.waitUntil(20_000) {
                !activity.getPreview().isPreviewPaused() && previewReady()
            }
            waitNode("shutter")
            waitNode("format_cycle")
            composeRule.waitUntil(12_000) {
                captureFiles().minus(before).isEmpty()
            }
            created = emptySet()
        } finally {
            prefs().edit().putBoolean("preference_pause_preview", false).apply()
            composeRule.runOnUiThread {
                val preview = activity.getPreview()
                if (preview != null && preview.isPreviewPaused()) {
                    preview.startCameraPreview(true, null)
                }
            }
            created.forEach { name -> deleteCapture(name) }
        }
    }

    private fun captureFiles(): Set<String> {
        val output = ByteArrayOutputStream()
        val pfd = InstrumentationRegistry.getInstrumentation().uiAutomation
            .executeShellCommand("ls /sdcard/DCIM/OpenCamera 2>/dev/null")
        ParcelFileDescriptor.AutoCloseInputStream(pfd).use { it.copyTo(output) }
        return output.toString().lines().map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    }

    private fun deleteCapture(name: String) {
        val ui = InstrumentationRegistry.getInstrumentation().uiAutomation
        ParcelFileDescriptor.AutoCloseInputStream(
            ui.executeShellCommand("rm -f /sdcard/DCIM/OpenCamera/$name"),
        ).use { it.readBytes() }
        ParcelFileDescriptor.AutoCloseInputStream(
            ui.executeShellCommand(
                "am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE " +
                    "-d file:///sdcard/DCIM/OpenCamera/$name",
            ),
        ).use { it.readBytes() }
    }
}
