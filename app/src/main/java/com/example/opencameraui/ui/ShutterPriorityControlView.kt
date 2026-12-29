package com.example.opencameraui.ui

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.preference.PreferenceManager
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.example.opencameraui.exposure.ExposureLimit
import com.example.opencameraui.exposure.ShutterSpeedOption
import com.example.opencameraui.exposure.ShutterSpeedOptions
import net.sourceforge.opencamera.R
import net.sourceforge.opencamera.preview.Preview

/**
 * Visible exposure control for the current (legacy) camera screen.
 *
 * A compact pill shows either Auto exposure or Shutter priority with the live ISO state. Tapping
 * it opens a bottom-sheet panel where the user can switch between Auto and Shutter priority and
 * choose a shutter speed. ISO is always automatic while Shutter priority is selected.
 *
 * This is intentionally self-contained and programmatic so it can sit on top of the legacy UI
 * until the modern camera screen replaces that UI. The persisted keys and Preview APIs are the
 * same ones the modern screen will use.
 */
class ShutterPriorityControlView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : LinearLayout(context, attrs) {
    private data class UiState(
        val showPriority: Boolean,
        val waiting: Boolean,
        val active: Boolean,
        val converged: Boolean,
        val shutterNs: Long,
        val pillStatus: String,
        val panelStatus: String,
        val statusColor: Int,
    )

    private val density = resources.displayMetrics.density
    private val prefs = PreferenceManager.getDefaultSharedPreferences(context.applicationContext)

    private val colorSurface = Color.rgb(18, 22, 28)
    private val colorSurfaceRaised = Color.rgb(38, 45, 56)
    private val colorTextPrimary = Color.WHITE
    private val colorTextSecondary = Color.rgb(184, 194, 208)
    private val colorAccent = Color.rgb(77, 222, 196)
    private val colorOnAccent = Color.rgb(4, 36, 31)
    private val colorWarning = Color.rgb(255, 201, 87)
    private val colorStroke = Color.argb(46, 255, 255, 255)

    private var preview: Preview? = null
    private var handler: Handler? = null
    private var actionMessage: String? = null

    private lateinit var pill: LinearLayout
    private lateinit var badge: TextView
    private lateinit var title: TextView
    private lateinit var subtitle: TextView

    private var panelDialog: Dialog? = null
    private var autoButton: TextView? = null
    private var priorityButton: TextView? = null
    private var chipsGrid: GridLayout? = null
    private var panelStatus: TextView? = null
    private var panelOptions: List<ShutterSpeedOption> = emptyList()

