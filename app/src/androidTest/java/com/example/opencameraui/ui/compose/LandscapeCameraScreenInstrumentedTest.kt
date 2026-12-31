package com.example.opencameraui.ui.compose

import android.content.res.Configuration
import android.preference.PreferenceManager
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.opencameraui.capture.CaptureFormat
import com.example.opencameraui.ui.CaptureFormatControlView
import com.example.opencameraui.ui.ShutterPriorityControlView
import net.sourceforge.opencamera.MainActivity
import net.sourceforge.opencamera.R
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** On-device checks for the movable landscape rail / capture-beside-rail layout. */
@RunWith(AndroidJUnit4::class)
class LandscapeCameraScreenInstrumentedTest {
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

    private fun waitSelected(tag: String, selected: Boolean) {
        composeRule.waitUntil(8_000) {
            composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().firstOrNull()
                ?.config?.getOrNull(SemanticsProperties.Selected) == selected
        }
    }

    private fun waitRailSide(left: Boolean) {
        composeRule.waitUntil(8_000) {
            val rail = composeRule.onAllNodesWithTag("landscape_rail").fetchSemanticsNodes().firstOrNull()
                ?: return@waitUntil false
            val main = composeRule.onAllNodesWithTag("landscape_main").fetchSemanticsNodes().firstOrNull()
                ?: return@waitUntil false
            if (left) rail.boundsInRoot.center.x < main.boundsInRoot.center.x
            else rail.boundsInRoot.center.x > main.boundsInRoot.center.x
        }
    }

