package com.example.opencameraui.ui

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.preference.PreferenceManager
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.example.opencameraui.capture.CaptureFormat
import net.sourceforge.opencamera.MainActivity
import net.sourceforge.opencamera.R
import net.sourceforge.opencamera.preview.Preview

/**
 * Compact JPG / RAW / JPG+RAW selector for the current camera screen.
 *
 * The selected format is stored in Open Camera's own `preference_raw` key, so the legacy RAW
 * setting, CameraController2 RAW output, and ImageSaver's RAW-only behaviour all stay in sync.
 * RAW choices automatically fall back to JPG (with their segments dimmed) when the active lens
 * or photo mode cannot save RAW.
 */
class CaptureFormatControlView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : LinearLayout(context, attrs) {
    private val density = resources.displayMetrics.density
    private val prefs = PreferenceManager.getDefaultSharedPreferences(context.applicationContext)
    private val handler = Handler(Looper.getMainLooper())
    private val segments = LinkedHashMap<CaptureFormat, TextView>()

    private val colorBarBackground = Color.argb(210, 18, 22, 28)
    private val colorStroke = Color.argb(46, 255, 255, 255)
    private val colorAccent = Color.rgb(77, 222, 196)
    private val colorOnAccent = Color.rgb(4, 36, 31)
    private val colorTextPrimary = Color.WHITE

    private var preview: Preview? = null
    private var mainActivity: MainActivity? = null
    private var formatTransitionUntilMs = 0L

