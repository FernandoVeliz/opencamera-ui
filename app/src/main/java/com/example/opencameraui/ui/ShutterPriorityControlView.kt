package com.example.opencameraui.ui

import android.app.Dialog
import android.content.Context
import android.content.res.ColorStateList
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
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import com.example.opencameraui.exposure.ExposureLimit
import com.example.opencameraui.exposure.IsoOption
import com.example.opencameraui.exposure.IsoOptions
import com.example.opencameraui.exposure.ShutterSpeedOption
import com.example.opencameraui.exposure.ShutterSpeedOptions
import net.sourceforge.opencamera.R
import net.sourceforge.opencamera.preview.Preview

/** Immutable exposure state shared with the modern Compose camera screen. */
data class ExposureUiSnapshot(
    val available: Boolean,
    val accent: Boolean,
    val autoShutter: Boolean,
    val autoIso: Boolean,
    val badge: String,
    val title: String,
    val pillStatus: String,
    val panelStatus: String,
    val statusColor: Int,
    val shutterValueNs: Long,
    val isoValue: Int,
    val shutterOptions: List<ShutterSpeedOption>,
    val isoOptions: List<IsoOption>,
    val shutterIndex: Int,
    val isoIndex: Int,
    val shutterValueLabel: String,
    val isoValueLabel: String,
    val canManual: Boolean,
) {
    companion object {
        val UNAVAILABLE = ExposureUiSnapshot(
            available = false,
            accent = false,
            autoShutter = true,
            autoIso = true,
            badge = "A",
            title = "",
            pillStatus = "",
            panelStatus = "",
            statusColor = 0,
            shutterValueNs = 0L,
            isoValue = 0,
            shutterOptions = emptyList(),
            isoOptions = emptyList(),
            shutterIndex = 0,
            isoIndex = 0,
            shutterValueLabel = "",
            isoValueLabel = "",
            canManual = false,
        )
    }
}

/**
 * Visible exposure control for the current (legacy) camera screen.
 *
 * A compact pill summarises the exposure program:
 *   A - automatic shutter and automatic ISO
 *   S - manual shutter, automatic ISO (shutter priority)
 *   I - automatic shutter, manual ISO (ISO priority)
 *   M - manual shutter and manual ISO
 *
 * Tapping the pill opens a bottom sheet with independent Auto toggles and one-third-stop sliders
 * for shutter speed and ISO. Dragging a slider takes that control out of Auto. Tapping AUTO hands
 * it back to the camera's control loop.
 *
 * This self-contained overlay sits on top of the legacy UI until the modern camera screen
 * replaces it. It uses the same Preview exposure API the modern screen will use.
 */
class ShutterPriorityControlView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : LinearLayout(context, attrs) {
    private enum class Program { AUTO, SHUTTER_PRIORITY, ISO_PRIORITY, MANUAL }

    private data class UiState(
        val program: Program,
        val autoShutter: Boolean,
        val autoIso: Boolean,
        val shutterValueNs: Long,
        val isoValue: Int,
        val badge: String,
        val title: String,
        val pillStatus: String,
        val panelStatus: String,
        val statusColor: Int,
    )

    private val density = resources.displayMetrics.density
    private val prefs = PreferenceManager.getDefaultSharedPreferences(context.applicationContext)

    // Translucent surfaces keep the viewfinder visible behind the pill and exposure sheet.
    // The sheet is ~87% opaque: enough scene shows through to judge exposure, while text stays
    // readable and underlying camera controls only faintly bleed through.
    private val colorSurface = Color.argb(223, 18, 22, 28)
    private val colorRaised = Color.argb(235, 38, 45, 56)
    private val colorTextPrimary = Color.WHITE
    private val colorTextSecondary = Color.rgb(184, 194, 208)
    private val colorAccent = Color.rgb(77, 222, 196)
    private val colorOnAccent = Color.rgb(4, 36, 31)
    private val colorWarning = Color.rgb(255, 181, 71)
    private val colorStroke = Color.argb(46, 255, 255, 255)
    private val colorTrack = Color.rgb(58, 66, 80)

    private var preview: Preview? = null
    private var handler: Handler? = null
    private var actionMessage: String? = null
    private var suppressSliderCallbacks = false

    private var shutterOptions: List<ShutterSpeedOption> = ShutterSpeedOptions.allPresets()
    private var isoOptions: List<IsoOption> = IsoOptions.available(50, 128_000)

    private lateinit var pill: LinearLayout
    private lateinit var badge: TextView
    private lateinit var title: TextView
    private lateinit var subtitle: TextView

