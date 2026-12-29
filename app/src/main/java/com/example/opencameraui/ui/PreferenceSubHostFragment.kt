@file:Suppress("DEPRECATION")

package com.example.opencameraui.ui

import android.app.Fragment
import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.OnBackPressedCallback
import net.sourceforge.opencamera.MainActivity
import net.sourceforge.opencamera.R

/**
 * Fork: hosts a single legacy Open Camera preference sub-screen (for example
 * [net.sourceforge.opencamera.PreferenceSubPhoto]) when it is opened directly from the Compose
 * settings hub instead of from the legacy root preference list.
 *
 * The sub-screen becomes a child fragment so it keeps working unchanged, including nested
 * preference screens such as Bluetooth remote control. Closing the host (Back or system back)
 * calls [MainActivity.settingsClosing], mirroring [net.sourceforge.opencamera.MyPreferenceFragment].
 */
class PreferenceSubHostFragment : Fragment() {
    private var backCallback: OnBackPressedCallback? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View? {
        val context = activity ?: return null
        val frame = FrameLayout(context)
        frame.id = R.id.settings_host_container
        frame.layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
        )
        // Opaque theme background so the camera preview underneath never shows through while a
        // legacy preference screen is open.
        val attrs = context.theme.obtainStyledAttributes(intArrayOf(android.R.attr.colorBackground))
        try {
            frame.setBackgroundColor(attrs.getColor(0, Color.BLACK))
        } finally {
            attrs.recycle()
        }
        return frame
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        if (childFragmentManager.findFragmentById(R.id.settings_host_container) == null) {
            val args = arguments ?: return
            val className = args.getString(ARG_FRAGMENT_CLASS) ?: return
            val settingsArgs = args.getBundle(ARG_SETTINGS_ARGS) ?: Bundle()
            val hostActivity = activity ?: return
            val fragment = Fragment.instantiate(hostActivity, className, settingsArgs)
            childFragmentManager
                .beginTransaction()
                .add(R.id.settings_host_container, fragment, "PREFERENCE_SUB_FRAGMENT")
                .commitAllowingStateLoss()
        }
    }

    override fun onStart() {
        super.onStart()
        val hostActivity = activity as? MainActivity ?: return
        val callback = object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                // A nested legacy sub-screen (e.g. Bluetooth remote control) is popped first.
                if (!childFragmentManager.popBackStackImmediate()) {
                    getFragmentManager()?.popBackStack()
                }
            }
        }
        backCallback = callback
        hostActivity.onBackPressedDispatcher.addCallback(hostActivity, callback)
    }

    override fun onStop() {
        super.onStop()
        backCallback?.remove()
        backCallback = null
    }

    override fun onDestroy() {
        super.onDestroy()
        if (isRemoving) {
            (activity as? MainActivity)?.settingsClosing()
        }
    }

    companion object {
        const val TAG = "PREFERENCE_FRAGMENT_HOST"
        const val ARG_FRAGMENT_CLASS = "settings_fragment_class"
        const val ARG_SETTINGS_ARGS = "settings_args"
    }
}