    private val refreshRunnable = object : Runnable {
        override fun run() {
            updateNow()
            handler.postDelayed(this, REFRESH_INTERVAL_MS)
        }
    }

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER
        setPadding(dp(4), dp(4), dp(4), dp(4))
        background = roundedBackground(colorBarBackground, 21f, colorStroke)
        elevation = dp(4f).toFloat()
        visibility = View.GONE
        buildSegments()
    }

    private fun dp(value: Number): Int = (value.toFloat() * density + 0.5f).toInt()

    private fun roundedBackground(color: Int, radiusDp: Float, strokeColor: Int? = null): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(radiusDp).toFloat()
            setColor(color)
            if (strokeColor != null) setStroke(dp(1f).coerceAtLeast(1), strokeColor)
        }
    }

    private fun buildSegments() {
        for (format in CaptureFormat.entries) {
            val segment = TextView(context).apply {
                text = format.label
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setPadding(dp(11), 0, dp(11), 0)
                minHeight = dp(33)
                minWidth = dp(44)
                isClickable = true
                isFocusable = true
                contentDescription = contentDescriptionFor(format)
                setOnClickListener { selectFormat(format) }
            }
            val params = LayoutParams(LayoutParams.WRAP_CONTENT, dp(33)).apply {
                if (format != CaptureFormat.JPG) marginStart = dp(2)
            }
            addView(segment, params)
            segments[format] = segment
        }
    }

    private fun contentDescriptionFor(format: CaptureFormat): String = context.getString(
        when (format) {
            CaptureFormat.JPG -> R.string.ocui_format_cd_jpg
            CaptureFormat.RAW -> R.string.ocui_format_cd_raw
            CaptureFormat.JPG_RAW -> R.string.ocui_format_cd_jpg_raw
        }
    )

    /** Connect the selector to the camera preview. */
    fun attachPreview(preview: Preview) {
        this.preview = preview
        this.mainActivity = context as? MainActivity
        updateNow()
    }

    private fun requestedFormat(): CaptureFormat =
        CaptureFormat.fromPref(prefs.getString(CaptureFormat.PREF_KEY, CaptureFormat.JPG.prefValue))

    private fun isRawModeAllowed(activity: MainActivity, preview: Preview): Boolean {
        val applicationInterface = activity.getApplicationInterface() ?: return false
        return preview.supportsRaw() && applicationInterface.isRawAllowed(applicationInterface.getPhotoMode())
    }

    /**
     * Select JPG, RAW only, or JPG+RAW. RAW choices are rejected (with a short message) when the
     * active lens or current photo mode cannot capture RAW.
     */
    fun selectFormat(format: CaptureFormat): Boolean {
        val p = preview ?: return false
        val activity = mainActivity ?: return false
        val now = SystemClock.elapsedRealtime()
        if (now < formatTransitionUntilMs) {
            toast(R.string.ocui_format_camera_busy)
            return false
        }
        if (p.isVideo() || p.getCameraController() == null) return false
        if (p.isTakingPhotoOrOnTimer()) {
            toast(R.string.ocui_format_wait_capture)
            return false
        }
        if (!p.isPreviewStarted()) {
            toast(R.string.ocui_format_camera_busy)
            return false
        }

        val rawAllowed = isRawModeAllowed(activity, p)
        if (format.savesRaw && !rawAllowed) {
            toast(R.string.ocui_format_raw_unavailable)
            updateNow()
            return false
        }

        val previousRequested = requestedFormat()
        if (format == previousRequested) return true

        val previousEffective = CaptureFormat.effective(previousRequested, p.supportsRaw(), rawAllowed)
        val nextEffective = CaptureFormat.effective(format, p.supportsRaw(), rawAllowed)

        prefs.edit().putString(CaptureFormat.PREF_KEY, format.prefValue).apply()

        if (CaptureFormat.requiresRawPipelineChange(previousEffective, nextEffective)) {
            // Enabling/disabling RAW changes the Camera2 ImageReader targets, so the preview
            // session must be reconfigured. RAW <-> JPG+RAW is save-policy only and is immediate.
            // Another reopen may be needed when the selected lens must switch between the logical
            // camera zoom and its physical camera (RAW non-primary lens); in that case the camera
            // switch already reopens the session with the new format, so don't reopen twice.
            formatTransitionUntilMs = now + FORMAT_TRANSITION_MS
            val reopeningLens = activity.prepareLensForCaptureFormat(format.savesRaw)
            if (!reopeningLens) {
                activity.updateForSettings(true, "", true, false)
            }
            handler.removeCallbacks(refreshRunnable)
            handler.postDelayed(refreshRunnable, FORMAT_TRANSITION_MS)
        }
        updateNow()
        return true
    }

    /** Whether RAW capture is currently allowed on the active lens and photo mode. */
    fun isRawAvailable(): Boolean {
        val p = preview ?: return false
        val activity = mainActivity ?: return false
        return isRawModeAllowed(activity, p)
    }

    /** The requested format, regardless of whether the current lens/mode can currently save RAW. */
    fun getRequestedFormat(): CaptureFormat = requestedFormat()

    /** The format that will actually be saved with the current lens and photo mode. */
    fun getEffectiveFormat(): CaptureFormat {
        val p = preview ?: return CaptureFormat.JPG
        val activity = mainActivity ?: return CaptureFormat.JPG
        return CaptureFormat.effective(requestedFormat(), p.supportsRaw(), isRawModeAllowed(activity, p))
    }

    private fun toast(messageRes: Int) {
        Toast.makeText(context, messageRes, Toast.LENGTH_SHORT).show()
    }

    private fun updateNow() {
        val p = preview ?: return
        val activity = mainActivity ?: return
        if (p.isVideo() || p.getCameraController() == null) {
            visibility = View.GONE
            return
        }
        visibility = View.VISIBLE
        val rawAllowed = isRawModeAllowed(activity, p)
        val requested = requestedFormat()
        val effective = CaptureFormat.effective(requested, p.supportsRaw(), rawAllowed)
        for ((format, segment) in segments) {
            val enabled = !format.savesRaw || rawAllowed
            styleSegment(segment, selected = format == effective, enabled = enabled)
        }
    }

    private fun styleSegment(segment: TextView, selected: Boolean, enabled: Boolean) {
        segment.background = if (selected) {
            roundedBackground(colorAccent, 15f)
        } else {
            roundedBackground(Color.TRANSPARENT, 15f)
        }
        segment.setTextColor(if (selected) colorOnAccent else colorTextPrimary)
        segment.setTypeface(Typeface.DEFAULT, if (selected) Typeface.BOLD else Typeface.NORMAL)
        segment.alpha = if (enabled) 1f else 0.32f
        segment.isSelected = selected
        // Keep the segment enabled/clickable even when dimmed so tapping a RAW option on an
        // unsupported lens can explain why it is unavailable.
        segment.isEnabled = true
        segment.isClickable = true
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (preview != null) startTicking()
    }

    override fun onDetachedFromWindow() {
        stopTicking()
        super.onDetachedFromWindow()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (preview == null) return
        if (visibility == View.VISIBLE) startTicking() else stopTicking()
    }

    private fun startTicking() {
        handler.removeCallbacks(refreshRunnable)
        handler.postDelayed(refreshRunnable, REFRESH_INTERVAL_MS)
    }

    private fun stopTicking() {
        handler.removeCallbacks(refreshRunnable)
    }

    companion object {
        private const val REFRESH_INTERVAL_MS = 150L
        private const val FORMAT_TRANSITION_MS = 1000L
    }
}