    private val refreshRunnable = object : Runnable {
        override fun run() {
            updateNow()
            handler?.postDelayed(this, REFRESH_INTERVAL_MS)
        }
    }

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER
        visibility = View.GONE
        buildPill()
    }

    private fun dp(value: Number): Int = (value.toFloat() * density + 0.5f).toInt()

    private fun sp(value: Number): Float = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_SP, value.toFloat(), resources.displayMetrics
    )

    private fun roundedBackground(color: Int, radiusDp: Float, strokeColor: Int? = null): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(radiusDp).toFloat()
            setColor(color)
            if (strokeColor != null) setStroke(dp(1f).coerceAtLeast(1), strokeColor)
        }
    }

    private fun panelBackground(): GradientDrawable {
        val radius = dp(24f).toFloat()
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadii = floatArrayOf(radius, radius, radius, radius, 0f, 0f, 0f, 0f)
            setColor(colorSurface)
        }
    }

    private fun buildPill() {
        pill = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(7), dp(12), dp(7))
            minimumHeight = dp(50)
            background = roundedBackground(Color.argb(234, 18, 22, 28), 26f, colorStroke)
            elevation = dp(6f).toFloat()
            isClickable = true
            isFocusable = true
            contentDescription = context.getString(R.string.ocui_exposure_auto_title)
            val outValue = TypedValue()
            if (context.theme.resolveAttribute(android.R.attr.selectableItemBackground, outValue, true)) {
                foreground = context.getDrawable(outValue.resourceId)
            }
            setOnClickListener { showExposurePanel() }
        }

        badge = TextView(context).apply {
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(colorTextPrimary)
            text = context.getString(R.string.ocui_exposure_badge_auto)
        }
        pill.addView(badge, LayoutParams(dp(34), dp(34)))

        val textColumn = LinearLayout(context).apply {
            orientation = VERTICAL
            setPadding(dp(10), 0, dp(8), 0)
        }
        title = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(colorTextPrimary)
            maxLines = 1
            text = context.getString(R.string.ocui_exposure_auto_title)
        }
        subtitle = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setTextColor(colorTextSecondary)
            maxLines = 1
            text = context.getString(R.string.ocui_exposure_auto_pill_status)
        }
        textColumn.addView(title)
        textColumn.addView(subtitle)
        pill.addView(textColumn, LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        val chevron = TextView(context).apply {
            text = "▾"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTextColor(colorTextSecondary)
        }
        pill.addView(chevron, LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        addView(pill, LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    /** Connect the control to the preview and restore a saved shutter-priority selection. */
    fun attachPreview(preview: Preview) {
        this.preview = preview
        restorePreference()
        if (isAttachedToWindow) startTicking()
        updateNow()
    }

    private fun restorePreference() {
        if (!prefs.getBoolean(KEY_ENABLED, false)) return
        val p = preview ?: return
        val saved = prefs.getLong(KEY_SHUTTER_NS, ShutterSpeedOptions.DEFAULT_SHUTTER_NS)
        if (saved > 0L) {
            p.startShutterPriority(saved, 0.0)
        }
    }

    /** Open the exposure panel, if a preview is attached. */
    fun showExposurePanel() {
        val p = preview ?: return
        val options = currentShutterOptions(p)
        ensurePanel()
        rebuildChips(options)
        val dialog = panelDialog ?: return
        if (!dialog.isShowing) dialog.show()
        updateNow()
    }

    fun dismissExposurePanel() {
        panelDialog?.takeIf { it.isShowing }?.dismiss()
    }

    fun isPanelShowing(): Boolean = panelDialog?.isShowing == true

    /** Switch to shutter priority with [shutterSpeedNs]. Returns whether the camera accepted it. */
    fun selectShutterSpeed(shutterSpeedNs: Long): Boolean {
        val p = preview ?: return false
        if (shutterSpeedNs <= 0L) return false
        val accepted = p.startShutterPriority(shutterSpeedNs, 0.0)
        if (accepted) {
            actionMessage = null
            prefs.edit()
                .putBoolean(KEY_ENABLED, true)
                .putLong(KEY_SHUTTER_NS, shutterSpeedNs)
                .apply()
        } else {
            actionMessage = context.getString(R.string.ocui_exposure_unavailable)
        }
        updateNow()
        return accepted
    }

    /** Return to native automatic exposure. */
    fun selectAuto() {
        actionMessage = null
        prefs.edit().putBoolean(KEY_ENABLED, false).apply()
        preview?.stopShutterPriority()
        updateNow()
    }

    private fun selectPriorityMode() {
        val p = preview ?: return
        if (prefs.getBoolean(KEY_ENABLED, false) || p.isShutterPriorityActive() || p.isShutterPriorityWaitingForBaseline()) return
        val option = ShutterSpeedOptions.nearestOption(
            currentShutterOptions(p),
            prefs.getLong(KEY_SHUTTER_NS, ShutterSpeedOptions.DEFAULT_SHUTTER_NS),
        )
        selectShutterSpeed(option.nanoseconds)
    }

    private fun currentShutterOptions(p: Preview): List<ShutterSpeedOption> {
        if (p.getCameraController() != null) {
            val min = p.getMinimumExposureTime()
            val max = p.getMaximumExposureTime()
            if (min > 0L && max >= min) {
                return ShutterSpeedOptions.available(min, max)
            }
        }
        return ShutterSpeedOptions.allPresets()
    }

    private fun computeState(p: Preview): UiState {
        val prefEnabled = prefs.getBoolean(KEY_ENABLED, false)
        val active = p.isShutterPriorityActive()
        val waiting = p.isShutterPriorityWaitingForBaseline()
        val cameraReady = p.getCameraController() != null
        val savedShutter = prefs.getLong(KEY_SHUTTER_NS, ShutterSpeedOptions.DEFAULT_SHUTTER_NS)
        val show = active || waiting || prefEnabled
        val shutterNs = if (active || waiting) {
            p.getShutterPriorityShutterTime().takeIf { it > 0L } ?: savedShutter
        } else {
            savedShutter
        }
        val label = ShutterSpeedOptions.labelFor(shutterNs)
        val iso = p.getShutterPriorityIso()
        val limit = p.getShutterPriorityLimit()
        val converged = p.isShutterPriorityConverged()

        if (actionMessage != null && !show && cameraReady && p.supportsShutterPriority()) {
            actionMessage = null
        }

        if (!show) {
            val message = actionMessage
            return if (message != null) {
                UiState(
                    showPriority = false,
                    waiting = false,
                    active = false,
                    converged = false,
                    shutterNs = savedShutter,
                    pillStatus = context.getString(R.string.ocui_exposure_unavailable_short),
                    panelStatus = message,
                    statusColor = colorWarning,
                )
            } else {
                UiState(
                    showPriority = false,
                    waiting = false,
                    active = false,
                    converged = false,
                    shutterNs = savedShutter,
                    pillStatus = context.getString(R.string.ocui_exposure_auto_pill_status),
                    panelStatus = context.getString(R.string.ocui_exposure_auto_panel_status),
                    statusColor = colorTextSecondary,
                )
            }
        }

        if (!cameraReady) {
            val starting = context.getString(R.string.ocui_exposure_starting)
            return UiState(true, false, false, false, shutterNs, starting, starting, colorTextSecondary)
        }
        if (waiting) {
            val metering = context.getString(R.string.ocui_exposure_metering_baseline)
            return UiState(true, true, false, false, shutterNs, metering, metering, colorTextSecondary)
        }
        if (active) {
            return when {
                limit == ExposureLimit.TOO_DARK -> UiState(
                    true, false, true, false, shutterNs,
                    pillStatus = context.getString(R.string.ocui_exposure_iso_dark, iso),
                    panelStatus = context.getString(R.string.ocui_exposure_too_dark_panel, iso, label),
                    statusColor = colorWarning,
                )
                limit == ExposureLimit.TOO_BRIGHT -> UiState(
                    true, false, true, false, shutterNs,
                    pillStatus = context.getString(R.string.ocui_exposure_iso_bright, iso),
                    panelStatus = context.getString(R.string.ocui_exposure_too_bright_panel, iso, label),
                    statusColor = colorWarning,
                )
                converged -> UiState(
                    true, false, true, true, shutterNs,
                    pillStatus = context.getString(R.string.ocui_exposure_iso_ready, iso),
                    panelStatus = context.getString(R.string.ocui_exposure_iso_ready_panel, iso),
                    statusColor = colorAccent,
                )
                else -> UiState(
                    true, false, true, false, shutterNs,
                    pillStatus = context.getString(R.string.ocui_exposure_iso_adjusting, iso),
                    panelStatus = context.getString(R.string.ocui_exposure_iso_adjusting_panel, iso),
                    statusColor = colorTextSecondary,
                )
            }
        }
        // Preference is enabled, but the camera has not (yet) started the loop.
        if (p.isTakingPhotoOrOnTimer()) {
            val holding = context.getString(R.string.ocui_exposure_holding)
            return UiState(true, false, false, false, shutterNs, holding, holding, colorTextSecondary)
        }
        if (!p.supportsShutterPriority()) {
            val unavailable = context.getString(R.string.ocui_exposure_unavailable)
            return UiState(
                true, false, false, false, shutterNs,
                pillStatus = context.getString(R.string.ocui_exposure_unavailable_short),
                panelStatus = unavailable,
                statusColor = colorWarning,
            )
        }
        val starting = context.getString(R.string.ocui_exposure_starting)
        return UiState(true, false, false, false, shutterNs, starting, starting, colorTextSecondary)
    }

    private fun updateNow() {
        val p = preview ?: return
        if (p.isVideo()) {
            visibility = View.GONE
            dismissExposurePanel()
            return
        }
        visibility = View.VISIBLE
        val state = computeState(p)

        badge.text = context.getString(
            if (state.showPriority) R.string.ocui_exposure_badge_priority else R.string.ocui_exposure_badge_auto
        )
        badge.background = roundedBackground(if (state.showPriority) colorAccent else colorSurfaceRaised, 17f)
        badge.setTextColor(if (state.showPriority) colorOnAccent else colorTextPrimary)
        title.text = if (state.showPriority) {
            ShutterSpeedOptions.labelFor(state.shutterNs)
        } else {
            context.getString(R.string.ocui_exposure_auto_title)
        }
        subtitle.text = state.pillStatus
        subtitle.setTextColor(state.statusColor)
        pill.contentDescription = context.getString(
            R.string.ocui_exposure_open_cd,
            title.text,
            state.pillStatus,
        )

        if (panelDialog?.isShowing == true) bindPanel(state)
    }

    private fun bindPanel(state: UiState) {
        autoButton?.let { styleModeButton(it, selected = !state.showPriority) }
        priorityButton?.let { styleModeButton(it, selected = state.showPriority) }

        val grid = chipsGrid ?: return
        val selected = if (state.showPriority) {
            panelOptions.takeIf { it.isNotEmpty() }?.let { ShutterSpeedOptions.nearestOption(it, state.shutterNs).nanoseconds }
        } else {
            null
        }
        for (index in 0 until grid.childCount) {
            val chip = grid.getChildAt(index) as? TextView ?: continue
            val nanoseconds = chip.tag as? Long ?: continue
            styleChip(chip, selected == nanoseconds)
        }
        panelStatus?.text = state.panelStatus
        panelStatus?.setTextColor(state.statusColor)
    }

    private fun styleModeButton(button: TextView, selected: Boolean) {
        button.background = roundedBackground(if (selected) colorAccent else colorSurfaceRaised, 14f)
        button.setTextColor(if (selected) colorOnAccent else colorTextPrimary)
        button.setTypeface(Typeface.DEFAULT, if (selected) Typeface.BOLD else Typeface.NORMAL)
        button.isSelected = selected
    }

    private fun styleChip(chip: TextView, selected: Boolean) {
        chip.background = roundedBackground(if (selected) colorAccent else colorSurfaceRaised, 13f)
        chip.setTextColor(if (selected) colorOnAccent else colorTextPrimary)
        chip.setTypeface(Typeface.DEFAULT, if (selected) Typeface.BOLD else Typeface.NORMAL)
        chip.isSelected = selected
    }

    private fun ensurePanel() {
        if (panelDialog != null) return
        val dialog = Dialog(context)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setCanceledOnTouchOutside(true)

        val root = LinearLayout(context).apply {
            orientation = VERTICAL
            setPadding(dp(20), dp(10), dp(20), dp(28))
            background = panelBackground()
        }

        val handle = View(context).apply {
            background = roundedBackground(Color.argb(85, 255, 255, 255), 2f)
        }
        root.addView(handle, LayoutParams(dp(38), dp(4)).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            bottomMargin = dp(14)
        })

        val header = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val heading = TextView(context).apply {
            text = context.getString(R.string.ocui_exposure_panel_title)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            setTypeface(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(colorTextPrimary)
        }
        header.addView(heading, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val done = TextView(context).apply {
            text = context.getString(R.string.ocui_exposure_done)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTypeface(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(colorAccent)
            setPadding(dp(12), dp(8), dp(4), dp(8))
            isClickable = true
            isFocusable = true
            setOnClickListener { dismissExposurePanel() }
        }
        header.addView(done, LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        root.addView(header, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        val description = TextView(context).apply {
            text = context.getString(R.string.ocui_exposure_panel_subtitle)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTextColor(colorTextSecondary)
            setLineSpacing(dp(2).toFloat(), 1f)
        }
        root.addView(description, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(4)
        })

        val modeRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        autoButton = TextView(context).apply {
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            text = context.getString(R.string.ocui_exposure_mode_auto)
            isClickable = true
            isFocusable = true
            minHeight = dp(44)
            setOnClickListener { selectAuto() }
        }
        priorityButton = TextView(context).apply {
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            text = context.getString(R.string.ocui_exposure_mode_priority)
            isClickable = true
            isFocusable = true
            minHeight = dp(44)
            setOnClickListener { selectPriorityMode() }
        }
        modeRow.addView(autoButton, LayoutParams(0, dp(44), 1f).apply { marginEnd = dp(4) })
        modeRow.addView(priorityButton, LayoutParams(0, dp(44), 1f).apply { marginStart = dp(4) })
        root.addView(modeRow, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(16)
        })

        val section = TextView(context).apply {
            text = context.getString(R.string.ocui_exposure_section_shutter)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setTypeface(Typeface.DEFAULT, Typeface.BOLD)
            letterSpacing = 0.1f
            setTextColor(colorTextSecondary)
        }
        root.addView(section, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(18)
            bottomMargin = dp(8)
        })

        chipsGrid = GridLayout(context).apply {
            columnCount = 4
            alignmentMode = GridLayout.ALIGN_BOUNDS
            useDefaultMargins = false
        }
        root.addView(chipsGrid, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        panelStatus = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setTypeface(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(colorTextSecondary)
            setLineSpacing(dp(3).toFloat(), 1f)
        }
        root.addView(panelStatus, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(16)
        })

        val note = TextView(context).apply {
            text = context.getString(R.string.ocui_exposure_panel_note)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(colorTextSecondary)
        }
        root.addView(note, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(6)
        })

        dialog.setContentView(root)
        dialog.window?.let { window ->
            window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            window.attributes = window.attributes.apply { dimAmount = 0.62f }
            window.setGravity(Gravity.BOTTOM)
            window.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT)
        }
        dialog.setOnShowListener {
            dialog.window?.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT)
            dialog.window?.setGravity(Gravity.BOTTOM)
        }
        panelDialog = dialog
    }

    private fun rebuildChips(options: List<ShutterSpeedOption>) {
        panelOptions = options
        val grid = chipsGrid ?: return
        grid.removeAllViews()
        for (option in options) {
            val chip = TextView(context).apply {
                text = option.label
                tag = option.nanoseconds
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                maxLines = 1
                isClickable = true
                isFocusable = true
                setOnClickListener { selectShutterSpeed(option.nanoseconds) }
            }
            styleChip(chip, false)
            val params = GridLayout.LayoutParams().apply {
                width = 0
                height = dp(42)
                columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                setMargins(dp(4), dp(4), dp(4), dp(4))
            }
            grid.addView(chip, params)
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (preview != null) startTicking()
    }

    override fun onDetachedFromWindow() {
        stopTicking()
        dismissExposurePanel()
        panelDialog = null
        super.onDetachedFromWindow()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (preview == null) return
        if (visibility == View.VISIBLE) {
            startTicking()
        } else {
            stopTicking()
            dismissExposurePanel()
        }
    }

    private fun startTicking() {
        if (handler != null) return
        handler = Handler(Looper.getMainLooper()).also {
            it.postDelayed(refreshRunnable, REFRESH_INTERVAL_MS)
        }
    }

    private fun stopTicking() {
        handler?.removeCallbacks(refreshRunnable)
        handler = null
    }

    companion object {
        const val KEY_ENABLED = "preference_shutter_priority_enabled"
        const val KEY_SHUTTER_NS = "preference_shutter_priority_shutter_ns"
        private const val REFRESH_INTERVAL_MS = 150L
    }
}