    @Test
    fun landscapeRailMovesHidesControlsAndAnchorsCaptureBesideIt() {
        assumeTrue(
            "Landscape layout test requires the device/activity in landscape",
            activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE,
        )
        waitPreview()
        val gridBefore = prefs().getString("preference_grid", "preference_grid_none")
        try {
            composeRule.runOnUiThread {
                val preview = activity.getPreview()
                if (preview.isVideo() && !preview.isVideoRecording()) {
                    activity.clickedSwitchVideo(null)
                }
                activity.findViewById<ShutterPriorityControlView>(R.id.shutter_priority_control).selectAuto()
                activity.findViewById<CaptureFormatControlView>(R.id.capture_format_control)
                    .selectFormat(CaptureFormat.JPG)
                activity.resetQuickBackLenses()
                activity.userSwitchToCamera(0, null)
            }
            Thread.sleep(1800)
            waitPreview()
            waitNode("landscape_camera")
            waitNode("landscape_main")
            waitNode("landscape_rail")
            waitNode("landscape_bottom")
            // The portrait top utility row is replaced by the landscape rail.
            waitNoNode("modern_flash")
            waitNode("mode_photo")
            waitNode("mode_video")
            waitNode("landscape_option_flash")
            waitNode("landscape_option_format")
            waitNode("landscape_option_controls")
            waitNode("landscape_option_more")
            waitNode("landscape_option_settings")
            waitNode("landscape_option_rail")
            waitNode("landscape_quick_controls")
            waitNode("quick_control_grid")
            waitNode("exposure_panel")
            waitNode("quick_lens_pill")
            waitNode("gallery")
            waitNode("shutter")
            waitNode("switch_camera")
            waitNode("landscape_capture_row")
            waitNode("landscape_bottom")
            waitNode("camera_hud")
            waitNode("finder_readout")

            // Default rail is on the right with capture anchored beside it.
            waitRailSide(left = false)
            composeRule.onNodeWithText("Move left").assertExists()
            val railRight = composeRule.onNodeWithTag("landscape_rail").fetchSemanticsNode().boundsInRoot
            val captureRight = composeRule.onNodeWithTag("landscape_capture_row").fetchSemanticsNode().boundsInRoot
            val adjustRight = composeRule.onNodeWithTag("exposure_panel").fetchSemanticsNode().boundsInRoot
            assertTrue(
                "Capture cluster should sit right of the exposure dock when the rail is right: " +
                    "capture=$captureRight adjust=$adjustRight",
                captureRight.center.x > adjustRight.center.x,
            )

            // Move the rail to the left: the capture cluster now anchors on the left of main.
            composeRule.onNodeWithTag("landscape_option_rail").performClick()
            composeRule.waitUntil(8_000) { prefs().getBoolean(LANDSCAPE_RAIL_LEFT_KEY, false) }
            waitRailSide(left = true)
            composeRule.waitUntil(8_000) {
                try {
                    composeRule.onNodeWithText("Move right").assertExists()
                    true
                } catch (e: AssertionError) {
                    false
                }
            }
            val railLeft = composeRule.onNodeWithTag("landscape_rail").fetchSemanticsNode().boundsInRoot
            assertTrue("Rail should move to the left edge: $railLeft (was $railRight)", railLeft.left < railRight.left)
            val captureLeft = composeRule.onNodeWithTag("landscape_capture_row").fetchSemanticsNode().boundsInRoot
            val adjustLeft = composeRule.onNodeWithTag("exposure_panel").fetchSemanticsNode().boundsInRoot
            assertTrue(
                "Capture cluster should sit left of the exposure dock when the rail is left: " +
                    "capture=$captureLeft adjust=$adjustLeft",
                captureLeft.center.x < adjustLeft.center.x,
            )
            composeRule.onNodeWithTag("landscape_option_rail").performClick()
            composeRule.waitUntil(8_000) { !prefs().getBoolean(LANDSCAPE_RAIL_LEFT_KEY, true) }
            waitRailSide(left = false)

            // Collapsing quick controls keeps the header and active count, hides the grid.
            composeRule.onNodeWithTag("landscape_quick_controls_toggle").performClick()
            composeRule.waitUntil(8_000) { prefs().getBoolean(QUICK_CONTROLS_COLLAPSED_KEY, false) }
            waitNoNode("quick_control_grid")
            waitNode("landscape_quick_controls_toggle")
            composeRule.onNodeWithTag("landscape_quick_controls_toggle").performClick()
            composeRule.waitUntil(8_000) { !prefs().getBoolean(QUICK_CONTROLS_COLLAPSED_KEY, true) }
            waitNode("quick_control_grid")

            // A quick-control chip still toggles its shared preview preference from the rail.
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

            // Eye option hides secondary controls: rail shrinks, quick controls/exposure/lens
            // disappear, but top rail options and capture remain.
            composeRule.onNodeWithTag("landscape_option_controls").performClick()
            composeRule.waitUntil(8_000) { prefs().getBoolean(CAMERA_CONTROLS_HIDDEN_KEY, false) }
            waitSelected("landscape_option_controls", true)
            waitNoNode("landscape_quick_controls")
            waitNoNode("exposure_panel")
            waitNoNode("quick_lens_pill")
            waitNode("landscape_option_format")
            waitNode("landscape_capture_row")
            waitNode("shutter")
            val railHidden = composeRule.onNodeWithTag("landscape_rail").fetchSemanticsNode().boundsInRoot
            assertTrue("Hidden-controls rail should be narrower: $railHidden", railHidden.width < railLeft.width)
            composeRule.onNodeWithTag("landscape_option_controls").performClick()
            composeRule.waitUntil(8_000) { !prefs().getBoolean(CAMERA_CONTROLS_HIDDEN_KEY, true) }
            waitSelected("landscape_option_controls", false)
            waitNode("landscape_quick_controls")
            waitNode("exposure_panel")
            waitNode("quick_lens_pill")

            // Video mode swaps the format option and lens/exposure adjustment for video summary.
            composeRule.onNodeWithTag("mode_video").performClick()
            composeRule.waitUntil(12_000) { activity.getPreview().isVideo() && previewReady() }
            waitNoNode("landscape_option_format")
            waitNoNode("exposure_panel")
            waitNode("video_summary_quality")
            waitNode("landscape_capture_row")
            waitNode("shutter")
            composeRule.runOnUiThread {
                val preview = activity.getPreview()
                if (preview.isVideo() && !preview.isVideoRecording()) {
                    activity.clickedSwitchVideo(null)
                }
            }
            composeRule.waitUntil(12_000) { !activity.getPreview().isVideo() && previewReady() }
            waitNode("landscape_option_format")
            waitNode("exposure_panel")
            waitNode("quick_lens_pill")
        } finally {
            composeRule.runOnUiThread {
                val preview = activity.getPreview()
                if (preview != null && preview.isVideo() && !preview.isVideoRecording()) {
                    activity.clickedSwitchVideo(null)
                }
                activity.findViewById<ShutterPriorityControlView>(R.id.shutter_priority_control)?.selectAuto()
                activity.findViewById<CaptureFormatControlView>(R.id.capture_format_control)
                    ?.selectFormat(CaptureFormat.JPG)
                activity.resetQuickBackLenses()
            }
            Thread.sleep(1500)
            prefs().edit()
                .remove(LANDSCAPE_RAIL_LEFT_KEY)
                .remove(QUICK_CONTROLS_COLLAPSED_KEY)
                .remove(CAMERA_CONTROLS_HIDDEN_KEY)
                .putString("preference_grid", gridBefore)
                .apply()
        }
    }
}
