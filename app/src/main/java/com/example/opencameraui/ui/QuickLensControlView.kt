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
import android.os.SystemClock
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.example.opencameraui.lens.QuickLens
import com.example.opencameraui.lens.QuickLensSelection
import net.sourceforge.opencamera.MainActivity
import net.sourceforge.opencamera.R
import net.sourceforge.opencamera.preview.Preview
import kotlin.math.abs

/**
 * Quick rear-lens row with an Edit sheet for assigning which physical lenses are shown.
 *
 * Lens labels and physical camera IDs come from [MainActivity.getQuickBackLenses] (computed from
 * field of view relative to the primary lens). The row is shown only when a back camera is active;
 * switching lenses uses the already-tested [MainActivity.selectBackLens] path.
 */
class QuickLensControlView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : LinearLayout(context, attrs) {
    private val density = resources.displayMetrics.density
    private val handler = Handler(Looper.getMainLooper())

    private val colorBarBackground = Color.argb(210, 18, 22, 28)
    private val colorPanelSurface = Color.argb(223, 18, 22, 28)
    private val colorRaised = Color.argb(235, 38, 45, 56)
    private val colorStroke = Color.argb(46, 255, 255, 255)
    private val colorAccent = Color.rgb(77, 222, 196)
    private val colorOnAccent = Color.rgb(4, 36, 31)
    private val colorTextPrimary = Color.WHITE
    private val colorTextSecondary = Color.rgb(184, 194, 208)

    private var preview: Preview? = null
    private var mainActivity: MainActivity? = null
    private var ticking = false
    private var lastSignature = ""
    private var switchStartedMs = 0L
    private var switchingUntilMs = 0L
    /** Fallback lens to select once the previous lens switch settles (set when hiding the active lens). */
    private var pendingFallbackLensId: String? = null

    private lateinit var lensButtonsContainer: LinearLayout
    private lateinit var editButton: TextView

    private var lensSheetDialog: Dialog? = null
    private var sheetRowsContainer: LinearLayout? = null
    private var sheetShowing = false
    private var sheetLenses: List<QuickLens> = emptyList()
    private val sheetSelectedIds = LinkedHashSet<String>()