    private var panelDialog: Dialog? = null
    private var shutterAutoButton: TextView? = null
    private var isoAutoButton: TextView? = null
    private var shutterSeekBar: SeekBar? = null
    private var isoSeekBar: SeekBar? = null
    private var shutterValueView: TextView? = null
    private var isoValueView: TextView? = null
    private var shutterMinLabel: TextView? = null
    private var shutterMaxLabel: TextView? = null
    private var isoMinLabel: TextView? = null
    private var isoMaxLabel: TextView? = null
    private var panelStatus: TextView? = null

    private val refreshRunnable = object : Runnable {
        override fun run() {
            updateNow()
            handler?.postDelayed(this, REFRESH_INTERVAL_MS)
        }
    }

    init {
        migrateLegacyPreferences()
        orientation = VERTICAL
        gravity = Gravity.CENTER
        visibility = View.GONE
        buildPill()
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
            background = roundedBackground(Color.argb(218, 18, 22, 28), 26f, colorStroke)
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

    // ----- Preferences -------------------------------------------------------------------------

    private fun migrateLegacyPreferences() {
        val editor = prefs.edit()
        var changed = false
        if (prefs.contains(LEGACY_KEY_ENABLED) || prefs.contains(LEGACY_KEY_SHUTTER_NS)) {
            if (!prefs.contains(KEY_AUTO_SHUTTER) && !prefs.contains(KEY_AUTO_ISO)) {
                val legacyEnabled = prefs.getBoolean(LEGACY_KEY_ENABLED, false)
                val legacyShutter = prefs.getLong(LEGACY_KEY_SHUTTER_NS, ShutterSpeedOptions.DEFAULT_SHUTTER_NS)
                editor.putBoolean(KEY_AUTO_SHUTTER, !legacyEnabled)
                editor.putBoolean(KEY_AUTO_ISO, true)
                editor.putLong(KEY_SHUTTER_NS, legacyShutter)
                editor.putInt(KEY_ISO, IsoOptions.DEFAULT_ISO)
            }
            editor.remove(LEGACY_KEY_ENABLED).remove(LEGACY_KEY_SHUTTER_NS)
            changed = true
        }
        if (changed) editor.apply()
    }

    private fun isShutterAutoPref(): Boolean = prefs.getBoolean(KEY_AUTO_SHUTTER, true)

    private fun isIsoAutoPref(): Boolean = prefs.getBoolean(KEY_AUTO_ISO, true)

    private fun savedShutterNsPref(): Long =
        prefs.getLong(KEY_SHUTTER_NS, ShutterSpeedOptions.DEFAULT_SHUTTER_NS)
            .takeIf { it > 0L } ?: ShutterSpeedOptions.DEFAULT_SHUTTER_NS

    private fun savedIsoPref(): Int =
        prefs.getInt(KEY_ISO, IsoOptions.DEFAULT_ISO).takeIf { it > 0 } ?: IsoOptions.DEFAULT_ISO

    /** Connect the control to the preview and restore the saved exposure program. */
    fun attachPreview(preview: Preview) {
        this.preview = preview
        preview.setExposureControl(
            isShutterAutoPref(),
            savedShutterNsPref(),
            isIsoAutoPref(),
            savedIsoPref(),
        )
        if (isAttachedToWindow) startTicking()
        updateNow()
    }

    // ----- Actions -----------------------------------------------------------------------------

    private fun applyExposureSettings(autoShutter: Boolean, shutterNs: Long, autoIso: Boolean, iso: Int): Boolean {
        val p = preview ?: return false
        if (!autoShutter && shutterNs <= 0L) return false
        if (!autoIso && iso <= 0) return false
        val accepted = p.setExposureControl(autoShutter, shutterNs, autoIso, iso)
        if (accepted) {
            actionMessage = null
            prefs.edit()
                .putBoolean(KEY_AUTO_SHUTTER, autoShutter)
                .putLong(KEY_SHUTTER_NS, shutterNs)
                .putBoolean(KEY_AUTO_ISO, autoIso)
                .putInt(KEY_ISO, iso)
                .apply()
        } else {
            actionMessage = context.getString(R.string.ocui_exposure_unavailable)
        }
        updateNow()
        return accepted
    }

    /** Return both controls to automatic exposure. */
    fun selectAuto(): Boolean =
        applyExposureSettings(true, savedShutterNsPref(), true, savedIsoPref())

    /** Take manual control of shutter speed (keeping the current ISO Auto/manual state). */
    fun selectShutterSpeed(shutterSpeedNs: Long): Boolean =
        applyExposureSettings(false, shutterSpeedNs, isIsoAutoPref(), savedIsoPref())

    /** Take manual control of ISO (keeping the current shutter Auto/manual state). */
    fun selectIso(iso: Int): Boolean =
        applyExposureSettings(isShutterAutoPref(), savedShutterNsPref(), false, iso)

    fun setShutterAuto(auto: Boolean): Boolean =
        applyExposureSettings(auto, savedShutterNsPref(), isIsoAutoPref(), savedIsoPref())

    fun setIsoAuto(auto: Boolean): Boolean =
        applyExposureSettings(isShutterAutoPref(), savedShutterNsPref(), auto, savedIsoPref())

    /** AUTO button for shutter: turning Auto off seeds the slider from the current automatic value. */
    fun toggleShutterAuto() {
        if (isShutterAutoPref()) {
            val p = preview ?: return
            val current = actualAutoShutter(p) ?: savedShutterNsPref()
            val option = nearestShutter(currentShutterOptions(p), current)
            applyExposureSettings(false, option.nanoseconds, isIsoAutoPref(), savedIsoPref())
        } else {
            applyExposureSettings(true, savedShutterNsPref(), isIsoAutoPref(), savedIsoPref())
        }
    }

    /** AUTO button for ISO: turning Auto off seeds the slider from the current automatic ISO. */
    fun toggleIsoAuto() {
        if (isIsoAutoPref()) {
            val p = preview ?: return
            val seed = when {
                p.isShutterPriorityActive() || p.isShutterPriorityWaitingForBaseline() -> p.getShutterPriorityIso()
                else -> actualAutoIso(p) ?: savedIsoPref()
            }
            val option = nearestIso(currentIsoOptions(p), seed)
            applyExposureSettings(isShutterAutoPref(), savedShutterNsPref(), false, option.value)
        } else {
            applyExposureSettings(isShutterAutoPref(), savedShutterNsPref(), true, savedIsoPref())
        }
    }

    /** Open the exposure sheet, if a preview is attached. */
    fun showExposurePanel() {
        val p = preview ?: return
        ensurePanel()
        refreshOptions(p)
        val dialog = panelDialog ?: return
        if (!dialog.isShowing) dialog.show()
        // Avoid showing a ghost of the pill through the translucent sheet.
        pill.visibility = View.INVISIBLE
        updateNow()
    }

    fun dismissExposurePanel() {
        panelDialog?.takeIf { it.isShowing }?.dismiss()
    }

    fun isPanelShowing(): Boolean = panelDialog?.isShowing == true

    // ----- Options and state -------------------------------------------------------------------

    private fun currentShutterOptions(p: Preview): List<ShutterSpeedOption> {
        val controller = p.getCameraController()
        if (controller != null) {
            val min = p.getMinimumExposureTime()
            val max = p.getMaximumExposureTime()
            if (min > 0L && max >= min) return ShutterSpeedOptions.available(min, max)
        }
        return ShutterSpeedOptions.allPresets()
    }

    private fun currentIsoOptions(p: Preview): List<IsoOption> {
        val controller = p.getCameraController()
        if (controller != null) {
            val min = p.getMinimumISO()
            val max = p.getMaximumISO()
            if (min > 0 && max >= min) return IsoOptions.available(min, max)
        }
        return IsoOptions.available(50, 128_000)
    }

    private fun actualAutoIso(p: Preview): Int? {
        val controller = p.getCameraController() ?: return null
        return if (controller.captureResultHasIso()) controller.captureResultIso() else null
    }

    private fun actualAutoShutter(p: Preview): Long? {
        val controller = p.getCameraController() ?: return null
        return if (controller.captureResultHasExposureTime()) controller.captureResultExposureTime() else null
    }

    private fun nearestShutter(options: List<ShutterSpeedOption>, nanoseconds: Long): ShutterSpeedOption {
        val safe = if (nanoseconds > 0L) nanoseconds else ShutterSpeedOptions.DEFAULT_SHUTTER_NS
        return if (options.isEmpty()) ShutterSpeedOption(safe, ShutterSpeedOptions.labelFor(safe))
        else ShutterSpeedOptions.nearestOption(options, safe)
    }

    private fun nearestIso(options: List<IsoOption>, iso: Int): IsoOption {
        val safe = if (iso > 0) iso else IsoOptions.DEFAULT_ISO
        return if (options.isEmpty()) IsoOption(safe) else IsoOptions.nearestOption(options, safe)
    }

    /** Current options and display state for the modern Compose screen. */
    fun snapshot(): ExposureUiSnapshot {
        val p = preview ?: return ExposureUiSnapshot.UNAVAILABLE
        val state = computeState(p)
        val shutterOpts = currentShutterOptions(p)
        val isoOpts = currentIsoOptions(p)
        val sIndex = shutterIndexOf(shutterOpts, state.shutterValueNs)
        val iIndex = isoIndexOf(isoOpts, state.isoValue)
        val autoLabel = context.getString(R.string.ocui_exposure_auto_value)
        return ExposureUiSnapshot(
            available = true,
            accent = state.program != Program.AUTO,
            autoShutter = state.autoShutter,
            autoIso = state.autoIso,
            badge = state.badge,
            title = state.title,
            pillStatus = state.pillStatus,
            panelStatus = state.panelStatus,
            statusColor = state.statusColor,
            shutterValueNs = state.shutterValueNs,
            isoValue = state.isoValue,
            shutterOptions = shutterOpts,
            isoOptions = isoOpts,
            shutterIndex = sIndex,
            isoIndex = iIndex,
            shutterValueLabel = if (state.autoShutter) autoLabel
                else shutterOpts.getOrNull(sIndex)?.label ?: ShutterSpeedOptions.labelFor(state.shutterValueNs),
            isoValueLabel = if (state.autoIso) autoLabel
                else isoOpts.getOrNull(iIndex)?.label ?: IsoOptions.labelFor(state.isoValue),
            canManual = p.getCameraController() != null && p.supportsExposureControl(),
        )
    }

    private fun shutterIndexOf(options: List<ShutterSpeedOption>, nanoseconds: Long): Int {
        if (options.isEmpty()) return 0
        val nearest = nearestShutter(options, nanoseconds)
        return options.indexOfFirst { it.nanoseconds == nearest.nanoseconds }.coerceAtLeast(0)
    }

    private fun isoIndexOf(options: List<IsoOption>, iso: Int): Int {
        if (options.isEmpty()) return 0
        val nearest = nearestIso(options, iso)
        return options.indexOfFirst { it.value == nearest.value }.coerceAtLeast(0)
    }

    private fun computeState(p: Preview): UiState {
        val autoShutter = isShutterAutoPref()
        val autoIso = isIsoAutoPref()
        val savedShutter = savedShutterNsPref()
        val savedIso = savedIsoPref()
        val cameraReady = p.getCameraController() != null
        val canManual = cameraReady && p.supportsExposureControl()
        if (actionMessage != null && canManual) actionMessage = null

        val program = when {
            autoShutter && autoIso -> Program.AUTO
            !autoShutter && autoIso -> Program.SHUTTER_PRIORITY
            autoShutter -> Program.ISO_PRIORITY
            else -> Program.MANUAL
        }
        return when (program) {
            Program.AUTO -> autoState(p, savedShutter, savedIso)
            Program.SHUTTER_PRIORITY -> shutterPriorityState(p, cameraReady, savedShutter, savedIso)
            Program.ISO_PRIORITY -> isoPriorityState(p, cameraReady, savedShutter, savedIso)
            Program.MANUAL -> manualState(p, cameraReady, canManual, savedShutter, savedIso)
        }
    }

    private fun autoState(p: Preview, savedShutter: Long, savedIso: Int): UiState {
        val shutter = actualAutoShutter(p) ?: savedShutter
        val iso = actualAutoIso(p) ?: savedIso
        val message = actionMessage
        return UiState(
            program = Program.AUTO,
            autoShutter = true,
            autoIso = true,
            shutterValueNs = shutter,
            isoValue = iso,
            badge = context.getString(R.string.ocui_exposure_badge_auto),
            title = context.getString(R.string.ocui_exposure_auto_title),
            pillStatus = if (message != null) context.getString(R.string.ocui_exposure_unavailable_short)
            else context.getString(R.string.ocui_exposure_auto_pill_status),
            panelStatus = message ?: context.getString(R.string.ocui_exposure_auto_panel_status),
            statusColor = if (message != null) colorWarning else colorTextSecondary,
        )
    }

    private fun shutterPriorityState(p: Preview, cameraReady: Boolean, savedShutter: Long, savedIso: Int): UiState {
        val options = currentShutterOptions(p)
        val waiting = p.isShutterPriorityWaitingForBaseline()
        val active = p.isShutterPriorityActive()
        val rawShutter = if ((active || waiting) && p.getShutterPriorityShutterTime() > 0L) {
            p.getShutterPriorityShutterTime()
        } else {
            savedShutter
        }
        val shutter = nearestShutter(options, rawShutter).nanoseconds
        val shutterLabel = ShutterSpeedOptions.labelFor(shutter)
        val liveIso = p.getShutterPriorityIso()
        val sliderIso = if (liveIso > 0) liveIso else (actualAutoIso(p) ?: savedIso)

        fun state(pill: String, panel: String, color: Int) = UiState(
            program = Program.SHUTTER_PRIORITY,
            autoShutter = false,
            autoIso = true,
            shutterValueNs = shutter,
            isoValue = sliderIso,
            badge = context.getString(R.string.ocui_exposure_badge_shutter),
            title = shutterLabel,
            pillStatus = pill,
            panelStatus = panel,
            statusColor = color,
        )

        if (!cameraReady) {
            val starting = context.getString(R.string.ocui_exposure_starting)
            return state(starting, starting, colorTextSecondary)
        }
        if (waiting) {
            val metering = context.getString(R.string.ocui_exposure_metering_baseline)
            return state(metering, metering, colorTextSecondary)
        }
        if (active) {
            return when {
                p.getShutterPriorityLimit() == ExposureLimit.TOO_DARK -> state(
                    context.getString(R.string.ocui_exposure_iso_dark, liveIso),
                    context.getString(R.string.ocui_exposure_too_dark_panel, liveIso, shutterLabel),
                    colorWarning,
                )
                p.getShutterPriorityLimit() == ExposureLimit.TOO_BRIGHT -> state(
                    context.getString(R.string.ocui_exposure_iso_bright, liveIso),
                    context.getString(R.string.ocui_exposure_too_bright_panel, liveIso, shutterLabel),
                    colorWarning,
                )
                p.isShutterPriorityConverged() -> state(
                    context.getString(R.string.ocui_exposure_iso_ready, liveIso),
                    context.getString(R.string.ocui_exposure_iso_ready_panel, liveIso),
                    colorAccent,
                )
                else -> state(
                    context.getString(R.string.ocui_exposure_iso_adjusting, liveIso),
                    context.getString(R.string.ocui_exposure_iso_adjusting_panel, liveIso),
                    colorTextSecondary,
                )
            }
        }
        if (p.isTakingPhotoOrOnTimer()) {
            val holding = context.getString(R.string.ocui_exposure_holding)
            return state(holding, holding, colorTextSecondary)
        }
        if (!p.supportsShutterPriority()) {
            return state(
                context.getString(R.string.ocui_exposure_unavailable_short),
                context.getString(R.string.ocui_exposure_unavailable),
                colorWarning,
            )
        }
        val starting = context.getString(R.string.ocui_exposure_starting)
        return state(starting, starting, colorTextSecondary)
    }

    private fun isoPriorityState(p: Preview, cameraReady: Boolean, savedShutter: Long, savedIso: Int): UiState {
        val shutterOptions = currentShutterOptions(p)
        val isoOptionsNow = currentIsoOptions(p)
        val waiting = p.isIsoPriorityWaitingForBaseline()
        val active = p.isIsoPriorityActive()
        val iso = nearestIso(isoOptionsNow, savedIso).value
        val isoLabel = IsoOptions.labelFor(iso)
        val rawShutter = when {
            active && p.getIsoPriorityShutterTime() > 0L -> p.getIsoPriorityShutterTime()
            waiting -> actualAutoShutter(p) ?: savedShutter
            else -> actualAutoShutter(p) ?: savedShutter
        }
        val shutter = nearestShutter(shutterOptions, rawShutter).nanoseconds

        fun state(pill: String, panel: String, color: Int) = UiState(
            program = Program.ISO_PRIORITY,
            autoShutter = true,
            autoIso = false,
            shutterValueNs = shutter,
            isoValue = iso,
            badge = context.getString(R.string.ocui_exposure_badge_iso),
            title = isoLabel,
            pillStatus = pill,
            panelStatus = panel,
            statusColor = color,
        )

        if (!cameraReady) {
            val starting = context.getString(R.string.ocui_exposure_starting_auto_shutter)
            return state(starting, starting, colorTextSecondary)
        }
        if (waiting) {
            val metering = context.getString(R.string.ocui_exposure_metering_baseline)
            return state(metering, metering, colorTextSecondary)
        }
        if (active) {
            val shutterLabel = ShutterSpeedOptions.labelFor(p.getIsoPriorityShutterTime())
            return when {
                p.getIsoPriorityLimit() == ExposureLimit.TOO_DARK -> state(
                    context.getString(R.string.ocui_exposure_iso_priority_dark, shutterLabel),
                    context.getString(R.string.ocui_exposure_iso_priority_dark_panel, iso),
                    colorWarning,
                )
                p.getIsoPriorityLimit() == ExposureLimit.TOO_BRIGHT -> state(
                    context.getString(R.string.ocui_exposure_iso_priority_bright, shutterLabel),
                    context.getString(R.string.ocui_exposure_iso_priority_bright_panel, iso),
                    colorWarning,
                )
                p.isIsoPriorityConverged() -> state(
                    context.getString(R.string.ocui_exposure_iso_priority_ready, shutterLabel),
                    context.getString(R.string.ocui_exposure_iso_priority_ready_panel, shutterLabel, iso),
                    colorAccent,
                )
                else -> state(
                    context.getString(R.string.ocui_exposure_iso_priority_adjusting, shutterLabel),
                    context.getString(R.string.ocui_exposure_iso_priority_adjusting_panel, shutterLabel, iso),
                    colorTextSecondary,
                )
            }
        }
        if (p.isTakingPhotoOrOnTimer()) {
            val holding = context.getString(R.string.ocui_exposure_holding)
            return state(holding, holding, colorTextSecondary)
        }
        if (!p.supportsIsoPriority()) {
            return state(
                context.getString(R.string.ocui_exposure_unavailable_short),
                context.getString(R.string.ocui_exposure_unavailable),
                colorWarning,
            )
        }
        val starting = context.getString(R.string.ocui_exposure_starting_auto_shutter)
        return state(starting, starting, colorTextSecondary)
    }

    private fun manualState(p: Preview, cameraReady: Boolean, canManual: Boolean, savedShutter: Long, savedIso: Int): UiState {
        val shutter = nearestShutter(currentShutterOptions(p), savedShutter).nanoseconds
        val iso = nearestIso(currentIsoOptions(p), savedIso).value
        val shutterLabel = ShutterSpeedOptions.labelFor(shutter)
        val isoLabel = IsoOptions.labelFor(iso)
        val active = p.isManualExposureActive()
        val titleText = context.getString(R.string.ocui_exposure_manual_title, shutterLabel, isoLabel)
        val badgeText = context.getString(R.string.ocui_exposure_badge_manual)

        fun state(pill: String, panel: String, color: Int) = UiState(
            program = Program.MANUAL,
            autoShutter = false,
            autoIso = false,
            shutterValueNs = shutter,
            isoValue = iso,
            badge = badgeText,
            title = titleText,
            pillStatus = pill,
            panelStatus = panel,
            statusColor = color,
        )

        if (!cameraReady) {
            val applying = context.getString(R.string.ocui_exposure_manual_applying)
            return state(applying, applying, colorTextSecondary)
        }
        // While capturing, supportsExposureControl() is temporarily false even though the already
        // applied manual exposure remains valid. Check the active state before capability.
        if (active) {
            return state(
                context.getString(R.string.ocui_exposure_manual_status),
                context.getString(R.string.ocui_exposure_manual_panel_status),
                colorAccent,
            )
        }
        if (p.isTakingPhotoOrOnTimer()) {
            val holding = context.getString(R.string.ocui_exposure_holding)
            return state(holding, holding, colorTextSecondary)
        }
        if (!canManual) {
            return state(
                context.getString(R.string.ocui_exposure_unavailable_short),
                context.getString(R.string.ocui_exposure_unavailable),
                colorWarning,
            )
        }
        val applying = context.getString(R.string.ocui_exposure_manual_applying)
        return state(applying, applying, colorTextSecondary)
    }

    // ----- Pill and sheet binding --------------------------------------------------------------

    private fun updateNow() {
        val p = preview ?: return
        if (p.isVideo()) {
            visibility = View.GONE
            dismissExposurePanel()
            return
        }
        visibility = View.VISIBLE
        val state = computeState(p)
        val accent = state.program != Program.AUTO

        badge.text = state.badge
        badge.background = roundedBackground(if (accent) colorAccent else colorRaised, 17f)
        badge.setTextColor(if (accent) colorOnAccent else colorTextPrimary)
        title.text = state.title
        subtitle.text = state.pillStatus
        subtitle.setTextColor(state.statusColor)
        pill.contentDescription = context.getString(
            R.string.ocui_exposure_open_cd,
            state.title,
            state.pillStatus,
        )

        if (panelDialog?.isShowing == true) bindPanel(state)
    }

    private fun bindPanel(state: UiState) {
        styleAutoButton(shutterAutoButton, state.autoShutter)
        styleAutoButton(isoAutoButton, state.autoIso)

        val shutterIndex = indexOfNearestShutter(state.shutterValueNs)
        val isoIndex = indexOfNearestIso(state.isoValue)

        suppressSliderCallbacks = true
        shutterSeekBar?.let { bar ->
            bar.max = (shutterOptions.size - 1).coerceAtLeast(0)
            bar.progress = shutterIndex
            // Keep the slider touchable in Auto: the first drag takes manual control. It is dimmed
            // and its thumb tracks the live automatic value until then.
            bar.alpha = if (state.autoShutter) 0.55f else 1f
        }
        isoSeekBar?.let { bar ->
            bar.max = (isoOptions.size - 1).coerceAtLeast(0)
            bar.progress = isoIndex
            bar.alpha = if (state.autoIso) 0.55f else 1f
        }
        suppressSliderCallbacks = false

        shutterValueView?.text = if (state.autoShutter) {
            context.getString(R.string.ocui_exposure_auto_value)
        } else {
            shutterOptions.getOrNull(shutterIndex)?.label ?: ShutterSpeedOptions.labelFor(state.shutterValueNs)
        }
        isoValueView?.text = if (state.autoIso) {
            context.getString(R.string.ocui_exposure_auto_value)
        } else {
            isoOptions.getOrNull(isoIndex)?.label ?: IsoOptions.labelFor(state.isoValue)
        }
        panelStatus?.text = state.panelStatus
        panelStatus?.setTextColor(state.statusColor)
    }

    private fun styleAutoButton(button: TextView?, auto: Boolean) {
        button ?: return
        button.background = roundedBackground(if (auto) colorAccent else colorRaised, 12f)
        button.setTextColor(if (auto) colorOnAccent else colorTextSecondary)
        button.setTypeface(Typeface.DEFAULT, if (auto) Typeface.BOLD else Typeface.NORMAL)
        button.isSelected = auto
    }

    private fun indexOfNearestShutter(nanoseconds: Long): Int {
        if (shutterOptions.isEmpty()) return 0
        val nearest = nearestShutter(shutterOptions, nanoseconds)
        return shutterOptions.indexOfFirst { it.nanoseconds == nearest.nanoseconds }.coerceAtLeast(0)
    }

    private fun indexOfNearestIso(iso: Int): Int {
        if (isoOptions.isEmpty()) return 0
        val nearest = nearestIso(isoOptions, iso)
        return isoOptions.indexOfFirst { it.value == nearest.value }.coerceAtLeast(0)
    }

    private fun refreshOptions(p: Preview) {
        shutterOptions = currentShutterOptions(p)
        isoOptions = currentIsoOptions(p)
        suppressSliderCallbacks = true
        shutterSeekBar?.max = (shutterOptions.size - 1).coerceAtLeast(0)
        isoSeekBar?.max = (isoOptions.size - 1).coerceAtLeast(0)
        suppressSliderCallbacks = false
        shutterMinLabel?.text = shutterOptions.firstOrNull()?.label.orEmpty()
        shutterMaxLabel?.text = shutterOptions.lastOrNull()?.label.orEmpty()
        isoMinLabel?.text = isoOptions.firstOrNull()?.label.orEmpty()
        isoMaxLabel?.text = isoOptions.lastOrNull()?.label.orEmpty()
    }

    // ----- Sheet construction ------------------------------------------------------------------

    private fun autoButtonView(onClick: () -> Unit): TextView {
        return TextView(context).apply {
            text = context.getString(R.string.ocui_exposure_auto_toggle)
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setPadding(dp(10), 0, dp(10), 0)
            minWidth = dp(62)
            minHeight = dp(34)
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
        }
    }

    private fun rangeLabel(gravity: Int): TextView {
        return TextView(context).apply {
            this.gravity = gravity
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setTextColor(colorTextSecondary)
            maxLines = 1
        }
    }

    private fun styleSlider(bar: SeekBar) {
        bar.splitTrack = false
        bar.progressTintList = ColorStateList.valueOf(colorAccent)
        bar.thumbTintList = ColorStateList.valueOf(colorAccent)
        bar.progressBackgroundTintList = ColorStateList.valueOf(colorTrack)
        bar.minimumHeight = dp(40)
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
        }
        root.addView(description, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(4)
        })

