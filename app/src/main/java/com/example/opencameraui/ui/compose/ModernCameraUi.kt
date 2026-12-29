package com.example.opencameraui.ui.compose

import android.graphics.Color
import android.view.View
import android.view.ViewGroup
import android.widget.RelativeLayout
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import com.example.opencameraui.ui.CaptureFormatControlView
import com.example.opencameraui.ui.QuickLensControlView
import com.example.opencameraui.ui.ShutterPriorityControlView
import net.sourceforge.opencamera.MainActivity
import net.sourceforge.opencamera.R

/**
 * Hosts the modern Compose camera screen inside the existing MainActivity window.
 *
 * Z-order from back to front:
 *   legacy controls (kept in the hierarchy, hidden under an opaque cover)
 *   -> cover
 *   -> camera preview (so viewfinder touch gestures stay on the real Preview view)
 *   -> Compose camera screen
 *   -> legacy popup_container (quick-options popup, opened from the More button)
 */
object ModernCameraUi {
    @JvmStatic
    fun attach(activity: MainActivity) {
        if (activity.findViewById<View>(R.id.modern_camera_ui) != null) return
        val previewContainer = activity.findViewById<View>(R.id.preview)
        val root = previewContainer.parent as? ViewGroup ?: return

        // Legacy overlay pills use View elevation, which lifts them in Z order above a later
        // sibling regardless of child order. Clear elevations so the opaque cover really hides
        // all legacy controls and only preview + Compose are on top.
        for (i in 0 until root.childCount) {
            clearElevation(root.getChildAt(i))
        }

        // Hide the legacy camera controls without touching their visibility logic: upstream
        // MainUI/OnScreenIcons keep toggling those views, but this opaque cover sits above them.
        val cover = View(activity).apply {
            setBackgroundColor(Color.BLACK)
            isClickable = true
            isFocusable = false
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        root.addView(
            cover,
            RelativeLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )
        // Keep the real preview above the cover so the viewfinder and its gestures still work.
        previewContainer.bringToFront()

        val exposureControl = activity.findViewById<ShutterPriorityControlView>(R.id.shutter_priority_control)
        val formatControl = activity.findViewById<CaptureFormatControlView>(R.id.capture_format_control)
        val quickLensControl = activity.findViewById<QuickLensControlView>(R.id.quick_lens_control)
        val bridge = CameraScreenBridge(
            activity = activity,
            preview = activity.getPreview(),
            exposureControl = exposureControl,
            formatControl = formatControl,
            quickLensControl = quickLensControl,
        )
        val composeView = ComposeView(activity).apply {
            id = R.id.modern_camera_ui
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent { ModernCameraScreen(bridge) }
        }
        root.addView(
            composeView,
            RelativeLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )
        // The legacy quick-options popup is wrapped in popup_container; keep it above Compose.
        activity.findViewById<View>(R.id.popup_container).bringToFront()
    }

    private fun clearElevation(view: View) {
        view.elevation = 0f
        view.translationZ = 0f
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                clearElevation(view.getChildAt(i))
            }
        }
    }
}