    private val refreshRunnable = object : Runnable {
        override fun run() {
            if (!ticking) return
            updateNow()
            handler.postDelayed(this, REFRESH_INTERVAL_MS)
        }
    }

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(4), dp(4), dp(4), dp(4))
        background = roundedBackground(colorBarBackground, 21f, colorStroke)
        elevation = dp(4f).toFloat()
        visibility = View.GONE
        buildBar()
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
            setColor(colorPanelSurface)
        }
    }

    private fun buildBar() {
        lensButtonsContainer = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        addView(lensButtonsContainer, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))

        val divider = View(context).apply {
            background = roundedBackground(Color.argb(70, 255, 255, 255), 1f)
        }
        addView(divider, LayoutParams(dp(1), dp(18)).apply {
            marginStart = dp(3)
            marginEnd = dp(3)
        })

        editButton = TextView(context).apply {
            text = context.getString(R.string.ocui_lens_edit)
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTypeface(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(colorAccent)
            setPadding(dp(10), 0, dp(10), 0)
            minHeight = dp(33)
            isClickable = true
            isFocusable = true
            setOnClickListener { showLensSheet() }
        }
        addView(editButton, LayoutParams(LayoutParams.WRAP_CONTENT, dp(33)))
    }

    /** Connect the selector to the camera preview. */
    fun attachPreview(preview: Preview) {
        this.preview = preview
        this.mainActivity = context as? MainActivity
        lastSignature = ""
        switchStartedMs = 0L
        switchingUntilMs = 0L
        updateNow()
        if (isAttachedToWindow) startTicking()
    }

    /**
     * Switch to the physical rear lens [physicalId]. Returns whether the request was accepted.
     * The row is temporarily dimmed while the camera reopens.
     */
    fun selectLens(physicalId: String): Boolean {
        val p = preview ?: return false
        val activity = mainActivity ?: return false
        val now = SystemClock.elapsedRealtime()
        if (now < switchingUntilMs) return false
        if (p.isVideo() || p.getCameraController() == null || !p.isPreviewStarted()) return false
        if (p.isTakingPhotoOrOnTimer()) {
            toast(R.string.ocui_lens_wait_capture)
            return false
        }
        if (physicalId == activity.getSelectedBackLensId()) {
            val physicalActive = activity.getApplicationInterface().getCameraIdSPhysicalPref() != null
            // When the logical camera is active with zoom, still call selectBackLens() so tapping
            // the highlighted lens snaps the zoom to that lens's optical zoom. Physical cameras and
            // modes without zoom cannot snap, so they simply keep the current lens.
            if (physicalActive || !p.supportsZoom()) return true
        }
        val accepted = activity.selectBackLens(physicalId)
        if (accepted) {
            switchStartedMs = now
            switchingUntilMs = now + LENS_SWITCH_TIMEOUT_MS
            alpha = 0.6f
        }
        return accepted
    }

    /** The physical ID currently highlighted in the quick row, or null when no back lens is active. */
    fun getSelectedLensId(): String? = mainActivity?.getSelectedBackLensId()

    // ----- Lens assignment sheet ---------------------------------------------------------------

    /** Open the Quick lenses sheet, if the back camera is active. */
    fun showLensSheet() {
        val p = preview ?: return
        val activity = mainActivity ?: return
        if (sheetShowing || p.isVideo()) return
        if (activity.getSelectedBackLensId() == null) return
        ensureLensSheet()
        refreshSheetContents()
        val dialog = lensSheetDialog ?: return
        sheetShowing = true
        dialog.show()
        // Hide the row while the sheet is open so it does not ghost through the translucent panel.
        visibility = View.INVISIBLE
    }

    fun dismissLensSheet() {
        lensSheetDialog?.takeIf { it.isShowing }?.dismiss()
    }

    fun isLensSheetShowing(): Boolean = sheetShowing

    /**
     * Include or exclude [physicalId] from the quick row. Returns false for an unknown lens or
     * when trying to remove the last included lens (at least one stays on so the sheet can
     * always be reopened from the row). If the active lens is hidden, the row switches to the
     * primary lens when still shown, otherwise to the widest remaining lens.
     */
    fun setLensIncluded(physicalId: String, included: Boolean): Boolean {
        val activity = mainActivity ?: return false
        val availableIds = activity.getAvailableBackQuickLenses().map { it.physicalId }
        val currentIds = activity.getQuickBackLenses().map { it.physicalId }
        val ordered = QuickLensSelection.toggle(availableIds, currentIds, physicalId, included)
        if (ordered == null) {
            if (physicalId in availableIds && !included) toast(R.string.ocui_lens_keep_one)
            return false
        }
        applyAssignment(physicalId, included, ordered)
        return true
    }

    private fun applyAssignment(physicalId: String, included: Boolean, ordered: List<String>) {
        val activity = mainActivity ?: return
        val currentIds = activity.getQuickBackLenses().map { it.physicalId }
        val selectedBefore = activity.getSelectedBackLensId()
        if (ordered != currentIds) activity.assignQuickBackLenses(ordered)
        sheetSelectedIds.clear()
        sheetSelectedIds.addAll(ordered)
        if (sheetShowing) rebuildSheetRows()
        lastSignature = ""
        if (!included && selectedBefore == physicalId) {
            val fallback = QuickLensSelection.fallbackLens(activity.getQuickBackLenses())
            if (fallback != null) {
                pendingFallbackLensId = fallback.physicalId
                if (selectLens(fallback.physicalId)) pendingFallbackLensId = null
            }
        }
        updateNow()
    }

    /** Restore the default selection: every physical rear lens, widest to narrowest. */
    fun resetLensDefaults() {
        val activity = mainActivity ?: return
        activity.resetQuickBackLenses()
        val restored = activity.getQuickBackLenses().map { it.physicalId }
        sheetSelectedIds.clear()
        sheetSelectedIds.addAll(restored)
        if (sheetShowing) rebuildSheetRows()
        lastSignature = ""
        updateNow()
    }

    private fun refreshSheetContents() {
        val activity = mainActivity ?: return
        sheetLenses = activity.getAvailableBackQuickLenses()
        sheetSelectedIds.clear()
        sheetSelectedIds.addAll(activity.getQuickBackLenses().map { it.physicalId })
        rebuildSheetRows()
    }

    private fun lensRole(lens: QuickLens, primaryFov: Double): String {
        return when {
            lens.isPrimary || abs(lens.horizontalFovDegrees - primaryFov) <= 2.0 ->
                context.getString(R.string.ocui_lens_role_primary)
            lens.horizontalFovDegrees > primaryFov + 5.0 ->
                context.getString(R.string.ocui_lens_role_ultrawide)
            lens.horizontalFovDegrees < primaryFov - 5.0 ->
                context.getString(R.string.ocui_lens_role_telephoto)
            else -> context.getString(R.string.ocui_lens_role_aux)
        }
    }

    private fun rebuildSheetRows() {
        val container = sheetRowsContainer ?: return
        container.removeAllViews()
        if (sheetLenses.isEmpty()) return
        val primaryFov = sheetLenses.firstOrNull { it.isPrimary }?.horizontalFovDegrees
            ?: sheetLenses.first().horizontalFovDegrees

        for ((index, lens) in sheetLenses.withIndex()) {
            val included = lens.physicalId in sheetSelectedIds
            val role = lensRole(lens, primaryFov)
            val description = context.getString(
                R.string.ocui_lens_role_fov,
                role,
                Math.round(lens.horizontalFovDegrees).toInt(),
            )
            val stateText = context.getString(
                if (included) R.string.ocui_lens_included else R.string.ocui_lens_not_included
            )

            val row = LinearLayout(context).apply {
                orientation = HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), dp(8), dp(6), dp(8))
                minimumHeight = dp(56)
                background = roundedBackground(if (included) colorRaised else Color.argb(100, 38, 45, 56), 14f)
                isClickable = true
                isFocusable = true
                contentDescription = "$description, $stateText"
                setOnClickListener { setLensIncluded(lens.physicalId, lens.physicalId !in sheetSelectedIds) }
            }

            val label = TextView(context).apply {
                text = lens.label
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                setTypeface(Typeface.DEFAULT, Typeface.BOLD)
                setTextColor(if (included) colorAccent else colorTextPrimary)
                maxLines = 1
            }
            row.addView(label, LayoutParams(dp(58), LayoutParams.WRAP_CONTENT))

            val descriptionView = TextView(context).apply {
                text = description
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setTextColor(colorTextSecondary)
                maxLines = 2
                setLineSpacing(dp(2).toFloat(), 1f)
            }
            row.addView(descriptionView, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(8)
                marginEnd = dp(6)
            })

            val checkBox = CheckBox(context).apply {
                isChecked = included
                buttonTintList = ColorStateList.valueOf(colorAccent)
                isClickable = false
                isFocusable = false
                contentDescription = null
                minimumWidth = 0
                minWidth = 0
                setPadding(0, 0, 0, 0)
            }
            row.addView(checkBox, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))

            container.addView(row, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = if (index < sheetLenses.lastIndex) dp(6) else 0
            })
        }
    }

    private fun ensureLensSheet() {
        if (lensSheetDialog != null) return
        val dialog = Dialog(context)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setCanceledOnTouchOutside(true)

        val root = LinearLayout(context).apply {
            orientation = VERTICAL
            setPadding(dp(20), dp(10), dp(20), dp(26))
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
        val title = TextView(context).apply {
            text = context.getString(R.string.ocui_lens_sheet_title)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            setTypeface(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(colorTextPrimary)
        }
        header.addView(title, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        val done = TextView(context).apply {
            text = context.getString(R.string.ocui_exposure_done)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTypeface(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(colorAccent)
            setPadding(dp(12), dp(8), dp(4), dp(8))
            isClickable = true
            isFocusable = true
            setOnClickListener { dismissLensSheet() }
        }
        header.addView(done, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        root.addView(header, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        val subtitle = TextView(context).apply {
            text = context.getString(R.string.ocui_lens_sheet_subtitle)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTextColor(colorTextSecondary)
        }
        root.addView(subtitle, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(4)
        })

        val scroll = ScrollView(context)
        sheetRowsContainer = LinearLayout(context).apply {
            orientation = VERTICAL
        }
        scroll.addView(
            sheetRowsContainer,
            ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT),
        )
        root.addView(scroll, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(14)
        })

        val reset = TextView(context).apply {
            text = context.getString(R.string.ocui_lens_sheet_reset)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTypeface(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(colorAccent)
            setPadding(dp(2), dp(10), dp(4), dp(8))
            isClickable = true
            isFocusable = true
            setOnClickListener { resetLensDefaults() }
        }
        root.addView(reset, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(4)
        })

        val note = TextView(context).apply {
            text = context.getString(R.string.ocui_lens_sheet_note)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(colorTextSecondary)
            setLineSpacing(dp(2).toFloat(), 1f)
        }
        root.addView(note, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(2)
        })

        dialog.setContentView(root)
        dialog.window?.let { window ->
            window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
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
            sheetShowing = false
            lastSignature = ""
            updateNow()
        }
        lensSheetDialog = dialog
    }

    // ----- Quick row ---------------------------------------------------------------------------

    private fun updateNow() {
        val p = preview ?: return
        val activity = mainActivity ?: return
        if (sheetShowing) {
            visibility = View.INVISIBLE
            return
        }
        val now = SystemClock.elapsedRealtime()
        val selectedId = activity.getSelectedBackLensId()
        if (p.isVideo() || selectedId == null) {
            visibility = View.GONE
            return
        }
        val controllerReady = p.getCameraController() != null
        if (controllerReady && p.isPreviewStarted() && switchStartedMs > 0L && now - switchStartedMs >= SWITCH_SETTLE_MS) {
            switchingUntilMs = 0L
        }
        val lenses = activity.getQuickBackLenses()
        val withinSwitchGrace = now < switchingUntilMs
        if (!controllerReady && (!withinSwitchGrace || lenses.isEmpty())) {
            visibility = View.GONE
            return
        }
        visibility = View.VISIBLE
        alpha = if (controllerReady) 1f else 0.6f

        // If the active lens was hidden while a previous lens switch was still settling, move to
        // the fallback lens as soon as the switch window clears. (Do not react to the active lens
        // merely not being in the quick row: pinch zoom can auto-select a hidden lens, and that
        // must not force a zoom back to the quick row.)
        val pendingFallbackId = pendingFallbackLensId
        if (pendingFallbackId != null && controllerReady && p.isPreviewStarted()
            && now >= switchingUntilMs && !p.isTakingPhotoOrOnTimer()) {
            pendingFallbackLensId = null
            selectLens(pendingFallbackId)
            return
        }

        val signature = selectedId + "|" + lenses.joinToString(",") { it.physicalId + ":" + it.label }
        if (signature != lastSignature) {
            lastSignature = signature
            rebuildLensButtons(lenses, selectedId)
        }
    }

    private fun rebuildLensButtons(lenses: List<QuickLens>, selectedId: String?) {
        lensButtonsContainer.removeAllViews()
        for ((index, lens) in lenses.withIndex()) {
            val selected = lens.physicalId == selectedId
            val button = TextView(context).apply {
                text = lens.label
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setPadding(dp(10), 0, dp(10), 0)
                minHeight = dp(33)
                minWidth = dp(40)
                isClickable = true
                isFocusable = true
                contentDescription = context.getString(R.string.ocui_lens_select_cd, lens.label)
                background = if (selected) roundedBackground(colorAccent, 15f) else roundedBackground(Color.TRANSPARENT, 15f)
                setTextColor(if (selected) colorOnAccent else colorTextPrimary)
                setTypeface(Typeface.DEFAULT, if (selected) Typeface.BOLD else Typeface.NORMAL)
                isSelected = selected
                setOnClickListener { selectLens(lens.physicalId) }
            }
            lensButtonsContainer.addView(button, LayoutParams(LayoutParams.WRAP_CONTENT, dp(33)).apply {
                if (index > 0) marginStart = dp(2)
            })
        }
    }

    private fun toast(messageRes: Int) {
        Toast.makeText(context, messageRes, Toast.LENGTH_SHORT).show()
    }

    // ----- Lifecycle ---------------------------------------------------------------------------

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (preview != null) startTicking()
    }

    override fun onDetachedFromWindow() {
        stopTicking()
        dismissLensSheet()
        lensSheetDialog = null
        sheetRowsContainer = null
        super.onDetachedFromWindow()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (preview == null) return
        if (visibility == View.VISIBLE) {
            startTicking()
        } else {
            stopTicking()
            dismissLensSheet()
        }
    }

    private fun startTicking() {
        if (ticking) return
        ticking = true
        handler.removeCallbacks(refreshRunnable)
        handler.post(refreshRunnable)
    }

    private fun stopTicking() {
        ticking = false
        handler.removeCallbacks(refreshRunnable)
    }

    companion object {
        private const val REFRESH_INTERVAL_MS = 150L
        private const val LENS_SWITCH_TIMEOUT_MS = 2500L
        private const val SWITCH_SETTLE_MS = 300L
    }
}