        fun buildControlRow(sectionText: String): Triple<LinearLayout, TextView, TextView> {
            val row = LinearLayout(context).apply {
                orientation = HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val section = TextView(context).apply {
                text = sectionText
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                setTypeface(Typeface.DEFAULT, Typeface.BOLD)
                letterSpacing = 0.1f
                setTextColor(colorTextSecondary)
            }
            val value = TextView(context).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                setTypeface(Typeface.DEFAULT, Typeface.BOLD)
                setTextColor(colorTextPrimary)
                maxLines = 1
            }
            row.addView(section, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(value, LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                marginEnd = dp(10)
            })
            return Triple(row, value, section)
        }

        // Shutter speed section
        shutterAutoButton = autoButtonView { toggleShutterAuto() }
        val (shutterRow, shutterValue, _) = buildControlRow(context.getString(R.string.ocui_exposure_shutter_section))
        shutterValueView = shutterValue
        shutterRow.addView(shutterAutoButton, LayoutParams(dp(64), dp(34)))
        root.addView(shutterRow, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(16)
        })

        shutterSeekBar = SeekBar(context).apply {
            max = (shutterOptions.size - 1).coerceAtLeast(0)
            styleSlider(this)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    if (!fromUser || suppressSliderCallbacks) return
                    val option = shutterOptions.getOrNull(progress) ?: return
                    applyExposureSettings(false, option.nanoseconds, isIsoAutoPref(), savedIsoPref())
                }

                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) { updateNow() }
            })
        }
        root.addView(shutterSeekBar, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        val shutterRangeRow = LinearLayout(context).apply { orientation = HORIZONTAL }
        shutterMinLabel = rangeLabel(Gravity.START)
        shutterMaxLabel = rangeLabel(Gravity.END)
        shutterRangeRow.addView(shutterMinLabel, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        shutterRangeRow.addView(shutterMaxLabel, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        root.addView(shutterRangeRow, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        // ISO section
        isoAutoButton = autoButtonView { toggleIsoAuto() }
        val (isoRow, isoValue, _) = buildControlRow(context.getString(R.string.ocui_exposure_iso_section))
        isoValueView = isoValue
        isoRow.addView(isoAutoButton, LayoutParams(dp(64), dp(34)))
        root.addView(isoRow, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(14)
        })

        isoSeekBar = SeekBar(context).apply {
            max = (isoOptions.size - 1).coerceAtLeast(0)
            styleSlider(this)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    if (!fromUser || suppressSliderCallbacks) return
                    val option = isoOptions.getOrNull(progress) ?: return
                    applyExposureSettings(isShutterAutoPref(), savedShutterNsPref(), false, option.value)
                }

                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) { updateNow() }
            })
        }
        root.addView(isoSeekBar, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        val isoRangeRow = LinearLayout(context).apply { orientation = HORIZONTAL }
        isoMinLabel = rangeLabel(Gravity.START)
        isoMaxLabel = rangeLabel(Gravity.END)
        isoRangeRow.addView(isoMinLabel, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        isoRangeRow.addView(isoMaxLabel, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        root.addView(isoRangeRow, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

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
            setLineSpacing(dp(2).toFloat(), 1f)
        }
        root.addView(note, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(6)
        })

        dialog.setContentView(root)
        dialog.window?.let { window ->
            window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            // No dim scrim or shadow backdrop: the viewfinder must remain visible and undimmed
            // behind the translucent sheet. The sheet provides its own contrast.
            window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            window.attributes = window.attributes.apply { dimAmount = 0f }
            window.setGravity(Gravity.BOTTOM)
            window.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT)
        }
        dialog.setOnShowListener {
            dialog.window?.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            dialog.window?.attributes = dialog.window?.attributes?.apply { dimAmount = 0f }
            dialog.window?.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT)
            dialog.window?.setGravity(Gravity.BOTTOM)
        }
        dialog.setOnDismissListener {
            pill.visibility = View.VISIBLE
        }
        panelDialog = dialog
    }

    // ----- Lifecycle and polling ---------------------------------------------------------------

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
        const val KEY_AUTO_SHUTTER = "preference_exposure_auto_shutter"
        const val KEY_AUTO_ISO = "preference_exposure_auto_iso"
        const val KEY_SHUTTER_NS = "preference_exposure_shutter_ns"
        const val KEY_ISO = "preference_exposure_iso"

        private const val LEGACY_KEY_ENABLED = "preference_shutter_priority_enabled"
        private const val LEGACY_KEY_SHUTTER_NS = "preference_shutter_priority_shutter_ns"
        private const val REFRESH_INTERVAL_MS = 150L
    }
}
