package com.example.opencameraui.ui.compose

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.os.BatteryManager
import android.text.Html
import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.opencameraui.capture.CaptureFormat
import com.example.opencameraui.lens.QuickLens
import com.example.opencameraui.ui.ExposureUiSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import net.sourceforge.opencamera.PreferenceKeys
import net.sourceforge.opencamera.R
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class CameraSheet { NONE, LENSES, FORMAT, MORE }

// Legibility shadow for bare labels/sliders that float directly over the live viewfinder.
private val CameraTextShadow = Shadow(
    color = Color(0xB3000000),
    offset = Offset(0f, 1.5f),
    blurRadius = 4f,
)

// Translucent "glass" surface used by controls that sit over the full-bleed viewfinder.
private val OcGlassSurface = Color(0xBD0D0F14)
private val OcGlassSurfaceSoft = Color(0x940D0F14)
private val OcGlassStroke = Color(0x38F4F2EC)

private enum class ComposeSettingsPage {
    PHOTO, VIDEO, CONTROLS, REMOTE_CONTROL,
    PROCESSING, GUI, PREVIEW, LOCATION, SETTINGS_MANAGER, LICENCES, MISC,
}

/**
 * Modern Compose camera screen laid over the existing Open Camera preview.
 *
 * The legacy controls stay in the hierarchy underneath an opaque cover (so upstream visibility
 * code keeps working), while this screen provides the camera-facing UI: mode switch, flash,
 * shutter, gallery, camera switch, quick lenses, capture format and the exposure sheet.
 * Advanced features remain reachable through More (legacy quick-options popup) and Settings.
 */
@Composable
fun ModernCameraScreen(bridge: CameraScreenBridge) {
    OpenCamTheme {
        val context = LocalContext.current
        var state by remember { mutableStateOf(bridge.readState()) }
        var sheet by remember { mutableStateOf(CameraSheet.NONE) }
        var showSettingsHub by remember { mutableStateOf(false) }
        var settingsPage by remember { mutableStateOf<ComposeSettingsPage?>(null) }
        var settingsTarget by remember { mutableStateOf<String?>(null) }
        var showPhotoModeHelp by remember { mutableStateOf(false) }
        var quickPicker by remember { mutableStateOf<StepperPickerRequest?>(null) }
        var galleryImage by remember { mutableStateOf<ImageBitmap?>(null) }
        var lastGalleryRef by remember { mutableStateOf<Bitmap?>(null) }

        LaunchedEffect(bridge) {
            while (isActive) {
                val source = bridge.activity.gallery_bitmap
                if (source !== lastGalleryRef) {
                    lastGalleryRef = source
                    galleryImage = if (source == null || source.isRecycled) null else try {
                        source.copy(Bitmap.Config.ARGB_8888, false)?.asImageBitmap()
                    } catch (e: Exception) {
                        null
                    }
                }
                state = bridge.readState()
                delay(110)
            }
        }

        // Close a sheet automatically if its controls are no longer valid (front camera, video).
        if (sheet == CameraSheet.LENSES && state.selectedLensId == null) sheet = CameraSheet.NONE

        BackHandler(enabled = showSettingsHub || sheet != CameraSheet.NONE) {
            when {
                showSettingsHub -> {
                    if (settingsPage != null) {
                        // Back from a Compose-native category screen returns to the settings hub,
                        // except from the nested remote-control screen which returns to Camera controls.
                        settingsTarget = null
                        settingsPage = if (settingsPage == ComposeSettingsPage.REMOTE_CONTROL) {
                            ComposeSettingsPage.CONTROLS
                        } else {
                            null
                        }
                    } else {
                        settingsTarget = null
                        showSettingsHub = false
                    }
                }
                showPhotoModeHelp -> showPhotoModeHelp = false
                else -> {
                    settingsTarget = null
                    showPhotoModeHelp = false
                    sheet = CameraSheet.NONE
                }
            }
        }

        fun closePopupThen(action: () -> Unit) {
            if (state.popupOpen) bridge.closePopup()
            action()
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars),
        ) {
            val current = state
            if (showSettingsHub) {
                // Compose settings home: every category is a Compose-native screen shown in
                // place; the hub stays as state underneath so Back from a category returns to
                // the settings hub first.
                val page = settingsPage
                if (page == ComposeSettingsPage.PHOTO) {
                    PhotoSettingsScreen(
                        state = current,
                        bridge = bridge,
                        targetKey = settingsTarget,
                        onBack = { settingsTarget = null; settingsPage = null },
                    )
                } else if (page == ComposeSettingsPage.VIDEO) {
                    VideoSettingsScreen(
                        state = current,
                        bridge = bridge,
                        targetKey = settingsTarget,
                        onBack = { settingsTarget = null; settingsPage = null },
                    )
                } else if (page == ComposeSettingsPage.CONTROLS) {
                    ControlsSettingsScreen(
                        state = current,
                        bridge = bridge,
                        targetKey = settingsTarget,
                        onOpenRemoteControl = { settingsTarget = null; settingsPage = ComposeSettingsPage.REMOTE_CONTROL },
                        onBack = { settingsTarget = null; settingsPage = null },
                    )
                } else if (page == ComposeSettingsPage.REMOTE_CONTROL) {
                    RemoteControlSettingsScreen(
                        state = current,
                        bridge = bridge,
                        targetKey = settingsTarget,
                        onBack = { settingsTarget = null; settingsPage = ComposeSettingsPage.CONTROLS },
                    )
                } else if (page == ComposeSettingsPage.PROCESSING) {
                    ProcessingSettingsScreen(
                        choices = current.processingChoices,
                        targetKey = settingsTarget,
                        onSelect = { key, value -> bridge.setProcessingChoice(key, value) },
                        onBack = { settingsTarget = null; settingsPage = null },
                    )
                } else if (page == ComposeSettingsPage.GUI) {
                    GuiSettingsScreen(
                        choices = current.guiChoices,
                        toggles = current.guiToggles,
                        quickControlToggles = current.quickControlToggles,
                        targetKey = settingsTarget,
                        onChoice = { key, value -> bridge.setSettingsChoice(key, value) },
                        onToggle = { key, checked -> bridge.setSettingsToggle(key, checked) },
                        onQuickControlToggle = { key, checked -> bridge.setQuickControlToggle(key, checked) },
                        onBack = { settingsTarget = null; settingsPage = null },
                    )
                } else if (page == ComposeSettingsPage.PREVIEW) {
                    PreviewSettingsScreen(
                        choices = current.previewChoices,
                        toggles = current.previewToggles,
                        ghostImageAlpha = current.ghostImageAlpha,
                        targetKey = settingsTarget,
                        onChoice = { key, value -> bridge.setPreviewChoice(key, value) },
                        onToggle = { key, checked -> bridge.setPreviewToggle(key, checked) },
                        onStepGhostAlpha = { delta -> bridge.stepGhostImageAlpha(delta) },
                        onSetGhostAlpha = { value -> bridge.setGhostImageAlpha(value) },
                        onBack = { settingsTarget = null; settingsPage = null },
                    )
                } else if (page == ComposeSettingsPage.LOCATION) {
                    LocationSettingsScreen(
                        toggles = current.locationToggles,
                        targetKey = settingsTarget,
                        onToggle = { key, checked -> bridge.setLocationToggle(key, checked) },
                        onBack = { settingsTarget = null; settingsPage = null },
                    )
                } else if (page == ComposeSettingsPage.SETTINGS_MANAGER) {
                    SettingsManagerScreen(
                        bridge = bridge,
                        targetKey = settingsTarget,
                        onBack = { settingsTarget = null; settingsPage = null },
                    )
                } else if (page == ComposeSettingsPage.LICENCES) {
                    LicencesScreen(
                        bridge = bridge,
                        targetKey = settingsTarget,
                        onBack = { settingsTarget = null; settingsPage = null },
                    )
                } else if (page == ComposeSettingsPage.MISC) {
                    MiscSettingsScreen(
                        state = current,
                        bridge = bridge,
                        targetKey = settingsTarget,
                        onBack = { settingsTarget = null; settingsPage = null },
                    )
                } else {
                    SettingsHub(
                        state = current,
                        onOpenCategory = { categoryPage, target ->
                            sheet = CameraSheet.NONE
                            settingsTarget = target
                            settingsPage = categoryPage
                        },
                        onOpenLegacySettings = {
                            sheet = CameraSheet.NONE
                            settingsTarget = null
                            settingsPage = ComposeSettingsPage.MISC
                        },
                        onOpenMoreOptions = { target ->
                            settingsPage = null
                            showSettingsHub = false
                            showPhotoModeHelp = false
                            settingsTarget = target
                            sheet = CameraSheet.MORE
                        },
                        onRecordSearch = { term -> bridge.recordSettingsSearch(term) },
                        onClearSearchHistory = { bridge.clearSettingsSearchHistory() },
                        onDismiss = {
                            settingsTarget = null
                            settingsPage = null
                            showSettingsHub = false
                        },
                    )
                }
            } else {
            // While a sheet is open (or the preview is paused after a capture) only the sheet /
            // pause actions are drawn over the undimmed viewfinder.
            if (sheet == CameraSheet.NONE && !current.isPreviewPaused) {
                fun openQuickPickerFor(id: String) {
                    if (id == QUICK_CONTROL_TIMER && current.timerEntries.isNotEmpty()) {
                        quickPicker = StepperPickerRequest(
                            tag = "quick_timer",
                            title = context.getString(R.string.preference_timer),
                            entries = current.timerEntries,
                            selectedIndex = current.timerIndex.coerceIn(0, current.timerEntries.lastIndex),
                            onSelectIndex = { index -> bridge.selectTimer(index) },
                        )
                    } else if (id == QUICK_CONTROL_GRID && current.gridEntries.isNotEmpty()) {
                        if (current.popupOpen) bridge.closePopup()
                        quickPicker = StepperPickerRequest(
                            tag = "quick_grid",
                            title = context.getString(R.string.preference_grid),
                            entries = current.gridEntries,
                            selectedIndex = current.gridIndex.coerceIn(0, current.gridEntries.lastIndex),
                            onSelectIndex = { index -> bridge.selectGrid(index) },
                        )
                    }
                }
                BoxWithConstraints(
                    modifier = Modifier.fillMaxSize(),
                ) {
                    val compactLandscape = maxHeight < 560.dp && maxWidth > maxHeight
                    // Live viewfinder area: the real Preview renders underneath, so this overlay
                    // must stay transparent. Only the control deck paints its own surface.
                    val finderContent: @Composable (Modifier) -> Unit = { boxModifier ->
                        Box(modifier = boxModifier) {
                            Column(
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .fillMaxWidth()
                                    .padding(top = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                CameraHud(
                                    state = current,
                                    bridge = bridge,
                                    modifier = Modifier,
                                )
                                Spacer(Modifier.height(5.dp))
                                ModernTopBar(
                                    state = current,
                                    onFlash = { closePopupThen { bridge.cycleFlash() } },
                                    onFormatCycle = { closePopupThen { bridge.cycleFormat() } },
                                    onFormatLongPress = {
                                        if (current.popupOpen) bridge.closePopup()
                                        sheet = CameraSheet.FORMAT
                                    },
                                    onPhotoMode = {
                                        if (current.isVideo && !current.isVideoRecording && !current.isBusy) {
                                            closePopupThen { bridge.toggleVideoMode() }
                                        }
                                    },
                                    onVideoMode = {
                                        if (!current.isVideo && !current.isBusy) {
                                            closePopupThen { bridge.toggleVideoMode() }
                                        }
                                    },
                                    onToggleControls = {
                                        closePopupThen { bridge.setCameraControlsHidden(!current.cameraControlsHidden) }
                                    },
                                    onMore = {
                                        if (current.popupOpen) bridge.closePopup()
                                        showPhotoModeHelp = false
                                        settingsTarget = null
                                        sheet = CameraSheet.MORE
                                    },
                                    onSettings = {
                                        sheet = CameraSheet.NONE
                                        if (current.popupOpen) bridge.closePopup()
                                        settingsTarget = null
                                        settingsPage = null
                                        showSettingsHub = true
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            if (current.isVideoRecording) {
                                RecordingChip(
                                    modifier = Modifier
                                        .align(Alignment.TopCenter)
                                        .padding(top = 124.dp),
                                )
                            }
                            FinderReadout(
                                state = current,
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(start = 10.dp, top = 88.dp),
                            )
                        }
                    }
                    val deckContent: @Composable (Modifier, Boolean) -> Unit = { columnModifier, portrait ->
                        Column(modifier = columnModifier) {
                            if (portrait) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(1.dp)
                                        .background(
                                            if (current.cameraControlsHidden) Color(0x14F4F2EC) else Color(0x1FF4F2EC),
                                        ),
                                )
                            }
                            if (!current.cameraControlsHidden) {
                                if (current.quickControlsVisible) {
                                    QuickControlsBlock(
                                        controls = current.quickControls,
                                        expanded = !current.quickControlsCollapsed,
                                        onExpand = { bridge.setQuickControlsCollapsed(false) },
                                        onCollapse = { bridge.setQuickControlsCollapsed(true) },
                                        onControlClick = { id ->
                                            if (id == QUICK_CONTROL_TIMER) {
                                                openQuickPickerFor(id)
                                            } else {
                                                closePopupThen { bridge.toggleQuickControl(id) }
                                            }
                                        },
                                        onControlLongClick = { id -> openQuickPickerFor(id) },
                                    )
                                }
                                if (!current.isVideo) {
                                    PhotoDeckRow(
                                        state = current,
                                        onSelectLens = { id -> closePopupThen { bridge.selectLens(id) } },
                                        onEditLenses = {
                                            if (current.popupOpen) bridge.closePopup()
                                            sheet = CameraSheet.LENSES
                                        },
                                    )
                                    val exposure = current.exposure
                                    if (exposure != null) {
                                        ExposureSlidersPanel(
                                            snapshot = exposure,
                                            onToggleShutterAuto = { bridge.toggleShutterAuto() },
                                            onToggleIsoAuto = { bridge.toggleIsoAuto() },
                                            onSelectShutter = { ns -> bridge.selectShutter(ns) },
                                            onSelectIso = { iso -> bridge.selectIso(iso) },
                                        )
                                    }
                                } else {
                                    VideoSummary(
                                        state = current,
                                        onOpenMore = {
                                            if (current.popupOpen) bridge.closePopup()
                                            showPhotoModeHelp = false
                                            settingsTarget = null
                                            sheet = CameraSheet.MORE
                                        },
                                    )
                                }
                            }
                            BottomActionRow(
                                state = current,
                                galleryImage = galleryImage,
                                onGallery = { closePopupThen { bridge.openGallery() } },
                                onShutter = { closePopupThen { bridge.takePhoto() } },
                                onSwitchCamera = { closePopupThen { bridge.switchCamera() } },
                                onGalleryPositioned = { x, y, size ->
                                    bridge.updateThumbnailAnimationTarget(x, y, size)
                                },
                            )
                        }
                    }
                    if (compactLandscape) {
                        // Landscape preview: the live viewfinder fills the whole screen behind a
                        // movable translucent side console (rail) and the main overlay. The rail
                        // holds the mode switch, quick options and a two-column quick-controls
                        // grid; the capture cluster anchors beside the rail at the bottom.
                        val landscapeMain: @Composable (Modifier) -> Unit = { mainModifier ->
                            val adjustContent: @Composable () -> Unit = {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    if (!current.isVideo) {
                                        PhotoDeckRow(
                                            state = current,
                                            onSelectLens = { id -> closePopupThen { bridge.selectLens(id) } },
                                            onEditLenses = {
                                                if (current.popupOpen) bridge.closePopup()
                                                sheet = CameraSheet.LENSES
                                            },
                                        )
                                        val exposure = current.exposure
                                        if (exposure != null) {
                                            ExposureSlidersPanel(
                                                snapshot = exposure,
                                                onToggleShutterAuto = { bridge.toggleShutterAuto() },
                                                onToggleIsoAuto = { bridge.toggleIsoAuto() },
                                                onSelectShutter = { ns -> bridge.selectShutter(ns) },
                                                onSelectIso = { iso -> bridge.selectIso(iso) },
                                            )
                                        }
                                    } else {
                                        VideoSummary(
                                            state = current,
                                            onOpenMore = {
                                                if (current.popupOpen) bridge.closePopup()
                                                showPhotoModeHelp = false
                                                settingsTarget = null
                                                sheet = CameraSheet.MORE
                                            },
                                        )
                                    }
                                }
                            }
                            val captureContent: @Composable () -> Unit = {
                                LandscapeCaptureRow(
                                    state = current,
                                    galleryImage = galleryImage,
                                    onGallery = { closePopupThen { bridge.openGallery() } },
                                    onShutter = { closePopupThen { bridge.takePhoto() } },
                                    onSwitchCamera = { closePopupThen { bridge.switchCamera() } },
                                    onGalleryPositioned = { x, y, size ->
                                        bridge.updateThumbnailAnimationTarget(x, y, size)
                                    },
                                )
                            }
                            Box(modifier = mainModifier.testTag("landscape_main")) {
                                Column(
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .fillMaxWidth()
                                        .padding(start = 8.dp, end = 8.dp, top = 8.dp),
                                    horizontalAlignment = Alignment.Start,
                                    verticalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    CameraHud(
                                        state = current,
                                        bridge = bridge,
                                        modifier = Modifier,
                                    )
                                    FinderReadout(
                                        state = current,
                                        modifier = Modifier,
                                    )
                                }
                                if (current.isVideoRecording) {
                                    RecordingChip(
                                        modifier = Modifier
                                            .align(Alignment.TopCenter)
                                            .padding(top = 64.dp),
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                        .background(
                                            Brush.verticalGradient(
                                                0f to Color(0x00050609),
                                                0.16f to Color(0x52050609),
                                                0.44f to Color(0xB3050609),
                                                1f to Color(0xE6050609),
                                            ),
                                        )
                                        .navigationBarsPadding()
                                        .padding(start = 12.dp, end = 12.dp, top = 14.dp, bottom = 6.dp)
                                        .testTag("landscape_bottom"),
                                ) {
                                    if (current.cameraControlsHidden) {
                                        Box(
                                            modifier = Modifier.fillMaxWidth(),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            captureContent()
                                        }
                                    } else {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.Bottom,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        ) {
                                            if (current.landscapeRailLeft) {
                                                captureContent()
                                                Box(modifier = Modifier.weight(1f)) {
                                                    adjustContent()
                                                }
                                            } else {
                                                Box(modifier = Modifier.weight(1f)) {
                                                    adjustContent()
                                                }
                                                captureContent()
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        val landscapeRail: @Composable (Modifier) -> Unit = { railModifier ->
                            LandscapeRail(
                                state = current,
                                onFlash = { closePopupThen { bridge.cycleFlash() } },
                                onFormatCycle = { closePopupThen { bridge.cycleFormat() } },
                                onFormatLongPress = {
                                    if (current.popupOpen) bridge.closePopup()
                                    sheet = CameraSheet.FORMAT
                                },
                                onPhotoMode = {
                                    if (current.isVideo && !current.isVideoRecording && !current.isBusy) {
                                        closePopupThen { bridge.toggleVideoMode() }
                                    }
                                },
                                onVideoMode = {
                                    if (!current.isVideo && !current.isBusy) {
                                        closePopupThen { bridge.toggleVideoMode() }
                                    }
                                },
                                onToggleControls = {
                                    closePopupThen { bridge.setCameraControlsHidden(!current.cameraControlsHidden) }
                                },
                                onMore = {
                                    if (current.popupOpen) bridge.closePopup()
                                    showPhotoModeHelp = false
                                    settingsTarget = null
                                    sheet = CameraSheet.MORE
                                },
                                onSettings = {
                                    sheet = CameraSheet.NONE
                                    if (current.popupOpen) bridge.closePopup()
                                    settingsTarget = null
                                    settingsPage = null
                                    showSettingsHub = true
                                },
                                onToggleRailSide = {
                                    closePopupThen { bridge.setLandscapeRailLeft(!current.landscapeRailLeft) }
                                },
                                onQuickExpand = { bridge.setQuickControlsCollapsed(false) },
                                onQuickCollapse = { bridge.setQuickControlsCollapsed(true) },
                                onQuickControlClick = { id ->
                                    if (id == QUICK_CONTROL_TIMER) {
                                        openQuickPickerFor(id)
                                    } else {
                                        closePopupThen { bridge.toggleQuickControl(id) }
                                    }
                                },
                                onQuickControlLongClick = { id -> openQuickPickerFor(id) },
                                modifier = railModifier,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("landscape_camera"),
                        ) {
                            Row(modifier = Modifier.fillMaxSize()) {
                                if (current.landscapeRailLeft) {
                                    landscapeRail(Modifier.fillMaxHeight())
                                    landscapeMain(Modifier.weight(1f).fillMaxHeight())
                                } else {
                                    landscapeMain(Modifier.weight(1f).fillMaxHeight())
                                    landscapeRail(Modifier.fillMaxHeight())
                                }
                            }
                        }
                    } else {
                        // The compact translucent control deck sits over the full-height live
                        // preview; the minimal mode keeps only the top row and capture buttons.
                        Box(modifier = Modifier.fillMaxSize()) {
                            finderContent(Modifier.matchParentSize())
                            deckContent(
                                Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .background(
                                        if (current.cameraControlsHidden) {
                                            Brush.verticalGradient(
                                                0f to Color(0x66050609),
                                                1f to Color(0xD1050609),
                                            )
                                        } else {
                                            Brush.verticalGradient(
                                                0f to Color(0x6B050609),
                                                0.5f to Color(0xAD050609),
                                                1f to Color(0xDB050609),
                                            )
                                        },
                                    )
                                    .navigationBarsPadding(),
                                true,
                            )
                        }
                    }
                }
            }

            // Sheets -----------------------------------------------------------------
            when (sheet) {
                CameraSheet.LENSES -> LensSheet(
                    lenses = current.availableLenses,
                    includedIds = current.quickLenses.map { it.physicalId }.toSet(),
                    onToggle = { id, included -> bridge.setLensIncluded(id, included) },
                    onReset = { bridge.resetLenses() },
                    onDismiss = { sheet = CameraSheet.NONE },
                )
                CameraSheet.FORMAT -> FormatSheet(
                    effective = current.effectiveFormat,
                    rawAvailable = current.rawAvailable,
                    onSelect = { format ->
                        if (bridge.selectFormat(format)) sheet = CameraSheet.NONE
                    },
                    onDismiss = { sheet = CameraSheet.NONE },
                )
                CameraSheet.MORE -> MoreSheet(
                    state = current,
                    targetTag = settingsTarget,
                    onPhotoMode = { prefValue -> bridge.setPhotoMode(prefValue) },
                    onStepResolution = { delta -> bridge.stepResolution(delta) },
                    onSelectResolution = { index -> bridge.selectResolution(index) },
                    onStepVideoResolution = { delta -> bridge.stepVideoResolution(delta) },
                    onSelectVideoResolution = { index -> bridge.selectVideoResolution(index) },
                    onStepWhiteBalance = { delta -> bridge.stepWhiteBalance(delta) },
                    onSelectWhiteBalance = { index -> bridge.selectWhiteBalance(index) },
                    onStepTimer = { delta -> bridge.stepTimer(delta) },
                    onSelectTimer = { index -> bridge.selectTimer(index) },
                    onStepRepeat = { delta -> bridge.stepRepeat(delta) },
                    onSelectRepeat = { index -> bridge.selectRepeat(index) },
                    onStepFocus = { delta -> bridge.stepFocus(delta) },
                    onSelectFocus = { index -> bridge.selectFocus(index) },
                    onStepNrMode = { delta -> bridge.stepNrMode(delta) },
                    onSelectNrMode = { index -> bridge.selectNrMode(index) },
                    onStepGrid = { delta -> bridge.stepGrid(delta) },
                    onSelectGrid = { index -> bridge.selectGrid(index) },
                    onToggleAutoStabilise = { bridge.toggleAutoStabilise() },
                    onAllSettings = {
                        showPhotoModeHelp = false
                        settingsTarget = null
                        settingsPage = null
                        sheet = CameraSheet.NONE
                        showSettingsHub = true
                    },
                    onShowPhotoModeHelp = { showPhotoModeHelp = true },
                    onDismiss = {
                        showPhotoModeHelp = false
                        settingsTarget = null
                        sheet = CameraSheet.NONE
                    },
                )
                CameraSheet.NONE -> Unit
            }

            // Photo mode help sheet (opened from the More sheet's info button) -------------------
            if (showPhotoModeHelp && sheet == CameraSheet.MORE) {
                PhotoModeHelpSheet(
                    photoModes = current.photoModes,
                    onDismiss = { showPhotoModeHelp = false },
                )
            }

            // Pause-preview actions ---------------------------------------------------
            if (current.isPreviewPaused && sheet == CameraSheet.NONE) {
                PausedPreviewOverlay(
                    state = current,
                    onTrash = { bridge.trashLastImage() },
                    onShare = { bridge.shareLastImage() },
                    modifier = Modifier.matchParentSize(),
                )
            }

            // Small hint while the camera is not ready and nothing else is shown.
            if (sheet == CameraSheet.NONE && !current.isPreviewPaused && !current.ready && current.exposure == null) {
                Text(
                    text = context.getString(R.string.ocui_modern_camera_starting),
                    color = OcTextSecondary,
                    fontSize = 14.sp,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
            }
            quickPicker?.let { request ->
                StepperValuePickerDialog(request = request, onDismiss = { quickPicker = null })
            }
        }
    }
}

// ----- Settings hub -----------------------------------------------------------------------------

private data class SettingsHubCategory(
    val page: ComposeSettingsPage,
    val titleRes: Int,
    val summaryRes: Int,
    val tag: String,
)

private val settingsCameraCategories = listOf(
    SettingsHubCategory(ComposeSettingsPage.PHOTO, R.string.ocui_settings_photo, R.string.ocui_settings_photo_summary, "settings_item_photo"),
    SettingsHubCategory(ComposeSettingsPage.VIDEO, R.string.ocui_settings_video, R.string.ocui_settings_video_summary, "settings_item_video"),
    SettingsHubCategory(ComposeSettingsPage.CONTROLS, R.string.ocui_settings_controls, R.string.ocui_settings_controls_summary, "settings_item_controls"),
    SettingsHubCategory(ComposeSettingsPage.PREVIEW, R.string.ocui_settings_preview, R.string.ocui_settings_preview_summary, "settings_item_preview"),
    SettingsHubCategory(ComposeSettingsPage.GUI, R.string.ocui_settings_gui, R.string.ocui_settings_gui_summary, "settings_item_gui"),
    SettingsHubCategory(ComposeSettingsPage.LOCATION, R.string.ocui_settings_location, R.string.ocui_settings_location_summary, "settings_item_location"),
    SettingsHubCategory(ComposeSettingsPage.PROCESSING, R.string.ocui_settings_processing, R.string.ocui_settings_processing_summary, "settings_item_processing"),
)

private val settingsAppCategories = listOf(
    SettingsHubCategory(ComposeSettingsPage.SETTINGS_MANAGER, R.string.ocui_settings_manager, R.string.ocui_settings_manager_summary, "settings_item_manager"),
    SettingsHubCategory(ComposeSettingsPage.LICENCES, R.string.ocui_settings_licences, R.string.ocui_settings_licences_summary, "settings_item_licences"),
)

private data class SettingsSearchEntry(
    val id: String,
    val title: String,
    val breadcrumb: String,
    val keywords: String = "",
    val page: ComposeSettingsPage? = null,
    val opensMoreOptions: Boolean = false,
    val target: String? = null,
) {
    fun matches(terms: List<String>): Boolean {
        val haystack = "$title $breadcrumb $keywords".lowercase(Locale.ROOT)
        return terms.all { haystack.contains(it) }
    }
}

private fun buildSettingsSearchEntries(
    context: Context,
    state: CameraScreenState,
): List<SettingsSearchEntry> {
    val entries = ArrayList<SettingsSearchEntry>()
    val settingsRoot = context.getString(R.string.ocui_settings_title)
    fun breadcrumb(vararg parts: String): String = parts.joinToString(" › ")

    fun addItems(
        prefix: String,
        page: ComposeSettingsPage,
        path: List<String>,
        items: List<SettingsItem>,
    ) {
        var section: String? = null
        fun fullPath(): String = (if (section != null) path + section else path).joinToString(" › ")
        for (item in items) {
            when (item) {
                is SettingsItem.Section -> section = item.title
                is SettingsItem.Choice -> {
                    val choice = item.choice
                    entries.add(
                        SettingsSearchEntry(
                            id = "${prefix}_${choice.key}",
                            title = choice.title,
                            breadcrumb = fullPath(),
                            keywords = choice.entries.joinToString(" "),
                            page = page,
                            target = choice.key,
                        ),
                    )
                }
                is SettingsItem.Toggle -> {
                    val toggle = item.toggle
                    entries.add(
                        SettingsSearchEntry(
                            id = "${prefix}_${toggle.key}",
                            title = toggle.title,
                            breadcrumb = fullPath(),
                            keywords = toggle.summary,
                            page = page,
                            target = toggle.key,
                        ),
                    )
                }
                is SettingsItem.Text -> {
                    val field = item.field
                    entries.add(
                        SettingsSearchEntry(
                            id = "${prefix}_${field.key}",
                            title = field.title,
                            breadcrumb = fullPath(),
                            keywords = "${field.summary} ${field.dialogMessage}",
                            page = page,
                            target = field.key,
                        ),
                    )
                }
                is SettingsItem.Stepper -> {
                    val stepper = item.stepper
                    entries.add(
                        SettingsSearchEntry(
                            id = "${prefix}_${stepper.key}",
                            title = stepper.title,
                            breadcrumb = fullPath(),
                            keywords = stepper.entries.joinToString(" "),
                            page = page,
                            target = stepper.key,
                        ),
                    )
                }
                is SettingsItem.Action -> {
                    val action = item.action
                    entries.add(
                        SettingsSearchEntry(
                            id = "${prefix}_${action.key}",
                            title = action.title,
                            breadcrumb = fullPath(),
                            keywords = action.summary,
                            page = page,
                            target = action.key,
                        ),
                    )
                }
            }
        }
    }

    val photoTitle = context.getString(R.string.ocui_settings_photo)
    val videoTitle = context.getString(R.string.ocui_settings_video)
    val controlsTitle = context.getString(R.string.ocui_settings_controls)
    val previewTitle = context.getString(R.string.ocui_settings_preview)
    val guiTitle = context.getString(R.string.ocui_settings_gui)
    val locationTitle = context.getString(R.string.ocui_settings_location)
    val processingTitle = context.getString(R.string.ocui_settings_processing)
    val managerTitle = context.getString(R.string.ocui_settings_manager)
    val licencesTitle = context.getString(R.string.ocui_settings_licences)
    val miscTitle = context.getString(R.string.ocui_settings_legacy)

    addItems(
        "photo", ComposeSettingsPage.PHOTO, listOf(settingsRoot, photoTitle), state.photoItems,
    )
    addItems(
        "video", ComposeSettingsPage.VIDEO, listOf(settingsRoot, videoTitle), state.videoItems,
    )
    addItems(
        "controls", ComposeSettingsPage.CONTROLS, listOf(settingsRoot, controlsTitle), state.controlsItems,
    )
    addItems(
        "remote", ComposeSettingsPage.REMOTE_CONTROL,
        listOf(
            settingsRoot,
            controlsTitle,
            context.getString(R.string.ocui_settings_remote_control_title),
        ),
        state.remoteItems,
    )

    for (choice in state.processingChoices) {
        entries.add(
            SettingsSearchEntry(
                id = "processing_${choice.key}",
                title = choice.title,
                breadcrumb = breadcrumb(settingsRoot, processingTitle),
                keywords = choice.entries.joinToString(" "),
                page = ComposeSettingsPage.PROCESSING,
                target = choice.key,
            ),
        )
    }

    val guiLayoutTitle = context.getString(R.string.ocui_settings_gui_layout)
    for (choice in state.guiChoices) {
        entries.add(
            SettingsSearchEntry(
                id = "gui_${choice.key}",
                title = choice.title,
                breadcrumb = breadcrumb(settingsRoot, guiTitle, guiLayoutTitle),
                keywords = choice.entries.joinToString(" "),
                page = ComposeSettingsPage.GUI,
                target = choice.key,
            ),
        )
    }
    val guiTogglesTitle = context.getString(R.string.ocui_settings_gui_toggles)
    for (toggle in state.guiToggles) {
        entries.add(
            SettingsSearchEntry(
                id = "gui_${toggle.key}",
                title = toggle.title,
                breadcrumb = breadcrumb(settingsRoot, guiTitle, guiTogglesTitle),
                keywords = toggle.summary,
                page = ComposeSettingsPage.GUI,
                target = toggle.key,
            ),
        )
    }
    val guiQuickControlsTitle = context.getString(R.string.ocui_settings_gui_quick_controls)
    for (toggle in state.quickControlToggles) {
        entries.add(
            SettingsSearchEntry(
                id = "gui_${toggle.key}",
                title = toggle.title,
                breadcrumb = breadcrumb(settingsRoot, guiTitle, guiQuickControlsTitle),
                keywords = toggle.summary,
                page = ComposeSettingsPage.GUI,
                target = toggle.key,
            ),
        )
    }

    val previewLayoutSection = context.getString(R.string.ocui_settings_preview_section_layout)
    val previewOverlaysSection = context.getString(R.string.ocui_settings_preview_section_overlays)
    val previewIndicatorsSection = context.getString(R.string.ocui_settings_preview_section_indicators)
    val previewLayoutKeys = setOf(
        PreferenceKeys.PreviewSizePreferenceKey,
        PreferenceKeys.GhostImagePreferenceKey,
        PreferenceKeys.FocusAssistPreferenceKey,
        PreferenceKeys.RotatePreviewPreferenceKey,
    )
    for (choice in state.previewChoices) {
        val section = if (choice.key in previewLayoutKeys) previewLayoutSection else previewOverlaysSection
        val crumb = breadcrumb(settingsRoot, previewTitle, section)
        entries.add(
            SettingsSearchEntry(
                id = "preview_${choice.key}",
                title = choice.title,
                breadcrumb = crumb,
                keywords = choice.entries.joinToString(" "),
                page = ComposeSettingsPage.PREVIEW,
                target = choice.key,
            ),
        )
        if (choice.key == PreferenceKeys.GhostImagePreferenceKey) {
            entries.add(
                SettingsSearchEntry(
                    id = "preview_${PreferenceKeys.GhostImageAlphaPreferenceKey}",
                    title = context.getString(R.string.preference_ghost_image_alpha),
                    breadcrumb = crumb,
                    keywords = (5..80 step 5).joinToString(" ") { "$it%" },
                    page = ComposeSettingsPage.PREVIEW,
                    target = PreferenceKeys.GhostImageAlphaPreferenceKey,
                ),
            )
        }
    }
    for (toggle in state.previewToggles) {
        entries.add(
            SettingsSearchEntry(
                id = "preview_${toggle.key}",
                title = toggle.title,
                breadcrumb = breadcrumb(settingsRoot, previewTitle, previewIndicatorsSection),
                keywords = toggle.summary,
                page = ComposeSettingsPage.PREVIEW,
                target = toggle.key,
            ),
        )
    }

    for (toggle in state.locationToggles) {
        entries.add(
            SettingsSearchEntry(
                id = "location_${toggle.key}",
                title = toggle.title,
                breadcrumb = breadcrumb(settingsRoot, locationTitle),
                keywords = toggle.summary,
                page = ComposeSettingsPage.LOCATION,
                target = toggle.key,
            ),
        )
    }

    state.cameraApiChoice?.let { choice ->
        entries.add(
            SettingsSearchEntry(
                id = "misc_${choice.key}",
                title = choice.title,
                breadcrumb = breadcrumb(settingsRoot, miscTitle),
                keywords = choice.entries.joinToString(" "),
                page = ComposeSettingsPage.MISC,
                target = choice.key,
            ),
        )
    }
    val miscActions = listOf(
        Triple("online_help", R.string.preference_online_help, R.string.preference_online_help_summary),
        Triple("privacy_policy", R.string.preference_privacy_policy, R.string.preference_privacy_policy_summary),
        Triple("about", R.string.preference_about, R.string.preference_about_summary),
    )
    for ((id, titleRes, summaryRes) in miscActions) {
        val target = when (id) {
            "online_help" -> "preference_online_help"
            "privacy_policy" -> "preference_privacy_policy"
            else -> "preference_about"
        }
        entries.add(
            SettingsSearchEntry(
                id = "misc_$id",
                title = context.getString(titleRes),
                breadcrumb = breadcrumb(settingsRoot, miscTitle),
                keywords = context.getString(summaryRes),
                page = ComposeSettingsPage.MISC,
                target = target,
            ),
        )
    }

    val managerActions = listOf(
        Triple("save_settings", R.string.preference_save_settings, R.string.preference_save_settings_summary),
        Triple("restore_settings", R.string.preference_restore_settings, R.string.preference_restore_settings_summary),
        Triple("reset_settings", R.string.preference_reset, R.string.preference_reset_summary),
    )
    for ((id, titleRes, summaryRes) in managerActions) {
        val target = when (id) {
            "save_settings" -> "preference_save_settings"
            "restore_settings" -> "preference_restore_settings"
            else -> "preference_reset"
        }
        entries.add(
            SettingsSearchEntry(
                id = "manager_$id",
                title = context.getString(titleRes),
                breadcrumb = breadcrumb(settingsRoot, managerTitle),
                keywords = context.getString(summaryRes),
                page = ComposeSettingsPage.SETTINGS_MANAGER,
                target = target,
            ),
        )
    }

    val licenceEntries = listOf(
        Triple("open_camera", R.string.preference_licence_open_camera, R.string.preference_licence_open_camera_text),
        Triple("androidx", R.string.preference_licence_androidx, R.string.preference_licence_androidx_text),
        Triple("google_icons", R.string.preference_licence_google_icons, R.string.preference_licence_google_icons_text),
        Triple("online", R.string.preference_licence_online, R.string.preference_licence_online_text),
    )
    for ((id, titleRes, summaryRes) in licenceEntries) {
        entries.add(
            SettingsSearchEntry(
                id = "licences_$id",
                title = context.getString(titleRes),
                breadcrumb = breadcrumb(settingsRoot, licencesTitle),
                keywords = context.getString(summaryRes),
                page = ComposeSettingsPage.LICENCES,
                target = "preference_licence_$id",
            ),
        )
    }

    val moreCrumb = context.getString(R.string.ocui_settings_breadcrumb_more_options)
    fun addMore(
        id: String,
        title: String,
        keywords: String = "",
        crumb: String = moreCrumb,
        target: String = id,
    ) {
        entries.add(
            SettingsSearchEntry(
                id = "more_$id",
                title = title,
                breadcrumb = crumb,
                keywords = keywords,
                opensMoreOptions = true,
                target = target,
            ),
        )
    }
    if (!state.isVideo && state.resolutionEntries.isNotEmpty()) {
        addMore("resolution", context.getString(R.string.ocui_more_resolution), state.resolutionEntries.joinToString(" "))
    }
    if (state.isVideo && state.videoResolutionEntries.isNotEmpty()) {
        addMore("video_resolution", context.getString(R.string.video_quality), state.videoResolutionEntries.joinToString(" "))
    }
    if (!state.isVideo && state.photoModes.isNotEmpty()) {
        val photoModeCrumb = breadcrumb(
            moreCrumb,
            context.getString(R.string.ocui_settings_breadcrumb_photo_mode),
        )
        for (option in state.photoModes) {
            val shortKey = option.prefValue.removePrefix("preference_photo_mode_")
            addMore(
                "photo_mode_$shortKey",
                option.label,
                "${option.shortLabel} ${option.description}",
                photoModeCrumb,
                target = "photo_mode_$shortKey",
            )
        }
    }
    if (state.whiteBalanceEntries.isNotEmpty()) {
        addMore("white_balance", context.getString(R.string.white_balance), state.whiteBalanceEntries.joinToString(" "))
    }
    if (state.nrModeEntries.isNotEmpty()) {
        addMore("nr_mode", context.getString(R.string.preference_nr_mode), state.nrModeEntries.joinToString(" "))
    }
    addMore("timer", context.getString(R.string.preference_timer), state.timerEntries.joinToString(" "))
    if (state.focusEntries.isNotEmpty()) {
        addMore("focus", context.getString(R.string.focus_mode), state.focusEntries.joinToString(" "))
    }
    if (!state.isVideo && state.repeatEntries.isNotEmpty()) {
        addMore("repeat", context.getString(R.string.preference_burst_mode), state.repeatEntries.joinToString(" "))
    }
    addMore("grid", context.getString(R.string.preference_grid), state.gridEntries.joinToString(" "))
    if (state.supportsAutoStabilise) {
        addMore("auto_level", context.getString(R.string.preference_auto_stabilise), target = "more_auto_level")
    }

    return entries
}

@Composable
private fun SettingsSearchResultRow(
    entry: SettingsSearchEntry,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 7.dp)
            .heightIn(min = 62.dp)
            .clip(shape)
            .background(OcSurface)
            .border(1.dp, OcLine, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "${entry.title}. ${entry.breadcrumb}" }
            .testTag("settings_search_result_${entry.id}")
            .padding(start = 13.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.title,
                color = OcTextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                lineHeight = 19.sp,
            )
            Text(
                text = entry.breadcrumb.uppercase(Locale.ROOT),
                color = OcTextFaint,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.5.sp,
                lineHeight = 14.sp,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        Spacer(Modifier.width(8.dp))
        Box(modifier = Modifier.size(34.dp), contentAlignment = Alignment.Center) {
            Icon(
                painter = painterResource(R.drawable.ic_oc_chevron_right),
                contentDescription = null,
                tint = OcTextFaint,
                modifier = Modifier.size(19.dp),
            )
        }
    }
}

/**
 * Compose settings home. Lists every Open Camera preference category and opens its
 * Compose-native screen in place, so all settings stay reachable without legacy fragments.
 * A search bar filters every Compose settings screen and main-screen More option, showing
 * breadcrumbs so users learn where each setting lives.
 */
@Composable
private fun SettingsSearchHistoryRow(
    term: String,
    tag: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 1.dp)
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(OcCardDeep)
            .border(1.dp, OcLine, RoundedCornerShape(9.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = term }
            .testTag(tag)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_oc_search),
            contentDescription = null,
            tint = OcTextFaint,
            modifier = Modifier.size(15.dp),
        )
        Spacer(Modifier.width(9.dp))
        Text(
            text = term,
            color = Color(0xFFD9D7D1),
            fontSize = 12.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = "›",
            color = OcTextFaint,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun SettingsHub(
    state: CameraScreenState,
    onOpenCategory: (ComposeSettingsPage, String?) -> Unit,
    onOpenLegacySettings: () -> Unit,
    onOpenMoreOptions: (String?) -> Unit,
    onRecordSearch: (String) -> Unit,
    onClearSearchHistory: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    var query by remember { mutableStateOf("") }
    var searchFocused by remember { mutableStateOf(false) }
    Surface(
        modifier = Modifier
            .fillMaxSize()
            .testTag("settings_hub"),
        color = OcHubBackground,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 28.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .clickable(role = Role.Button, onClick = onDismiss)
                        .semantics { contentDescription = context.getString(R.string.ocui_settings_back) }
                        .testTag("settings_back"),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_oc_arrow_back),
                        contentDescription = null,
                        tint = OcTextPrimary,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Spacer(Modifier.width(6.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "OPENCAM",
                        color = OcTextFaint,
                        fontFamily = OcFontDisplay,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.3.sp,
                    )
                    Text(
                        text = context.getString(R.string.ocui_settings_title),
                        color = OcTextPrimary,
                        fontFamily = OcFontDisplay,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.44).sp,
                        lineHeight = 25.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(44.dp))
            }
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                shape = RoundedCornerShape(13.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {
                    onRecordSearch(query)
                    focusManager.clearFocus()
                    searchFocused = false
                }),
                leadingIcon = {
                    Icon(
                        painter = painterResource(R.drawable.ic_oc_search),
                        contentDescription = null,
                        tint = OcTextSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                },
                placeholder = {
                    Text(
                        text = context.getString(R.string.ocui_settings_search_hint),
                        color = OcTextFaint,
                        fontSize = 15.sp,
                    )
                },
                trailingIcon = if (query.isNotEmpty()) {
                    {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(role = Role.Button) {
                                    query = ""
                                    searchFocused = false
                                    focusManager.clearFocus()
                                }
                                .semantics {
                                    contentDescription = context.getString(R.string.ocui_settings_search_clear)
                                }
                                .testTag("settings_search_clear"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_oc_close),
                                contentDescription = null,
                                tint = OcTextSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                } else {
                    null
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = OcTextPrimary,
                    unfocusedTextColor = OcTextPrimary,
                    focusedContainerColor = OcSurface,
                    unfocusedContainerColor = OcSurface,
                    focusedBorderColor = Color(0x9EFFB547),
                    unfocusedBorderColor = OcLineStrong,
                    cursorColor = OcAccent,
                    focusedPlaceholderColor = OcTextFaint,
                    unfocusedPlaceholderColor = OcTextFaint,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp)
                    .onFocusChanged { searchFocused = it.isFocused }
                    .testTag("settings_search"),
            )
            if (query.isBlank()) {
                if (searchFocused && state.settingsSearchHistory.isNotEmpty()) {
                    val recentShape = RoundedCornerShape(12.dp)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp)
                            .clip(recentShape)
                            .background(OcSurface)
                            .border(1.dp, OcLine, recentShape)
                            .padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = context.getString(R.string.ocui_settings_search_recent).uppercase(Locale.ROOT),
                                color = OcTextFaint,
                                fontFamily = OcFontDisplay,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.2.sp,
                                modifier = Modifier.weight(1f),
                            )
                            Box(
                                modifier = Modifier
                                    .heightIn(min = 44.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable(role = Role.Button, onClick = onClearSearchHistory)
                                    .testTag("settings_search_history_clear")
                                    .padding(horizontal = 6.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = context.getString(R.string.ocui_settings_search_clear_history),
                                    color = OcAccent,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                        for ((index, term) in state.settingsSearchHistory.withIndex()) {
                            SettingsSearchHistoryRow(
                                term = term,
                                tag = "settings_search_history_$index",
                                onClick = {
                                    onRecordSearch(term)
                                    query = term
                                    searchFocused = false
                                    focusManager.clearFocus()
                                },
                            )
                        }
                    }
                }
                Text(
                    text = context.getString(R.string.ocui_settings_subtitle),
                    color = OcTextSecondary,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    modifier = Modifier.padding(top = 10.dp),
                )
                SettingsSectionHeader(context.getString(R.string.ocui_settings_section_camera))
                for (category in settingsCameraCategories) {
                    SettingsCategoryRow(category = category, onOpenCategory = onOpenCategory)
                }
                SettingsSectionHeader(context.getString(R.string.ocui_settings_section_app))
                for (category in settingsAppCategories) {
                    SettingsCategoryRow(category = category, onOpenCategory = onOpenCategory)
                }
                SettingsSectionHeader(context.getString(R.string.ocui_settings_section_legacy))
                SettingsHubRow(
                    title = context.getString(R.string.ocui_settings_legacy),
                    summary = context.getString(R.string.ocui_settings_legacy_summary),
                    tag = "settings_item_legacy",
                    iconRes = R.drawable.ic_oc_phone,
                    onClick = onOpenLegacySettings,
                )
            } else {
                val trimmed = query.trim()
                val terms = trimmed.lowercase(Locale.ROOT)
                    .split(Regex("\\s+"))
                    .filter { it.isNotEmpty() }
                val results = buildSettingsSearchEntries(context, state).filter { it.matches(terms) }
                SettingsSectionHeader(context.getString(R.string.ocui_settings_search_results, results.size))
                if (results.isEmpty()) {
                    Text(
                        text = context.getString(R.string.ocui_settings_search_no_results, trimmed),
                        color = OcTextSecondary,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                }
                for (entry in results) {
                    SettingsSearchResultRow(
                        entry = entry,
                        onClick = {
                            focusManager.clearFocus()
                            searchFocused = false
                            onRecordSearch(query)
                            query = ""
                            if (entry.opensMoreOptions) {
                                onOpenMoreOptions(entry.target)
                            } else {
                                entry.page?.let { page -> onOpenCategory(page, entry.target) }
                            }
                        },
                    )
                }
            }
        }
    }
}

private fun settingsCategoryIcon(page: ComposeSettingsPage): Int = when (page) {
    ComposeSettingsPage.PHOTO -> R.drawable.ic_photo_camera_white_48dp
    ComposeSettingsPage.VIDEO -> R.drawable.ic_videocam_white_48dp
    ComposeSettingsPage.CONTROLS -> R.drawable.ic_oc_sliders
    ComposeSettingsPage.REMOTE_CONTROL -> R.drawable.baseline_bluetooth_white_48
    ComposeSettingsPage.PREVIEW -> R.drawable.baseline_remove_red_eye_white_48
    ComposeSettingsPage.GUI -> R.drawable.ic_oc_layers
    ComposeSettingsPage.LOCATION -> R.drawable.ic_oc_location
    ComposeSettingsPage.PROCESSING -> R.drawable.ic_exposure_white_48dp
    ComposeSettingsPage.SETTINGS_MANAGER -> R.drawable.ic_save_white_48dp
    ComposeSettingsPage.LICENCES -> R.drawable.ic_oc_book
    ComposeSettingsPage.MISC -> R.drawable.ic_oc_phone
}

@Composable
private fun SettingsCategoryRow(
    category: SettingsHubCategory,
    onOpenCategory: (ComposeSettingsPage, String?) -> Unit,
) {
    val context = LocalContext.current
    SettingsHubRow(
        title = context.getString(category.titleRes),
        summary = context.getString(category.summaryRes),
        tag = category.tag,
        iconRes = settingsCategoryIcon(category.page),
        onClick = { onOpenCategory(category.page, null) },
    )
}

@Composable
private fun SettingsHubRow(
    title: String,
    summary: String,
    tag: String,
    onClick: () -> Unit,
    iconRes: Int? = null,
) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .heightIn(min = 64.dp)
            .clip(shape)
            .background(OcSurface)
            .border(1.dp, OcLine, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .testTag(tag)
            .padding(start = 11.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (iconRes != null) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(OcCardDeep)
                    .border(1.dp, OcLine, RoundedCornerShape(11.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    tint = OcAccent,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(Modifier.width(11.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = OcTextPrimary,
                fontFamily = OcFontDisplay,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                lineHeight = 19.sp,
            )
            Text(
                text = summary,
                color = OcTextSecondary,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        Spacer(Modifier.width(8.dp))
        Icon(
            painter = painterResource(R.drawable.ic_oc_chevron_right),
            contentDescription = null,
            tint = OcTextFaint,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun SettingsSectionHeader(title: String) {
    Text(
        text = title.uppercase(Locale.ROOT),
        color = OcTextFaint,
        fontFamily = OcFontDisplay,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.3.sp,
        modifier = Modifier.padding(top = 18.dp, start = 4.dp, end = 4.dp, bottom = 8.dp),
    )
}

/** Generic renderer for the Compose-native preference lists (Photo, Video, controls, remote). */
@Composable
private fun SettingsItemsScreen(
    title: String,
    subtitle: String?,
    testTag: String,
    tagPrefix: String,
    items: List<SettingsItem>,
    onChoice: (String, String) -> Unit,
    onToggle: (String, Boolean) -> Unit,
    onText: (String, String) -> Unit,
    onStep: (String, Int) -> Unit,
    onSelectStep: (String, Int) -> Unit,
    onAction: (String) -> Unit,
    onBack: () -> Unit,
    targetKey: String? = null,
) {
    val context = LocalContext.current
    var editing by remember { mutableStateOf<SettingsText?>(null) }
    var editValue by remember { mutableStateOf("") }
    val targetRequester = remember { BringIntoViewRequester() }
    LaunchedEffect(targetKey) {
        if (targetKey != null) {
            delay(150)
            targetRequester.bringIntoView()
        }
    }
    Surface(
        modifier = Modifier
            .fillMaxSize()
            .testTag(testTag),
        color = OcHubBackground,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 28.dp),
        ) {
            SettingsScreenHeader(title = title, subtitle = subtitle, onBack = onBack)
            for (item in items) {
                if (item is SettingsItem.Section) {
                    SettingsSectionHeader(item.title)
                } else {
                    val key = settingsItemKey(item)
                    val highlighted = targetKey != null && key == targetKey
                    Box(
                        modifier = if (highlighted) {
                            Modifier.bringIntoViewRequester(targetRequester)
                        } else {
                            Modifier
                        },
                    ) {
                        when (item) {
                            is SettingsItem.Section -> Unit
                            is SettingsItem.Choice -> PreviewChoiceCard(
                                choice = item.choice,
                                tagPrefix = tagPrefix,
                                onChoice = onChoice,
                                highlighted = highlighted,
                            )
                            is SettingsItem.Toggle -> SettingsToggleRow(
                                toggle = item.toggle,
                                tagPrefix = tagPrefix,
                                onToggle = onToggle,
                                highlighted = highlighted,
                            )
                            is SettingsItem.Text -> SettingsActionRow(
                                title = item.field.title,
                                summary = item.field.summary,
                                tag = "${tagPrefix}_text_${item.field.key}",
                                onClick = {
                                    editValue = item.field.value
                                    editing = item.field
                                },
                                highlighted = highlighted,
                            )
                            is SettingsItem.Stepper -> SettingsStepperRow(
                                stepper = item.stepper,
                                tagPrefix = tagPrefix,
                                onStep = onStep,
                                onSelectStep = onSelectStep,
                                highlighted = highlighted,
                            )
                            is SettingsItem.Action -> SettingsActionRow(
                                title = item.action.title,
                                summary = item.action.summary,
                                tag = "${tagPrefix}_action_${item.action.key}",
                                onClick = { onAction(item.action.key) },
                                enabled = item.action.enabled,
                                highlighted = highlighted,
                            )
                        }
                    }
                }
            }
        }
    }
    val field = editing
    if (field != null) {
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(field.title) },
            text = {
                Column {
                    Text(
                        text = field.dialogMessage,
                        color = OcTextSecondary,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = editValue,
                        onValueChange = { editValue = it },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("${tagPrefix}_text_input"),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onText(field.key, editValue)
                        editing = null
                    },
                    modifier = Modifier.testTag("${tagPrefix}_text_ok"),
                ) {
                    Text(context.getString(R.string.ocui_settings_dialog_ok))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { editing = null },
                    modifier = Modifier.testTag("${tagPrefix}_text_cancel"),
                ) {
                    Text(context.getString(android.R.string.cancel))
                }
            },
        )
    }
}

private fun settingsItemKey(item: SettingsItem): String? = when (item) {
    is SettingsItem.Section -> null
    is SettingsItem.Choice -> item.choice.key
    is SettingsItem.Toggle -> item.toggle.key
    is SettingsItem.Text -> item.field.key
    is SettingsItem.Stepper -> item.stepper.key
    is SettingsItem.Action -> item.action.key
}

private data class StepperPickerRequest(
    val tag: String,
    val title: String,
    val entries: List<String>,
    val selectedIndex: Int,
    val onSelectIndex: (Int) -> Unit,
)

@Composable
private fun StepperValuePickerDialog(
    request: StepperPickerRequest,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = (request.selectedIndex - 2).coerceAtLeast(0),
    )
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(OcScrim)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                )
                .testTag("${request.tag}_picker"),
        ) {
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                awaitPointerEvent()
                            }
                        }
                    },
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                color = OcSurface,
                border = BorderStroke(1.dp, OcLineStrong),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(bottom = 10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .padding(top = 10.dp)
                            .size(width = 38.dp, height = 4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(Color(0x3DF4F2EC)),
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 18.dp, end = 8.dp, top = 8.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = request.title,
                            color = OcTextPrimary,
                            fontFamily = OcFontDisplay,
                            fontSize = 21.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = (-0.42).sp,
                            modifier = Modifier.weight(1f),
                        )
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(role = Role.Button, onClick = onDismiss)
                                .semantics { contentDescription = context.getString(android.R.string.cancel) }
                                .testTag("${request.tag}_picker_close"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_oc_close),
                                contentDescription = null,
                                tint = OcTextSecondary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 420.dp)
                            .padding(horizontal = 16.dp),
                    ) {
                        itemsIndexed(request.entries) { index, entry ->
                            val selected = index == request.selectedIndex
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 1.dp)
                                    .heightIn(min = 52.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) OcAccentSoft else Color.Transparent)
                                    .clickable(role = Role.RadioButton) {
                                        if (!selected) request.onSelectIndex(index)
                                        onDismiss()
                                    }
                                    .semantics {
                                        contentDescription = "${request.title}: $entry"
                                        this.selected = selected
                                    }
                                    .testTag("${request.tag}_option_$index")
                                    .padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = entry,
                                    color = if (selected) OcAccent else OcTextPrimary,
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.weight(1f),
                                )
                                Box(modifier = Modifier.size(28.dp), contentAlignment = Alignment.Center) {
                                    if (selected) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_oc_check),
                                            contentDescription = null,
                                            tint = OcAccent,
                                            modifier = Modifier.size(19.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsStepperRow(
    stepper: SettingsStepper,
    tagPrefix: String,
    onStep: (String, Int) -> Unit,
    onSelectStep: (String, Int) -> Unit,
    highlighted: Boolean = false,
) {
    var index = stepper.values.indexOf(stepper.selectedValue)
    if (index < 0) index = 0
    val selectedIndex = index
    val entry = stepper.entries.getOrNull(selectedIndex) ?: stepper.selectedValue
    val canPrev = stepper.enabled && selectedIndex > 0
    val canNext = stepper.enabled && selectedIndex < stepper.values.lastIndex
    var showPicker by remember(stepper.key) { mutableStateOf(false) }
    val stepperShape = RoundedCornerShape(12.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .clip(stepperShape)
            .background(OcSurface)
            .border(1.dp, if (highlighted) OcAccent else OcLine, stepperShape)
            .alpha(if (stepper.enabled) 1f else 0.45f),
    ) {
        MoreStepperRow(
            label = stepper.title,
            value = entry,
            canPrev = canPrev,
            canNext = canNext,
            onPrev = { onStep(stepper.key, -1) },
            onNext = { onStep(stepper.key, 1) },
            onValueClick = if (stepper.enabled) {
                { showPicker = true }
            } else {
                null
            },
            highlighted = highlighted,
            tag = "${tagPrefix}_step_${stepper.key}",
        )
    }
    if (showPicker && stepper.enabled) {
        StepperValuePickerDialog(
            request = StepperPickerRequest(
                tag = "${tagPrefix}_step_${stepper.key}",
                title = stepper.title,
                entries = stepper.entries,
                selectedIndex = selectedIndex,
                onSelectIndex = { targetIndex -> onSelectStep(stepper.key, targetIndex) },
            ),
            onDismiss = { showPicker = false },
        )
    }
}

/** Compose-native replacement for the legacy Photo settings category. */
@Composable
private fun PhotoSettingsScreen(
    state: CameraScreenState,
    bridge: CameraScreenBridge,
    targetKey: String?,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    var showRawInfo by remember { mutableStateOf(false) }
    SettingsItemsScreen(
        title = context.getString(R.string.ocui_settings_photo),
        subtitle = context.getString(R.string.ocui_settings_photo_summary),
        testTag = "settings_photo",
        tagPrefix = "photo",
        items = state.photoItems,
        onChoice = { key, value ->
            if (key == PreferenceKeys.RawPreferenceKey &&
                (value == "preference_raw_yes" || value == "preference_raw_only") &&
                !bridge.hasRawInfoBeenShown()
            ) {
                showRawInfo = true
            }
            bridge.setPhotoChoice(key, value)
        },
        onToggle = { key, checked -> bridge.setPhotoToggle(key, checked) },
        onText = { key, text -> bridge.setPhotoText(key, text) },
        onStep = { key, delta -> bridge.stepPhotoStepper(key, delta) },
        onSelectStep = { key, index -> bridge.setPhotoStepperIndex(key, index) },
        onAction = {},
        onBack = onBack,
        targetKey = targetKey,
    )
    if (showRawInfo) {
        AlertDialog(
            onDismissRequest = { showRawInfo = false },
            title = { Text(context.getString(R.string.preference_raw)) },
            text = { Text(context.getString(R.string.raw_info)) },
            confirmButton = {
                TextButton(
                    onClick = { showRawInfo = false },
                    modifier = Modifier.testTag("photo_raw_info_ok"),
                ) {
                    Text(context.getString(R.string.ocui_settings_dialog_ok))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        bridge.markRawInfoShown()
                        showRawInfo = false
                    },
                    modifier = Modifier.testTag("photo_raw_info_dont_show"),
                ) {
                    Text(context.getString(R.string.dont_show_again))
                }
            },
        )
    }
}

/** Compose-native replacement for the legacy Video settings category. */
@Composable
private fun VideoSettingsScreen(
    state: CameraScreenState,
    bridge: CameraScreenBridge,
    targetKey: String?,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    SettingsItemsScreen(
        title = context.getString(R.string.ocui_settings_video),
        subtitle = context.getString(R.string.ocui_settings_video_summary),
        testTag = "settings_video",
        tagPrefix = "video",
        items = state.videoItems,
        onChoice = { key, value -> bridge.setVideoChoice(key, value) },
        onToggle = { key, checked -> bridge.setVideoToggle(key, checked) },
        onText = { _, _ -> },
        onStep = { key, delta -> bridge.stepVideoStepper(key, delta) },
        onSelectStep = { key, index -> bridge.setVideoStepperIndex(key, index) },
        onAction = {},
        onBack = onBack,
        targetKey = targetKey,
    )
}

/** Compose-native replacement for the legacy Camera controls settings category. */
@Composable
private fun ControlsSettingsScreen(
    state: CameraScreenState,
    bridge: CameraScreenBridge,
    targetKey: String?,
    onOpenRemoteControl: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    var showCalibrate by remember { mutableStateOf(false) }
    SettingsItemsScreen(
        title = context.getString(R.string.ocui_settings_controls),
        subtitle = context.getString(R.string.ocui_settings_controls_summary),
        testTag = "settings_controls",
        tagPrefix = "controls",
        items = state.controlsItems,
        onChoice = { key, value -> bridge.setControlsChoice(key, value) },
        onToggle = { key, checked -> bridge.setControlsToggle(key, checked) },
        onText = { key, text -> bridge.setControlsText(key, text) },
        onStep = { key, delta -> bridge.stepControlsStepper(key, delta) },
        onSelectStep = { key, index -> bridge.setControlsStepperIndex(key, index) },
        onAction = { key ->
            when (key) {
                PreferenceKeys.SaveLocationPreferenceKey -> bridge.openSaveLocationPicker()
                "preference_calibrate_level" -> showCalibrate = true
                "preference_screen_remote_control" -> onOpenRemoteControl()
            }
        },
        onBack = onBack,
        targetKey = targetKey,
    )
    if (showCalibrate) {
        AlertDialog(
            onDismissRequest = { showCalibrate = false },
            modifier = Modifier.testTag("controls_calibrate_dialog"),
            title = { Text(context.getString(R.string.preference_calibrate_level)) },
            text = { Text(context.getString(R.string.preference_calibrate_level_dialog)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showCalibrate = false
                        bridge.calibrateLevelAngle()
                    },
                    modifier = Modifier.testTag("controls_calibrate_confirm"),
                ) {
                    Text(context.getString(R.string.preference_calibrate_level_calibrate))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showCalibrate = false
                        bridge.resetLevelAngleCalibration()
                    },
                    modifier = Modifier.testTag("controls_calibrate_reset"),
                ) {
                    Text(context.getString(R.string.preference_calibrate_level_reset))
                }
            },
        )
    }
}

/** Compose-native replacement for the nested Bluetooth LE remote control screen. */
@Composable
private fun RemoteControlSettingsScreen(
    state: CameraScreenState,
    bridge: CameraScreenBridge,
    targetKey: String?,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    SettingsItemsScreen(
        title = context.getString(R.string.preference_screen_remote_control),
        subtitle = context.getString(R.string.preference_enable_remote_summary),
        testTag = "settings_remote_control",
        tagPrefix = "remote",
        items = state.remoteItems,
        onChoice = { key, value -> bridge.setRemoteChoice(key, value) },
        onToggle = { key, checked -> bridge.setRemoteToggle(key, checked) },
        onText = { _, _ -> },
        onStep = { _, _ -> },
        onSelectStep = { _, _ -> },
        onAction = { key -> bridge.onRemoteAction(key) },
        onBack = onBack,
        targetKey = targetKey,
    )
}

/**
 * Compose-native replacement for the legacy Processing settings category: anti-banding, edge
 * mode and noise-reduction mode, populated from Preview's supported camera characteristics.
 * Selecting a value persists the preference and reconfigures the camera immediately.
 */
@Composable
private fun ProcessingSettingsScreen(
    choices: List<ProcessingChoice>,
    targetKey: String?,
    onSelect: (String, String) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val targetRequester = remember { BringIntoViewRequester() }
    LaunchedEffect(targetKey) {
        if (targetKey != null) {
            delay(150)
            targetRequester.bringIntoView()
        }
    }
    Surface(
        modifier = Modifier
            .fillMaxSize()
            .testTag("settings_processing"),
        color = OcHubBackground,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 28.dp),
        ) {
            SettingsPageHeader(
                title = context.getString(R.string.ocui_settings_processing),
                subtitle = context.getString(R.string.ocui_settings_processing_summary),
                onBack = onBack,
            )
            if (choices.isEmpty()) {
                Text(
                    text = context.getString(R.string.ocui_settings_processing_unavailable),
                    color = OcTextSecondary,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    modifier = Modifier.padding(top = 16.dp),
                )
            }
            for (choice in choices) {
                val highlighted = targetKey == choice.key
                Column(
                    modifier = if (highlighted) {
                        Modifier.bringIntoViewRequester(targetRequester)
                    } else {
                        Modifier
                    },
                ) {
                    Text(
                        text = choice.title,
                        color = if (highlighted) OcAccent else OcTextPrimary,
                        fontFamily = OcFontDisplay,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = 19.sp,
                        modifier = Modifier.padding(top = 14.dp, start = 2.dp, end = 2.dp, bottom = 7.dp),
                    )
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        for ((index, value) in choice.values.withIndex()) {
                            val entry = choice.entries.getOrNull(index) ?: value
                            val selected = value == choice.selectedValue
                            val shape = RoundedCornerShape(12.dp)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .clip(shape)
                                    .background(if (selected) OcAccentSoft else OcCardDeep)
                                    .border(1.dp, if (selected) Color(0x8CFFB547) else OcLine, shape)
                                    .clickable(enabled = !selected, role = Role.RadioButton) {
                                        onSelect(choice.key, value)
                                    }
                                    .semantics {
                                        contentDescription = "${choice.title}: $entry"
                                        this.selected = selected
                                    }
                                    .testTag("processing_${choice.key}_$value")
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(if (selected) OcAccent else Color.Transparent)
                                        .border(1.5.dp, if (selected) OcAccent else OcLineStrong, CircleShape),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (selected) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_oc_check),
                                            contentDescription = null,
                                            tint = OcOnAccent,
                                            modifier = Modifier.size(14.dp),
                                        )
                                    }
                                }
                                Spacer(Modifier.width(11.dp))
                                Text(
                                    text = entry,
                                    color = if (selected) OcAccent else OcTextPrimary,
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Compose-native replacement for the legacy On-screen GUI settings category: UI placement and
 * immersive-mode choosers plus every show/hide toggle, gated by the same camera capabilities as
 * PreferenceSubGUI. Changes apply immediately without reopening the camera.
 */
@Composable
private fun GuiSettingsScreen(
    choices: List<SettingsChoice>,
    toggles: List<SettingsToggle>,
    quickControlToggles: List<SettingsToggle>,
    targetKey: String?,
    onChoice: (String, String) -> Unit,
    onToggle: (String, Boolean) -> Unit,
    onQuickControlToggle: (String, Boolean) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val targetRequester = remember { BringIntoViewRequester() }
    LaunchedEffect(targetKey) {
        if (targetKey != null) {
            delay(150)
            targetRequester.bringIntoView()
        }
    }
    Surface(
        modifier = Modifier
            .fillMaxSize()
            .testTag("settings_gui"),
        color = OcHubBackground,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 28.dp),
        ) {
            SettingsPageHeader(
                title = context.getString(R.string.ocui_settings_gui),
                subtitle = context.getString(R.string.ocui_settings_gui_summary),
                onBack = onBack,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(OcCardDeep)
                    .border(1.dp, OcLine, RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_oc_info),
                    contentDescription = null,
                    tint = OcAccent,
                    modifier = Modifier.padding(top = 2.dp).size(15.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = context.getString(R.string.ocui_settings_gui_legacy_note),
                    color = OcTextSecondary,
                    fontSize = 11.5.sp,
                    lineHeight = 17.sp,
                )
            }
            SettingsSectionHeader(context.getString(R.string.ocui_settings_gui_layout))
            for (choice in choices) {
                val highlighted = targetKey == choice.key
                Box(
                    modifier = if (highlighted) {
                        Modifier.bringIntoViewRequester(targetRequester)
                    } else {
                        Modifier
                    },
                ) {
                    PreviewChoiceCard(
                        choice = choice,
                        tagPrefix = "gui",
                        onChoice = onChoice,
                        highlighted = highlighted,
                    )
                }
            }
            SettingsSectionHeader(context.getString(R.string.ocui_settings_gui_toggles))
            for (toggle in toggles) {
                val highlighted = targetKey == toggle.key
                Box(
                    modifier = if (highlighted) {
                        Modifier.bringIntoViewRequester(targetRequester)
                    } else {
                        Modifier
                    },
                ) {
                    SettingsToggleRow(
                        toggle = toggle,
                        tagPrefix = "gui",
                        onToggle = onToggle,
                        highlighted = highlighted,
                    )
                }
            }
            if (quickControlToggles.isNotEmpty()) {
                SettingsSectionHeader(context.getString(R.string.ocui_settings_gui_quick_controls))
                Text(
                    text = context.getString(R.string.ocui_quick_controls_summary),
                    color = OcTextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    modifier = Modifier.padding(bottom = 2.dp),
                )
                for (toggle in quickControlToggles) {
                    val highlighted = targetKey == toggle.key
                    Box(
                        modifier = if (highlighted) {
                            Modifier.bringIntoViewRequester(targetRequester)
                        } else {
                            Modifier
                        },
                    ) {
                        SettingsToggleRow(
                            toggle = toggle,
                            tagPrefix = "gui",
                            onToggle = onQuickControlToggle,
                            highlighted = highlighted,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Compose-native replacement for the legacy Camera preview settings category: preview size, ghost
 * image (including the alpha stepper and SAF chooser), focus assist, rotate preview, guides/HUD/
 * overlay choices and on-screen indicator toggles. Changes apply live to DrawPreview.
 */
@Composable
private fun PreviewSettingsScreen(
    choices: List<SettingsChoice>,
    toggles: List<SettingsToggle>,
    ghostImageAlpha: Int,
    targetKey: String?,
    onChoice: (String, String) -> Unit,
    onToggle: (String, Boolean) -> Unit,
    onStepGhostAlpha: (Int) -> Unit,
    onSetGhostAlpha: (Int) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    var showAlphaPicker by remember { mutableStateOf(false) }
    val targetRequester = remember { BringIntoViewRequester() }
    LaunchedEffect(targetKey) {
        if (targetKey != null) {
            delay(150)
            targetRequester.bringIntoView()
        }
    }
    val alphaEntries = remember { (5..80 step 5).map { "$it%" } }
    val alphaIndex = ((ghostImageAlpha - 5) / 5).coerceIn(0, alphaEntries.lastIndex)
    val layoutKeys = setOf(
        PreferenceKeys.PreviewSizePreferenceKey,
        PreferenceKeys.GhostImagePreferenceKey,
        PreferenceKeys.FocusAssistPreferenceKey,
        PreferenceKeys.RotatePreviewPreferenceKey,
    )
    Surface(
        modifier = Modifier
            .fillMaxSize()
            .testTag("settings_preview"),
        color = OcHubBackground,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 28.dp),
        ) {
            SettingsPageHeader(
                title = context.getString(R.string.ocui_settings_preview),
                subtitle = context.getString(R.string.ocui_settings_preview_summary),
                onBack = onBack,
            )
            SettingsSectionHeader(context.getString(R.string.ocui_settings_preview_section_layout))
            for (choice in choices.filter { it.key in layoutKeys }) {
                val highlighted = targetKey == choice.key
                Box(
                    modifier = if (highlighted) {
                        Modifier.bringIntoViewRequester(targetRequester)
                    } else {
                        Modifier
                    },
                ) {
                    PreviewChoiceCard(
                        choice = choice,
                        tagPrefix = "preview",
                        onChoice = onChoice,
                        highlighted = highlighted,
                    )
                }
                if (choice.key == PreferenceKeys.GhostImagePreferenceKey) {
                    Spacer(Modifier.height(8.dp))
                    val alphaHighlighted = targetKey == PreferenceKeys.GhostImageAlphaPreferenceKey
                    Box(
                        modifier = if (alphaHighlighted) {
                            Modifier.bringIntoViewRequester(targetRequester)
                        } else {
                            Modifier
                        },
                    ) {
                        MoreStepperRow(
                            label = context.getString(R.string.preference_ghost_image_alpha),
                            value = "$ghostImageAlpha%",
                            canPrev = ghostImageAlpha > 5,
                            canNext = ghostImageAlpha < 80,
                            onPrev = { onStepGhostAlpha(-1) },
                            onNext = { onStepGhostAlpha(1) },
                            onValueClick = { showAlphaPicker = true },
                            tag = "preview_ghost_alpha",
                            highlighted = alphaHighlighted,
                        )
                    }
                }
            }
            SettingsSectionHeader(context.getString(R.string.ocui_settings_preview_section_overlays))
            for (choice in choices.filter { it.key !in layoutKeys }) {
                val highlighted = targetKey == choice.key
                Box(
                    modifier = if (highlighted) {
                        Modifier.bringIntoViewRequester(targetRequester)
                    } else {
                        Modifier
                    },
                ) {
                    PreviewChoiceCard(
                        choice = choice,
                        tagPrefix = "preview",
                        onChoice = onChoice,
                        highlighted = highlighted,
                    )
                }
            }
            SettingsSectionHeader(context.getString(R.string.ocui_settings_preview_section_indicators))
            for (toggle in toggles) {
                val highlighted = targetKey == toggle.key
                Box(
                    modifier = if (highlighted) {
                        Modifier.bringIntoViewRequester(targetRequester)
                    } else {
                        Modifier
                    },
                ) {
                    SettingsToggleRow(
                        toggle = toggle,
                        tagPrefix = "preview",
                        onToggle = onToggle,
                        highlighted = highlighted,
                    )
                }
            }
        }
    }
    if (showAlphaPicker) {
        StepperValuePickerDialog(
            request = StepperPickerRequest(
                tag = "preview_ghost_alpha",
                title = context.getString(R.string.preference_ghost_image_alpha),
                entries = alphaEntries,
                selectedIndex = alphaIndex,
                onSelectIndex = { index -> onSetGhostAlpha(5 + index * 5) },
            ),
            onDismiss = { showAlphaPicker = false },
        )
    }
}

@Composable
private fun PreviewChoiceCard(
    choice: SettingsChoice,
    tagPrefix: String,
    onChoice: (String, String) -> Unit,
    highlighted: Boolean = false,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = choice.title,
            color = if (highlighted) OcAccent else OcTextPrimary,
            fontFamily = OcFontDisplay,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            lineHeight = 19.sp,
            modifier = Modifier.padding(top = 14.dp, start = 2.dp, end = 2.dp, bottom = 7.dp),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (highlighted) {
                        Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(OcAccentSoft)
                            .border(1.5.dp, OcAccent, RoundedCornerShape(14.dp))
                            .padding(4.dp)
                    } else {
                        Modifier
                    },
                ),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            for ((index, value) in choice.values.withIndex()) {
                val entry = choice.entries.getOrNull(index) ?: value
                val selected = value == choice.selectedValue
                val shape = RoundedCornerShape(12.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .clip(shape)
                        .background(if (selected) OcAccentSoft else OcCardDeep)
                        .border(
                            1.dp,
                            if (selected) Color(0x8CFFB547) else OcLine,
                            shape,
                        )
                        .clickable(enabled = choice.enabled && !selected, role = Role.RadioButton) {
                            onChoice(choice.key, value)
                        }
                        .semantics {
                            contentDescription = "${choice.title}: $entry"
                            this.selected = selected
                        }
                        .alpha(if (choice.enabled) 1f else 0.4f)
                        .testTag("${tagPrefix}_choice_${choice.key}_$value")
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(if (selected) OcAccent else Color.Transparent)
                            .border(1.5.dp, if (selected) OcAccent else OcLineStrong, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (selected) {
                            Icon(
                                painter = painterResource(R.drawable.ic_oc_check),
                                contentDescription = null,
                                tint = OcOnAccent,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                    Spacer(Modifier.width(11.dp))
                    Text(
                        text = entry,
                        color = if (selected) OcAccent else OcTextPrimary,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsToggleRow(
    toggle: SettingsToggle,
    tagPrefix: String,
    onToggle: (String, Boolean) -> Unit,
    highlighted: Boolean = false,
) {
    val checked = toggle.checked
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .heightIn(min = 58.dp)
            .clip(shape)
            .background(if (highlighted) OcAccentSoft else OcSurface)
            .border(1.dp, if (highlighted) OcAccent else OcLine, shape)
            .clickable(enabled = toggle.enabled, role = Role.Checkbox) { onToggle(toggle.key, !checked) }
            .semantics {
                contentDescription = "${toggle.title}. ${toggle.summary}"
                this.selected = checked
            }
            .alpha(if (toggle.enabled) 1f else 0.45f)
            .testTag("${tagPrefix}_toggle_${toggle.key}")
            .padding(start = 14.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = toggle.title,
                color = if (highlighted) OcAccent else OcTextPrimary,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Medium,
                lineHeight = 20.sp,
            )
            Text(
                text = toggle.summary,
                color = OcTextSecondary,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                modifier = Modifier.padding(top = 3.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        OcSwitch(checked = checked)
    }
}

/** Compose-native replacement for the legacy Location settings category. */
@Composable
private fun LocationSettingsScreen(
    toggles: List<SettingsToggle>,
    targetKey: String?,
    onToggle: (String, Boolean) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val targetRequester = remember { BringIntoViewRequester() }
    LaunchedEffect(targetKey) {
        if (targetKey != null) {
            delay(150)
            targetRequester.bringIntoView()
        }
    }
    Surface(
        modifier = Modifier
            .fillMaxSize()
            .testTag("settings_location"),
        color = OcHubBackground,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 28.dp),
        ) {
            SettingsPageHeader(
                title = context.getString(R.string.ocui_settings_location),
                subtitle = context.getString(R.string.ocui_settings_location_summary),
                onBack = onBack,
            )
            for (toggle in toggles) {
                val highlighted = targetKey == toggle.key
                Box(
                    modifier = if (highlighted) {
                        Modifier.bringIntoViewRequester(targetRequester)
                    } else {
                        Modifier
                    },
                ) {
                    SettingsToggleRow(
                        toggle = toggle,
                        tagPrefix = "location",
                        onToggle = onToggle,
                        highlighted = highlighted,
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsActionRow(
    title: String,
    summary: String,
    tag: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    highlighted: Boolean = false,
) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .heightIn(min = 58.dp)
            .clip(shape)
            .background(if (highlighted) OcAccentSoft else OcSurface)
            .border(1.dp, if (highlighted) OcAccent else OcLine, shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .testTag(tag)
            .alpha(if (enabled) 1f else 0.45f)
            .padding(start = 14.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = if (highlighted) OcAccent else OcTextPrimary,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Medium,
                lineHeight = 20.sp,
            )
            Text(
                text = summary,
                color = OcTextSecondary,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                modifier = Modifier.padding(top = 3.dp),
            )
        }
        Spacer(Modifier.width(8.dp))
        Icon(
            painter = painterResource(R.drawable.ic_oc_chevron_right),
            contentDescription = null,
            tint = OcTextFaint,
            modifier = Modifier.size(18.dp),
        )
    }
}

private fun settingsIconForTitle(context: Context, title: String): Int = when (title) {
    context.getString(R.string.ocui_settings_photo) -> R.drawable.ic_photo_camera_white_48dp
    context.getString(R.string.ocui_settings_video) -> R.drawable.ic_videocam_white_48dp
    context.getString(R.string.ocui_settings_controls) -> R.drawable.ic_oc_sliders
    context.getString(R.string.ocui_settings_preview) -> R.drawable.baseline_remove_red_eye_white_48
    context.getString(R.string.ocui_settings_gui) -> R.drawable.ic_oc_layers
    context.getString(R.string.ocui_settings_location) -> R.drawable.ic_oc_location
    context.getString(R.string.ocui_settings_processing) -> R.drawable.ic_exposure_white_48dp
    context.getString(R.string.ocui_settings_manager) -> R.drawable.ic_save_white_48dp
    context.getString(R.string.ocui_settings_licences) -> R.drawable.ic_oc_book
    context.getString(R.string.ocui_settings_legacy) -> R.drawable.ic_oc_phone
    context.getString(R.string.ocui_settings_remote_control_title) -> R.drawable.baseline_bluetooth_white_48
    else -> R.drawable.ic_oc_sliders
}

@Composable
private fun SettingsPageHeader(
    title: String,
    subtitle: String?,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(11.dp))
                .clickable(role = Role.Button, onClick = onBack)
                .semantics { contentDescription = context.getString(R.string.ocui_settings_back) }
                .testTag("settings_back"),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_oc_arrow_back),
                contentDescription = null,
                tint = OcTextPrimary,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(Modifier.width(6.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = context.getString(R.string.ocui_settings_title).uppercase(Locale.ROOT),
                color = OcTextFaint,
                fontFamily = OcFontDisplay,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.3.sp,
            )
            Text(
                text = title,
                color = OcTextPrimary,
                fontFamily = OcFontDisplay,
                fontSize = 22.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.44).sp,
                lineHeight = 25.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(44.dp))
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(OcSurface)
                .border(1.dp, OcLine, RoundedCornerShape(13.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(settingsIconForTitle(context, title)),
                contentDescription = null,
                tint = OcAccent,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = OcTextPrimary,
                fontFamily = OcFontDisplay,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                lineHeight = 19.sp,
            )
            if (!subtitle.isNullOrEmpty()) {
                Text(
                    text = subtitle,
                    color = OcTextSecondary,
                    fontSize = 12.5.sp,
                    lineHeight = 18.sp,
                    modifier = Modifier.padding(top = 3.dp),
                )
            }
        }
    }
}

/** Shared header for the Compose-native utility settings screens. */
@Composable
private fun SettingsScreenHeader(
    title: String,
    subtitle: String?,
    onBack: () -> Unit,
) {
    SettingsPageHeader(title = title, subtitle = subtitle, onBack = onBack)
}

/** Compose-native replacement for the legacy Settings manager category. */
@Composable
private fun SettingsManagerScreen(
    bridge: CameraScreenBridge,
    targetKey: String?,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    var showSave by remember { mutableStateOf(false) }
    var showRestore by remember { mutableStateOf(false) }
    var showReset by remember { mutableStateOf(false) }
    var filename by remember { mutableStateOf("") }
    val targetRequester = remember { BringIntoViewRequester() }
    LaunchedEffect(targetKey) {
        if (targetKey != null) {
            delay(150)
            targetRequester.bringIntoView()
        }
    }
    Surface(
        modifier = Modifier
            .fillMaxSize()
            .testTag("settings_manager"),
        color = OcHubBackground,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 28.dp),
        ) {
            SettingsScreenHeader(
                title = context.getString(R.string.ocui_settings_manager),
                subtitle = context.getString(R.string.ocui_settings_manager_summary),
                onBack = onBack,
            )
            val saveHighlighted = targetKey == "preference_save_settings"
            Box(
                modifier = if (saveHighlighted) Modifier.bringIntoViewRequester(targetRequester) else Modifier,
            ) {
                SettingsActionRow(
                    title = context.getString(R.string.preference_save_settings),
                    summary = context.getString(R.string.preference_save_settings_summary),
                    tag = "settings_manager_action_preference_save_settings",
                    onClick = {
                        filename = bridge.defaultSettingsFilename()
                        showSave = true
                    },
                    highlighted = saveHighlighted,
                )
            }
            val restoreHighlighted = targetKey == "preference_restore_settings"
            Box(
                modifier = if (restoreHighlighted) Modifier.bringIntoViewRequester(targetRequester) else Modifier,
            ) {
                SettingsActionRow(
                    title = context.getString(R.string.preference_restore_settings),
                    summary = context.getString(R.string.preference_restore_settings_summary),
                    tag = "settings_manager_action_preference_restore_settings",
                    onClick = { showRestore = true },
                    highlighted = restoreHighlighted,
                )
            }
            val resetHighlighted = targetKey == "preference_reset"
            Box(
                modifier = if (resetHighlighted) Modifier.bringIntoViewRequester(targetRequester) else Modifier,
            ) {
                SettingsActionRow(
                    title = context.getString(R.string.preference_reset),
                    summary = context.getString(R.string.preference_reset_summary),
                    tag = "settings_manager_action_preference_reset",
                    onClick = { showReset = true },
                    highlighted = resetHighlighted,
                )
            }
        }
    }
    if (showSave) {
        AlertDialog(
            onDismissRequest = { showSave = false },
            title = { Text(context.getString(R.string.preference_save_settings_filename)) },
            text = {
                OutlinedTextField(
                    value = filename,
                    onValueChange = { filename = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("settings_save_filename"),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val name = filename.trim()
                    if (name.isNotEmpty()) {
                        val finalName = if (name.endsWith(".xml", ignoreCase = true)) name else "$name.xml"
                        bridge.saveSettings(finalName)
                    }
                    showSave = false
                }) {
                    Text(context.getString(R.string.ocui_modern_done))
                }
            },
            dismissButton = {
                TextButton(onClick = { showSave = false }) {
                    Text(context.getString(android.R.string.cancel))
                }
            },
        )
    }
    if (showRestore) {
        AlertDialog(
            onDismissRequest = { showRestore = false },
            title = { Text(context.getString(R.string.preference_restore_settings)) },
            text = { Text(context.getString(R.string.preference_restore_settings_question)) },
            confirmButton = {
                TextButton(onClick = {
                    showRestore = false
                    bridge.showLoadSettingsChooser()
                }) {
                    Text(context.getString(android.R.string.yes))
                }
            },
            dismissButton = {
                TextButton(onClick = { showRestore = false }) {
                    Text(context.getString(android.R.string.no))
                }
            },
        )
    }
    if (showReset) {
        AlertDialog(
            onDismissRequest = { showReset = false },
            title = { Text(context.getString(R.string.preference_reset)) },
            text = { Text(context.getString(R.string.preference_reset_question)) },
            confirmButton = {
                TextButton(onClick = {
                    showReset = false
                    bridge.resetAllSettings()
                }) {
                    Text(context.getString(android.R.string.yes))
                }
            },
            dismissButton = {
                TextButton(onClick = { showReset = false }) {
                    Text(context.getString(android.R.string.no))
                }
            },
        )
    }
}

/** Compose-native replacement for the legacy Open source licences category. */
@Composable
private fun LicencesScreen(
    bridge: CameraScreenBridge,
    targetKey: String?,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    var dialogTitle by remember { mutableStateOf<String?>(null) }
    var dialogText by remember { mutableStateOf("") }
    val targetRequester = remember { BringIntoViewRequester() }
    LaunchedEffect(targetKey) {
        if (targetKey != null) {
            delay(150)
            targetRequester.bringIntoView()
        }
    }
    Surface(
        modifier = Modifier
            .fillMaxSize()
            .testTag("settings_licences"),
        color = OcHubBackground,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 28.dp),
        ) {
            SettingsScreenHeader(
                title = context.getString(R.string.ocui_settings_licences),
                subtitle = context.getString(R.string.ocui_settings_licences_summary),
                onBack = onBack,
            )
            val assetLicences = listOf(
                Triple("preference_licence_open_camera", R.string.preference_licence_open_camera, R.string.preference_licence_open_camera_text) to "gpl-3.0.txt",
                Triple("preference_licence_androidx", R.string.preference_licence_androidx, R.string.preference_licence_androidx_text) to "androidx_LICENSE-2.0.txt",
                Triple("preference_licence_google_icons", R.string.preference_licence_google_icons, R.string.preference_licence_google_icons_text) to "google_material_design_icons_LICENSE-2.0.txt",
            )
            for ((meta, asset) in assetLicences) {
                val (key, titleRes, summaryRes) = meta
                val highlighted = targetKey == key
                Box(
                    modifier = if (highlighted) Modifier.bringIntoViewRequester(targetRequester) else Modifier,
                ) {
                    SettingsActionRow(
                        title = context.getString(titleRes),
                        summary = context.getString(summaryRes),
                        tag = "licences_row_$key",
                        onClick = {
                            val title = context.getString(titleRes)
                            try {
                                dialogText = context.assets.open(asset).bufferedReader().use { it.readText() }
                                dialogTitle = title
                            } catch (e: Exception) {
                                dialogText = context.getString(R.string.open_files_saf_exception_generic)
                                dialogTitle = title
                            }
                        },
                        highlighted = highlighted,
                    )
                }
            }
            val onlineHighlighted = targetKey == "preference_licence_online"
            Box(
                modifier = if (onlineHighlighted) Modifier.bringIntoViewRequester(targetRequester) else Modifier,
            ) {
                SettingsActionRow(
                    title = context.getString(R.string.preference_licence_online),
                    summary = context.getString(R.string.preference_licence_online_text),
                    tag = "licences_row_preference_licence_online",
                    onClick = { bridge.openOnlineLicences() },
                    highlighted = onlineHighlighted,
                )
            }
        }
    }
    val title = dialogTitle
    if (title != null) {
        AlertDialog(
            onDismissRequest = { dialogTitle = null },
            title = { Text(title) },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    Text(
                        text = dialogText,
                        color = OcTextPrimary,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { dialogTitle = null }, modifier = Modifier.testTag("licence_dialog_ok")) {
                    Text(context.getString(R.string.ocui_settings_dialog_ok))
                }
            },
        )
    }
}

/** Compose-native replacement for the legacy root "Misc" preferences (online help, camera API, privacy, about). */
@Composable
private fun MiscSettingsScreen(
    state: CameraScreenState,
    bridge: CameraScreenBridge,
    targetKey: String?,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    var showPrivacy by remember { mutableStateOf(false) }
    var showAbout by remember { mutableStateOf(false) }
    val targetRequester = remember { BringIntoViewRequester() }
    LaunchedEffect(targetKey) {
        if (targetKey != null) {
            delay(150)
            targetRequester.bringIntoView()
        }
    }
    Surface(
        modifier = Modifier
            .fillMaxSize()
            .testTag("settings_misc"),
        color = OcHubBackground,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 28.dp),
        ) {
            SettingsScreenHeader(
                title = context.getString(R.string.ocui_settings_legacy),
                subtitle = context.getString(R.string.ocui_settings_legacy_summary),
                onBack = onBack,
            )
            state.cameraApiChoice?.let { choice ->
                val highlighted = targetKey == choice.key
                Box(
                    modifier = if (highlighted) Modifier.bringIntoViewRequester(targetRequester) else Modifier,
                ) {
                    PreviewChoiceCard(
                        choice = choice,
                        tagPrefix = "misc",
                        onChoice = { _, value -> bridge.setCameraApi(value) },
                        highlighted = highlighted,
                    )
                }
            }
            val onlineHelpHighlighted = targetKey == "preference_online_help"
            Box(
                modifier = if (onlineHelpHighlighted) Modifier.bringIntoViewRequester(targetRequester) else Modifier,
            ) {
                SettingsActionRow(
                    title = context.getString(R.string.preference_online_help),
                    summary = context.getString(R.string.preference_online_help_summary),
                    tag = "misc_action_preference_online_help",
                    onClick = { bridge.openOnlineHelp() },
                    highlighted = onlineHelpHighlighted,
                )
            }
            val privacyHighlighted = targetKey == "preference_privacy_policy"
            Box(
                modifier = if (privacyHighlighted) Modifier.bringIntoViewRequester(targetRequester) else Modifier,
            ) {
                SettingsActionRow(
                    title = context.getString(R.string.preference_privacy_policy),
                    summary = context.getString(R.string.preference_privacy_policy_summary),
                    tag = "misc_action_preference_privacy_policy",
                    onClick = { showPrivacy = true },
                    highlighted = privacyHighlighted,
                )
            }
            val aboutHighlighted = targetKey == "preference_about"
            Box(
                modifier = if (aboutHighlighted) Modifier.bringIntoViewRequester(targetRequester) else Modifier,
            ) {
                SettingsActionRow(
                    title = context.getString(R.string.preference_about),
                    summary = context.getString(R.string.preference_about_summary),
                    tag = "misc_action_preference_about",
                    onClick = { showAbout = true },
                    highlighted = aboutHighlighted,
                )
            }
        }
    }
    if (showPrivacy) {
        AlertDialog(
            onDismissRequest = { showPrivacy = false },
            title = { Text(context.getString(R.string.ocui_settings_privacy_title)) },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    Text(
                        text = Html.fromHtml(context.getString(R.string.preference_privacy_policy_text), Html.FROM_HTML_MODE_LEGACY).toString(),
                        color = OcTextPrimary,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showPrivacy = false }) {
                    Text(context.getString(R.string.ocui_settings_dialog_ok))
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showPrivacy = false
                    bridge.openOnlinePrivacyPolicy()
                }) {
                    Text(context.getString(R.string.preference_privacy_policy_online))
                }
            },
        )
    }
    if (showAbout) {
        val aboutText = remember {
            try {
                val pInfo = context.packageManager.getPackageInfo(context.packageName, 0)
                context.getString(
                    R.string.ocui_settings_about_body,
                    pInfo.versionName ?: "?",
                    pInfo.versionCode,
                    context.packageName,
                )
            } catch (e: Exception) {
                context.getString(R.string.ocui_settings_about_body, "?", 0, context.packageName)
            }
        }
        AlertDialog(
            onDismissRequest = { showAbout = false },
            title = { Text(context.getString(R.string.ocui_settings_about_title)) },
            text = { Text(aboutText, color = OcTextPrimary, fontSize = 13.sp, lineHeight = 18.sp) },
            confirmButton = {
                TextButton(onClick = { showAbout = false }) {
                    Text(context.getString(R.string.ocui_settings_dialog_ok))
                }
            },
        )
    }
}

// ----- Landscape preview ------------------------------------------------------------------------

private data class LandscapeOption(
    val label: String,
    val value: String,
    val iconRes: Int,
    val active: Boolean,
    val contentDescription: String,
    val testTag: String,
    val onClick: () -> Unit,
)

@Composable
private fun LandscapeRail(
    state: CameraScreenState,
    onFlash: () -> Unit,
    onFormatCycle: () -> Unit,
    onFormatLongPress: () -> Unit,
    onPhotoMode: () -> Unit,
    onVideoMode: () -> Unit,
    onToggleControls: () -> Unit,
    onMore: () -> Unit,
    onSettings: () -> Unit,
    onToggleRailSide: () -> Unit,
    onQuickExpand: () -> Unit,
    onQuickCollapse: () -> Unit,
    onQuickControlClick: (String) -> Unit,
    onQuickControlLongClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val hidden = state.cameraControlsHidden
    val railLeft = state.landscapeRailLeft
    val railWidth = if (hidden) 132.dp else 224.dp
    val background = if (railLeft) {
        Brush.horizontalGradient(
            0f to Color(0xEB050609),
            0.7f to Color(0xCC050609),
            1f to Color(0xA3050609),
        )
    } else {
        Brush.horizontalGradient(
            0f to Color(0xA3050609),
            0.3f to Color(0xCC050609),
            1f to Color(0xEB050609),
        )
    }
    val moreValue = if (state.isVideo) {
        (state.videoResolutionEntries.getOrNull(state.videoResolutionIndex) ?: "")
            .substringBefore(' ')
    } else {
        state.photoModes.firstOrNull { it.selected }?.shortLabel
            ?: state.photoModes.firstOrNull()?.shortLabel
            ?: ""
    }
    val options = ArrayList<LandscapeOption>(6)
    if (state.supportsFlash) {
        options.add(
            LandscapeOption(
                label = context.getString(R.string.ocui_modern_flash_label),
                value = state.flashLabel,
                iconRes = state.flashIconRes,
                active = false,
                contentDescription = context.getString(R.string.ocui_modern_flash_cd, state.flashLabel),
                testTag = "landscape_option_flash",
                onClick = onFlash,
            ),
        )
    }
    if (state.formatVisible) {
        val format = formatLabel(state.effectiveFormat)
        options.add(
            LandscapeOption(
                label = context.getString(R.string.ocui_landscape_format),
                value = format,
                iconRes = R.drawable.ic_oc_file,
                active = false,
                contentDescription = context.getString(R.string.ocui_format_top_cd, format),
                testTag = "landscape_option_format",
                onClick = onFormatCycle,
            ),
        )
    }
    options.add(
        LandscapeOption(
            label = context.getString(R.string.ocui_landscape_controls),
            value = context.getString(
                if (hidden) R.string.ocui_landscape_controls_hidden else R.string.ocui_landscape_controls_shown,
            ),
            iconRes = if (hidden) R.drawable.ic_oc_eye_off else R.drawable.ic_oc_eye,
            active = hidden,
            contentDescription = context.getString(
                if (hidden) R.string.ocui_camera_show_controls_cd else R.string.ocui_camera_hide_controls_cd,
            ),
            testTag = "landscape_option_controls",
            onClick = onToggleControls,
        ),
    )
    options.add(
        LandscapeOption(
            label = context.getString(R.string.ocui_landscape_more),
            value = moreValue,
            iconRes = R.drawable.ic_oc_sliders,
            active = false,
            contentDescription = context.getString(R.string.ocui_modern_more_cd),
            testTag = "landscape_option_more",
            onClick = onMore,
        ),
    )
    options.add(
        LandscapeOption(
            label = context.getString(R.string.ocui_landscape_settings),
            value = context.getString(R.string.ocui_landscape_settings_open),
            iconRes = R.drawable.settings,
            active = false,
            contentDescription = context.getString(R.string.ocui_modern_settings_cd),
            testTag = "landscape_option_settings",
            onClick = onSettings,
        ),
    )
    options.add(
        LandscapeOption(
            label = context.getString(R.string.ocui_landscape_rail),
            value = context.getString(
                if (railLeft) R.string.ocui_landscape_move_right else R.string.ocui_landscape_move_left,
            ),
            iconRes = if (railLeft) R.drawable.ic_oc_dock_right else R.drawable.ic_oc_dock_left,
            active = false,
            contentDescription = context.getString(
                if (railLeft) R.string.ocui_landscape_move_rail_right_cd else R.string.ocui_landscape_move_rail_left_cd,
            ),
            testTag = "landscape_option_rail",
            onClick = onToggleRailSide,
        ),
    )

    Column(
        modifier = modifier
            .width(railWidth)
            .fillMaxHeight()
            .background(background)
            .drawBehind {
                val x = if (railLeft) size.width - 0.5.dp.toPx() else 0.5.dp.toPx()
                drawLine(
                    color = Color(0x24F4F2EC),
                    start = Offset(x, 0f),
                    end = Offset(x, size.height),
                    strokeWidth = 1.dp.toPx(),
                )
            }
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(start = 8.dp, end = 8.dp, top = 7.dp, bottom = 8.dp)
            .semantics { contentDescription = context.getString(R.string.ocui_landscape_rail_cd) }
            .testTag("landscape_rail"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        ModeSwitch(
            isVideo = state.isVideo,
            enabled = state.ready && !state.isVideoRecording && !state.isBusy,
            onPhotoMode = onPhotoMode,
            onVideoMode = onVideoMode,
            compact = true,
            fillWidth = true,
        )
        LandscapeOptionsGrid(
            options = options,
            columns = if (hidden) 1 else 2,
        )
        if (!hidden && state.quickControlsVisible) {
            LandscapeQuickControls(
                controls = state.quickControls,
                expanded = !state.quickControlsCollapsed,
                onExpand = onQuickExpand,
                onCollapse = onQuickCollapse,
                onControlClick = onQuickControlClick,
                onControlLongClick = onQuickControlLongClick,
            )
        }
    }
}

@Composable
private fun LandscapeOptionsGrid(
    options: List<LandscapeOption>,
    columns: Int,
    modifier: Modifier = Modifier,
) {
    if (options.isEmpty()) return
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        for (rowOptions in options.chunked(columns)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                for (option in rowOptions) {
                    LandscapeOptionTile(
                        option = option,
                        modifier = Modifier.weight(1f),
                    )
                }
                repeat(columns - rowOptions.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun LandscapeOptionTile(
    option: LandscapeOption,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(7.dp)
    Row(
        modifier = modifier
            .heightIn(min = 34.dp)
            .clip(shape)
            .background(if (option.active) Color(0xC72A1F0D) else Color(0xB80D0F14))
            .border(1.dp, if (option.active) Color(0x8CFFB547) else Color(0x29F4F2EC), shape)
            .clickable(role = Role.Button, onClick = option.onClick)
            .semantics {
                contentDescription = option.contentDescription
                selected = option.active
            }
            .testTag(option.testTag)
            .padding(horizontal = 6.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(option.iconRes),
            contentDescription = null,
            tint = if (option.active) OcAccent else Color(0xFFEAE7DF),
            modifier = Modifier.size(14.dp),
        )
        Spacer(Modifier.width(5.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = option.label.uppercase(Locale.ROOT),
                color = if (option.active) OcAccent else Color(0xFFA6A9B2),
                fontFamily = OcFontDisplay,
                fontSize = 8.sp,
                fontWeight = FontWeight.SemiBold,
                lineHeight = 9.sp,
                letterSpacing = 0.56.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (option.value.isNotEmpty()) {
                Text(
                    text = option.value,
                    color = if (option.active) OcAccent else Color(0xFFF4F2EC),
                    fontFamily = OcFontDisplay,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun LandscapeQuickControls(
    controls: List<QuickControl>,
    expanded: Boolean,
    onExpand: () -> Unit,
    onCollapse: () -> Unit,
    onControlClick: (String) -> Unit,
    onControlLongClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val activeCount = controls.count { it.active }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .drawBehind {
                drawLine(
                    color = Color(0x1FF4F2EC),
                    start = Offset(0f, 0f),
                    end = Offset(size.width, 0f),
                    strokeWidth = 1.dp.toPx(),
                )
            }
            .padding(top = 5.dp)
            .testTag("landscape_quick_controls"),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 22.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = context.getString(R.string.ocui_landscape_quick_controls_cd).uppercase(Locale.ROOT),
                color = Color(0xDBF4F2EC),
                fontFamily = OcFontDisplay,
                fontSize = 8.5.sp,
                fontWeight = FontWeight.SemiBold,
                lineHeight = 10.sp,
                letterSpacing = 0.85.sp,
                maxLines = 1,
            )
            val toggleShape = RoundedCornerShape(6.dp)
            Row(
                modifier = Modifier
                    .height(22.dp)
                    .clip(toggleShape)
                    .background(Color(0x990D0F14))
                    .border(1.dp, Color(0x2EF4F2EC), toggleShape)
                    .clickable(
                        role = Role.Button,
                        onClick = { if (expanded) onCollapse() else onExpand() },
                    )
                    .semantics {
                        contentDescription = context.getString(
                            if (expanded) R.string.ocui_quick_controls_hide_strip else R.string.ocui_quick_controls_show_strip,
                        )
                    }
                    .testTag("landscape_quick_controls_toggle")
                    .padding(horizontal = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painter = painterResource(
                        if (expanded) R.drawable.ic_oc_chevron_up else R.drawable.ic_oc_chevron_down,
                    ),
                    contentDescription = null,
                    tint = Color(0xFFEAE7DF),
                    modifier = Modifier.size(12.dp),
                )
                Spacer(Modifier.width(3.dp))
                Text(
                    text = context.getString(R.string.ocui_quick_controls_active_count, activeCount),
                    color = Color(0xFFEAE7DF),
                    fontFamily = OcFontMono,
                    fontSize = 8.sp,
                    lineHeight = 10.sp,
                    maxLines = 1,
                )
            }
        }
        if (expanded) {
            if (controls.isEmpty()) {
                Text(
                    text = context.getString(R.string.ocui_quick_controls_empty),
                    color = OcTextFaint,
                    fontSize = 9.5.sp,
                    lineHeight = 13.sp,
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (rowControls in controls.chunked(2)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            for (control in rowControls) {
                                LandscapeQuickControlTile(
                                    control = control,
                                    onClick = { onControlClick(control.id) },
                                    onLongClick = if (control.id == QUICK_CONTROL_GRID) {
                                        { onControlLongClick(control.id) }
                                    } else {
                                        null
                                    },
                                    onMoreClick = if (control.id == QUICK_CONTROL_GRID) {
                                        { onControlLongClick(control.id) }
                                    } else {
                                        null
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (rowControls.size == 1) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LandscapeQuickControlTile(
    control: QuickControl,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    onMoreClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val active = control.active
    val text = if (control.valueLabel != null) {
        "${control.title} \u00B7 ${control.valueLabel}"
    } else {
        control.title
    }
    val description = if (control.valueLabel != null) {
        context.getString(R.string.ocui_quick_control_value_cd, text)
    } else {
        val stateLabel = context.getString(
            if (active) R.string.ocui_quick_control_on else R.string.ocui_quick_control_off,
        )
        context.getString(R.string.ocui_quick_control_state_cd, control.title, stateLabel)
    }
    val shape = RoundedCornerShape(7.dp)
    Row(
        modifier = modifier
            .height(32.dp)
            .clip(shape)
            .background(if (active) Color(0xB834250E) else Color(0xB80D0F14))
            .border(1.dp, if (active) Color(0x85FFB547) else Color(0x2EF4F2EC), shape),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .combinedClickable(
                    role = Role.Button,
                    onClick = onClick,
                    onLongClick = onLongClick?.let { action ->
                        {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            action()
                        }
                    },
                )
                .semantics {
                    contentDescription = description
                    selected = active
                }
                .testTag("quick_control_${control.id}")
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(quickControlIcon(control.id)),
                contentDescription = null,
                tint = if (active) OcAccent else Color(0xFFF4F2EC),
                modifier = Modifier.size(13.dp),
            )
            Spacer(Modifier.width(5.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = control.title,
                    color = if (active) OcAccent else Color(0xFFF4F2EC),
                    fontFamily = OcFontDisplay,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (control.valueLabel != null) {
                    Text(
                        text = control.valueLabel,
                        color = if (active) OcAccent else Color(0xFFD9D7D1),
                        fontFamily = OcFontMono,
                        fontSize = 8.sp,
                        lineHeight = 9.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        if (onMoreClick != null) {
            Box(
                modifier = Modifier
                    .width(22.dp)
                    .fillMaxHeight()
                    .drawBehind {
                        drawLine(
                            color = if (active) Color(0x4DFFB547) else Color(0x1FF4F2EC),
                            start = Offset(0f, 0f),
                            end = Offset(0f, size.height),
                            strokeWidth = 1.dp.toPx(),
                        )
                    }
                    .clickable(role = Role.Button, onClick = onMoreClick)
                    .semantics {
                        contentDescription = context.getString(R.string.ocui_quick_grid_style_cd)
                    }
                    .testTag("quick_control_${control.id}_more"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_oc_chevron_down),
                    contentDescription = null,
                    tint = if (active) OcAccent else OcTextSecondary,
                    modifier = Modifier.size(11.dp),
                )
            }
        }
    }
}

@Composable
private fun LandscapeCaptureRow(
    state: CameraScreenState,
    galleryImage: ImageBitmap?,
    onGallery: () -> Unit,
    onShutter: () -> Unit,
    onSwitchCamera: () -> Unit,
    onGalleryPositioned: (Float, Float, Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .testTag("landscape_capture_row")
            .padding(horizontal = 8.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        GalleryButton(
            galleryImage = galleryImage,
            onGallery = onGallery,
            onGalleryPositioned = onGalleryPositioned,
        )
        ShutterButton(state = state, onClick = onShutter, sizeDp = 58)
        if (state.canSwitchCamera) {
            SwitchCameraButton(onSwitchCamera = onSwitchCamera)
        }
    }
}

// ----- Top bar ----------------------------------------------------------------------------------

@Composable
private fun CameraHud(
    state: CameraScreenState,
    bridge: CameraScreenBridge,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val showTime = state.hudShowTime
    val showBattery = state.hudShowBattery
    val showFreeMemory = state.hudShowFreeMemory
    val cameraId = state.hudCameraId
    var timeText by remember { mutableStateOf("") }
    var batteryText by remember { mutableStateOf("") }
    var freeText by remember { mutableStateOf("") }

    LaunchedEffect(showTime) {
        if (!showTime) return@LaunchedEffect
        while (isActive) {
            timeText = DateFormat.getTimeFormat(context).format(Date())
            delay(1000)
        }
    }
    LaunchedEffect(showBattery) {
        if (!showBattery) return@LaunchedEffect
        while (isActive) {
            val status = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val level = status?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = status?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
            batteryText = if (level >= 0 && scale > 0) "${level * 100 / scale}%" else ""
            delay(15_000)
        }
    }
    LaunchedEffect(showFreeMemory) {
        if (!showFreeMemory) return@LaunchedEffect
        while (isActive) {
            val freeMb = withContext(Dispatchers.IO) { bridge.activity.getFreeMemoryMBForHud() }
            freeText = if (freeMb >= 0) {
                String.format(Locale.US, "%.1f %s", freeMb / 1024f, context.getString(R.string.gb_abbreviation))
            } else {
                ""
            }
            delay(15_000)
        }
    }

    val parts = ArrayList<String>(4)
    if (showTime && timeText.isNotEmpty()) parts.add(timeText)
    if (cameraId != null) parts.add(cameraId)
    if (showBattery && batteryText.isNotEmpty()) parts.add(batteryText)
    if (showFreeMemory && freeText.isNotEmpty()) {
        parts.add(context.getString(R.string.free_memory) + " " + freeText)
    }
    if (parts.isEmpty()) return
    Surface(
        modifier = modifier.testTag("camera_hud"),
        shape = RoundedCornerShape(5.dp),
        color = Color(0xD108090C),
    ) {
        Text(
            text = parts.joinToString("  ·  "),
            color = Color(0xFFEAE7DF),
            fontFamily = OcFontMono,
            fontSize = 9.sp,
            lineHeight = 12.sp,
            letterSpacing = 0.3.sp,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

/**
 * Quick-controls block in the camera deck: expanded rail of grouped shortcut chips with a
 * collapse button, or a compact header row that expands it again. Active chips use the amber
 * "safelight" accent; Grid includes a chevron for its style picker.
 */
@Composable
private fun QuickControlsBlock(
    controls: List<QuickControl>,
    expanded: Boolean,
    onExpand: () -> Unit,
    onCollapse: () -> Unit,
    onControlClick: (String) -> Unit,
    onControlLongClick: (String) -> Unit,
) {
    val context = LocalContext.current
    val activeCount = controls.count { it.active }
    Column(modifier = Modifier.fillMaxWidth()) {
        if (!expanded) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(30.dp)
                    .clickable(role = Role.Button, onClick = onExpand)
                    .semantics { contentDescription = context.getString(R.string.ocui_quick_controls_show_strip) }
                    .testTag("quick_controls_expand")
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_oc_chevron_up),
                    contentDescription = null,
                    tint = Color(0xFFF4F2EC),
                    modifier = Modifier.size(13.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = context.getString(R.string.ocui_quick_controls_expand).uppercase(Locale.ROOT),
                    color = Color(0xFFF4F2EC),
                    fontFamily = OcFontDisplay,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.9.sp,
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = context.getString(R.string.ocui_quick_controls_active_count, activeCount),
                    color = Color(0xFFF4F2EC),
                    fontFamily = OcFontMono,
                    fontSize = 9.sp,
                    letterSpacing = 0.3.sp,
                )
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .testTag("quick_controls_strip")
                    .padding(start = 8.dp, end = 8.dp, top = 1.dp, bottom = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier
                        .height(32.dp)
                        .widthIn(min = 34.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(Color(0xD108090C))
                        .border(1.dp, Color(0x3DF4F2EC), RoundedCornerShape(7.dp))
                        .clickable(role = Role.Button, onClick = onCollapse)
                        .semantics { contentDescription = context.getString(R.string.ocui_quick_controls_hide_strip) }
                        .testTag("quick_controls_collapse")
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_oc_chevron_up),
                        contentDescription = null,
                        tint = Color(0xFFF4F2EC),
                        modifier = Modifier.size(13.dp),
                    )
                    Spacer(Modifier.width(2.dp))
                    Text(
                        text = activeCount.toString(),
                        color = Color(0xFFF4F2EC),
                        fontFamily = OcFontMono,
                        fontSize = 9.sp,
                    )
                }
                if (controls.isEmpty()) {
                    Text(
                        text = context.getString(R.string.ocui_quick_controls_empty),
                        color = Color(0xFFF4F2EC),
                        fontSize = 10.sp,
                        lineHeight = 13.sp,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
                for (control in controls) {
                    QuickControlChip(
                        control = control,
                        onClick = { onControlClick(control.id) },
                        onLongClick = if (control.id == QUICK_CONTROL_GRID) {
                            { onControlLongClick(control.id) }
                        } else {
                            null
                        },
                        onMoreClick = if (control.id == QUICK_CONTROL_GRID) {
                            { onControlLongClick(control.id) }
                        } else {
                            null
                        },
                    )
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0x1FF4F2EC)))
    }
}

private fun quickControlIcon(id: String): Int = when (id) {
    QUICK_CONTROL_HISTOGRAM -> R.drawable.ic_oc_histogram
    QUICK_CONTROL_GRID -> R.drawable.ic_oc_grid
    QUICK_CONTROL_TIMER -> R.drawable.ic_oc_timer
    QUICK_CONTROL_AUTO_LEVEL -> R.drawable.ic_oc_auto_level
    QUICK_CONTROL_FOCUS_PEAKING -> R.drawable.ic_oc_focus_peaking
    QUICK_CONTROL_ZEBRA_STRIPES -> R.drawable.ic_oc_zebra
    QUICK_CONTROL_LOCATION -> R.drawable.ic_oc_location
    else -> R.drawable.ic_oc_sliders
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun QuickControlChip(
    control: QuickControl,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    onMoreClick: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val active = control.active
    val text = if (control.valueLabel != null) {
        "${control.title} · ${control.valueLabel}"
    } else {
        control.title
    }
    val description = if (control.valueLabel != null) {
        context.getString(R.string.ocui_quick_control_value_cd, text)
    } else {
        val stateLabel = context.getString(
            if (active) R.string.ocui_quick_control_on else R.string.ocui_quick_control_off,
        )
        context.getString(R.string.ocui_quick_control_state_cd, control.title, stateLabel)
    }
    val shape = RoundedCornerShape(7.dp)
    Row(
        modifier = Modifier
            .height(32.dp)
            .clip(shape)
            .background(if (active) Color(0xB834250E) else Color(0xB80D0F14))
            .border(1.dp, if (active) Color(0x8CFFB547) else Color(0x33F4F2EC), shape),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .fillMaxHeight()
                .combinedClickable(
                    role = Role.Button,
                    onClick = onClick,
                    onLongClick = onLongClick?.let { action ->
                        {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            action()
                        }
                    },
                )
                .semantics {
                    contentDescription = description
                    selected = active
                }
                .testTag("quick_control_${control.id}")
                .padding(horizontal = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(quickControlIcon(control.id)),
                contentDescription = null,
                tint = if (active) OcAccent else Color(0xFFF4F2EC),
                modifier = Modifier.size(13.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = control.title,
                color = if (active) OcAccent else Color(0xFFF4F2EC),
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
            if (control.valueLabel != null) {
                Spacer(Modifier.width(4.dp))
                Text(
                    text = control.valueLabel,
                    color = if (active) OcAccent else Color(0xFFD9D7D1),
                    fontFamily = OcFontMono,
                    fontSize = 9.sp,
                    maxLines = 1,
                )
            }
        }
        if (onMoreClick != null) {
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .fillMaxHeight()
                    .background(if (active) Color(0x4DFFB547) else OcLine),
            )
            Box(
                modifier = Modifier
                    .width(30.dp)
                    .fillMaxHeight()
                    .clickable(role = Role.Button, onClick = onMoreClick)
                    .semantics {
                        contentDescription = context.getString(R.string.ocui_quick_grid_style_cd)
                    }
                    .testTag("quick_control_${control.id}_more"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_oc_chevron_down),
                    contentDescription = null,
                    tint = if (active) OcAccent else OcTextSecondary,
                    modifier = Modifier.size(12.dp),
                )
            }
        }
    }
}

@Composable
private fun ModernTopBar(
    state: CameraScreenState,
    onFlash: () -> Unit,
    onFormatCycle: () -> Unit,
    onFormatLongPress: () -> Unit,
    onPhotoMode: () -> Unit,
    onVideoMode: () -> Unit,
    onToggleControls: () -> Unit,
    onMore: () -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    Row(
        modifier = modifier.padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (state.supportsFlash) {
                val flashCd = context.getString(R.string.ocui_modern_flash_cd, state.flashLabel)
                Surface(
                    modifier = Modifier
                        .height(38.dp)
                        .widthIn(min = 38.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .clickable(role = Role.Button, onClick = onFlash)
                        .semantics { contentDescription = flashCd }
                        .testTag("modern_flash"),
                    shape = RoundedCornerShape(9.dp),
                    color = OcBarSurface,
                    border = BorderStroke(1.dp, Color(0x29F4F2EC)),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            painter = painterResource(state.flashIconRes),
                            contentDescription = null,
                            tint = OcTextPrimary,
                            modifier = Modifier.size(15.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = state.flashLabel,
                            color = OcTextPrimary,
                            fontFamily = OcFontDisplay,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.2.sp,
                            maxLines = 1,
                        )
                    }
                }
            }
            // Capture format sits in the top row beside flash; tap cycles JPG -> RAW -> JPG+RAW.
            if (state.formatVisible) {
                FormatCyclePill(
                    format = state.effectiveFormat,
                    onClick = onFormatCycle,
                    onLongClick = onFormatLongPress,
                )
            }
        }

        ModeSwitch(
            isVideo = state.isVideo,
            enabled = state.ready && !state.isVideoRecording && !state.isBusy,
            onPhotoMode = onPhotoMode,
            onVideoMode = onVideoMode,
        )

        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RoundIconButton(
                iconRes = if (state.cameraControlsHidden) R.drawable.ic_oc_eye_off else R.drawable.ic_oc_eye,
                contentDescription = context.getString(
                    if (state.cameraControlsHidden) {
                        R.string.ocui_camera_show_controls_cd
                    } else {
                        R.string.ocui_camera_hide_controls_cd
                    },
                ),
                onClick = onToggleControls,
                active = state.cameraControlsHidden,
                modifier = Modifier.testTag("modern_controls_toggle"),
            )
            Spacer(Modifier.width(4.dp))
            RoundIconButton(
                iconRes = R.drawable.ic_oc_more,
                contentDescription = context.getString(R.string.ocui_modern_more_cd),
                onClick = onMore,
                modifier = Modifier.testTag("modern_more"),
            )
            Spacer(Modifier.width(4.dp))
            RoundIconButton(
                iconRes = R.drawable.settings,
                contentDescription = context.getString(R.string.ocui_modern_settings_cd),
                onClick = onSettings,
                modifier = Modifier.testTag("modern_settings"),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FormatCyclePill(
    format: CaptureFormat,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val label = formatLabel(format)
    val contentDescription = context.getString(R.string.ocui_format_top_cd, label)
    Surface(
        modifier = modifier
            .height(38.dp)
            .widthIn(min = 38.dp)
            .clip(RoundedCornerShape(9.dp))
            .combinedClickable(
                role = Role.Button,
                onClick = onClick,
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongClick()
                },
            )
            .semantics { this.contentDescription = contentDescription }
            .testTag("format_cycle"),
        shape = RoundedCornerShape(9.dp),
        color = OcBarSurface,
        border = BorderStroke(1.dp, Color(0x29F4F2EC)),
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 7.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                color = if (format == CaptureFormat.JPG) OcTextPrimary else OcAccent,
                fontFamily = OcFontMono,
                fontSize = 9.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.1.sp,
                maxLines = 1,
            )
        }
    }
}

private fun formatLabel(format: CaptureFormat): String = when (format) {
    CaptureFormat.JPG -> "JPG"
    CaptureFormat.RAW -> "RAW"
    CaptureFormat.JPG_RAW -> "JPG+RAW"
}

@Composable
private fun RoundIconButton(
    iconRes: Int,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    sizeDp: Int = 38,
    cornerDp: Int = 9,
    active: Boolean = false,
) {
    val shape = RoundedCornerShape(cornerDp.dp)
    Box(
        modifier = modifier
            .size(sizeDp.dp)
            .clip(shape)
            .background(if (active) Color(0xDB2A1F0D) else OcBarSurface)
            .border(1.dp, if (active) Color(0x8CFFB547) else Color(0x29F4F2EC), shape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics {
                this.contentDescription = contentDescription
                selected = active
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = if (active) OcAccent else OcTextPrimary,
            modifier = Modifier.size((sizeDp * 0.48f).dp),
        )
    }
}

@Composable
private fun ModeSwitch(
    isVideo: Boolean,
    enabled: Boolean,
    onPhotoMode: () -> Unit,
    onVideoMode: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    fillWidth: Boolean = false,
) {
    val context = LocalContext.current
    val switchModifier = modifier
        .then(if (fillWidth) Modifier.fillMaxWidth() else Modifier)
        .height(if (compact) 34.dp else 38.dp)
    Surface(
        modifier = switchModifier,
        shape = RoundedCornerShape(9.dp),
        color = OcBarSurface,
        border = BorderStroke(1.dp, Color(0x29F4F2EC)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxHeight()
                .then(if (fillWidth) Modifier.fillMaxWidth() else Modifier)
                .padding(if (compact) 1.dp else 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            ModeSegment(
                label = context.getString(R.string.ocui_modern_photo),
                selected = !isVideo,
                enabled = enabled,
                contentDescription = context.getString(R.string.ocui_modern_photo_cd),
                onClick = onPhotoMode,
                testTag = "mode_photo",
                modifier = if (fillWidth) Modifier.weight(1f) else Modifier,
                compact = compact,
            )
            ModeSegment(
                label = context.getString(R.string.ocui_modern_video),
                selected = isVideo,
                enabled = enabled,
                contentDescription = context.getString(R.string.ocui_modern_video_cd),
                onClick = onVideoMode,
                testTag = "mode_video",
                modifier = if (fillWidth) Modifier.weight(1f) else Modifier,
                compact = compact,
            )
        }
    }
}

@Composable
private fun ModeSegment(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    contentDescription: String,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    Box(
        modifier = modifier
            .fillMaxHeight()
            .then(if (compact) Modifier else Modifier.widthIn(min = 44.dp))
            .clip(RoundedCornerShape(6.dp))
            .background(if (selected) OcTextPrimary else Color.Transparent)
            .clickable(
                enabled = enabled && !selected,
                role = Role.Tab,
                onClick = onClick,
            )
            .semantics { this.contentDescription = contentDescription }
            .testTag(testTag)
            .padding(horizontal = if (compact) 6.dp else 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label.uppercase(Locale.ROOT),
            color = if (selected) Color(0xFF101216) else if (enabled) Color(0xFFD9D7D1) else OcTextSecondary,
            fontFamily = OcFontDisplay,
            fontSize = if (compact) 9.5.sp else 10.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.5.sp,
            maxLines = 1,
        )
    }
}

// ----- Bottom controls --------------------------------------------------------------------------

@Composable
private fun RecordingChip(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    Surface(
        modifier = modifier.testTag("recording_chip"),
        shape = RoundedCornerShape(7.dp),
        color = Color(0xDB08090C),
        border = BorderStroke(1.dp, Color(0x73FF5D5D)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(OcRecording),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = context.getString(R.string.ocui_modern_recording),
                color = Color(0xFFFFE9E9),
                fontFamily = OcFontMono,
                fontSize = 10.sp,
                letterSpacing = 0.4.sp,
            )
        }
    }
}

@Composable
private fun PhotoDeckRow(
    state: CameraScreenState,
    onSelectLens: (String) -> Unit,
    onEditLenses: () -> Unit,
) {
    val context = LocalContext.current
    val showRearLenses = state.selectedLensId != null && state.quickLenses.isNotEmpty()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 10.dp, end = 10.dp, top = 1.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 1fr auto 1fr grid: the lens group stays centred, Edit stays right.
        Spacer(Modifier.weight(1f))
        if (showRearLenses) {
            QuickLensPill(
                lenses = state.quickLenses,
                selectedId = state.selectedLensId,
                onSelect = onSelectLens,
            )
        } else {
            Surface(
                shape = RoundedCornerShape(9.dp),
                color = Color(0xB80D0F14),
                border = BorderStroke(1.dp, Color(0x38F4F2EC)),
            ) {
                Text(
                    text = context.getString(R.string.ocui_camera_front),
                    color = Color(0xFFEAE7DF),
                    fontFamily = OcFontDisplay,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.3.sp,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 7.dp),
                )
            }
        }
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterEnd,
        ) {
            if (showRearLenses) {
                Row(
                    modifier = Modifier
                        .height(32.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(Color(0x940D0F14))
                        .border(1.dp, Color(0x2EF4F2EC), RoundedCornerShape(7.dp))
                        .clickable(role = Role.Button, onClick = onEditLenses)
                        .semantics { contentDescription = context.getString(R.string.ocui_lens_edit) }
                        .testTag("quick_lens_edit")
                        .padding(horizontal = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_oc_lens),
                        contentDescription = null,
                        tint = Color(0xFFF4F2EC),
                        modifier = Modifier.size(13.dp),
                    )
                    Spacer(Modifier.width(2.dp))
                    Text(
                        text = context.getString(R.string.ocui_lens_edit),
                        color = Color(0xFFF4F2EC),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun VideoSummary(
    state: CameraScreenState,
    onOpenMore: () -> Unit,
) {
    val context = LocalContext.current
    val quality = state.videoResolutionEntries.getOrNull(state.videoResolutionIndex)
        ?: context.getString(R.string.video_quality)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 10.dp, end = 10.dp, top = 2.dp, bottom = 1.dp),
        verticalArrangement = Arrangement.spacedBy(1.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(role = Role.Button, onClick = onOpenMore)
                    .testTag("video_summary_quality")
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = quality,
                    color = OcTextPrimary,
                    fontFamily = OcFontDisplay,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = LocalTextStyle.current.copy(shadow = CameraTextShadow),
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.width(4.dp))
                Icon(
                    painter = painterResource(R.drawable.ic_oc_chevron_down),
                    contentDescription = null,
                    tint = OcTextSecondary,
                    modifier = Modifier.size(13.dp),
                )
            }
            if (state.videoRecordAudio) {
                Row(
                    modifier = Modifier.height(16.dp),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    for (barHeight in listOf(7, 14, 18, 10, 5)) {
                        Box(
                            modifier = Modifier
                                .width(4.dp)
                                .height(barHeight.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(OcReady),
                        )
                    }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = context.getString(
                    R.string.ocui_camera_depth_separator,
                    state.videoStabilizationLabel,
                    state.videoOutputFormatLabel,
                ),
                color = Color(0xFFEAE7DF),
                fontFamily = OcFontMono,
                fontSize = 8.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = LocalTextStyle.current.copy(shadow = CameraTextShadow),
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            val maxDuration = if (state.videoMaxDurationLabel == "unlimited") {
                context.getString(R.string.ocui_camera_fps_unlimited)
            } else {
                state.videoMaxDurationLabel
            }
            Text(
                text = context.getString(R.string.ocui_camera_max_prefix, maxDuration),
                color = Color(0xFFEAE7DF),
                fontFamily = OcFontMono,
                fontSize = 8.5.sp,
                maxLines = 1,
                style = LocalTextStyle.current.copy(shadow = CameraTextShadow),
            )
        }
    }
}

@Composable
private fun FinderReadout(
    state: CameraScreenState,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val text = if (!state.isVideo) {
        val mode = state.photoModes.firstOrNull { it.selected }?.shortLabel
            ?: state.photoModes.firstOrNull()?.shortLabel
        listOfNotNull(
            mode,
            state.resolutionEntries.getOrNull(state.resolutionIndex),
            formatLabel(state.effectiveFormat),
        ).joinToString("  ·  ")
    } else {
        listOfNotNull(
            state.videoResolutionEntries.getOrNull(state.videoResolutionIndex),
            state.videoStabilizationLabel,
        ).joinToString("  ·  ")
    }
    if (text.isBlank()) return
    Box(
        modifier = modifier
            .widthIn(max = 230.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(Color(0xB808090C))
            .testTag("finder_readout")
            .padding(horizontal = 7.dp, vertical = 4.dp),
    ) {
        Text(
            text = text,
            color = Color(0xFFF4F2EC),
            fontFamily = OcFontDisplay,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.2.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun BottomActionRow(
    state: CameraScreenState,
    galleryImage: ImageBitmap?,
    onGallery: () -> Unit,
    onShutter: () -> Unit,
    onSwitchCamera: () -> Unit,
    onGalleryPositioned: (Float, Float, Float) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 18.dp, end = 18.dp, top = 2.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            GalleryButton(
                galleryImage = galleryImage,
                onGallery = onGallery,
                onGalleryPositioned = onGalleryPositioned,
            )
        }

        ShutterButton(state = state, onClick = onShutter)

        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
            if (state.canSwitchCamera) {
                SwitchCameraButton(onSwitchCamera = onSwitchCamera)
            }
        }
    }
}

@Composable
private fun GalleryButton(
    galleryImage: ImageBitmap?,
    onGallery: () -> Unit,
    onGalleryPositioned: (Float, Float, Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val galleryShape = RoundedCornerShape(11.dp)
    Box(
        modifier = modifier
            .size(42.dp)
            .clip(galleryShape)
            .background(Color(0xBD0D0F14))
            .border(1.dp, Color(0x42F4F2EC), galleryShape)
            .clickable(role = Role.Button, onClick = onGallery)
            .semantics {
                contentDescription = context.getString(R.string.ocui_modern_gallery_cd)
            }
            .onGloballyPositioned { coordinates ->
                val bounds = coordinates.boundsInWindow()
                onGalleryPositioned(bounds.center.x, bounds.center.y, bounds.width)
            }
            .testTag("gallery"),
        contentAlignment = Alignment.Center,
    ) {
        if (galleryImage != null) {
            Image(
                bitmap = galleryImage,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(galleryShape),
            )
        } else {
            Icon(
                painter = painterResource(R.drawable.baseline_photo_library_white_48),
                contentDescription = null,
                tint = Color(0xFFF4F2EC),
                modifier = Modifier.size(19.dp),
            )
        }
    }
}

@Composable
private fun SwitchCameraButton(
    onSwitchCamera: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    Box(
        modifier = modifier
            .size(42.dp)
            .clip(CircleShape)
            .background(Color(0xBD0D0F14))
            .border(1.dp, Color(0x42F4F2EC), CircleShape)
            .clickable(role = Role.Button, onClick = onSwitchCamera)
            .semantics {
                contentDescription = context.getString(R.string.ocui_modern_switch_camera_cd)
            }
            .testTag("switch_camera"),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(R.drawable.switch_camera),
            contentDescription = null,
            tint = Color(0xFFF4F2EC),
            modifier = Modifier.size(19.dp),
        )
    }
}

@Composable
private fun ShutterButton(
    state: CameraScreenState,
    onClick: () -> Unit,
    sizeDp: Int = 56,
) {
    val context = LocalContext.current
    val recording = state.isVideoRecording
    val cd = when {
        recording -> context.getString(R.string.ocui_modern_stop_recording_cd)
        state.isVideo -> context.getString(R.string.ocui_modern_record_cd)
        else -> context.getString(R.string.ocui_modern_take_photo_cd)
    }
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .clickable(enabled = state.ready, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = cd }
            .testTag("shutter"),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeWidth = 3.dp.toPx()
            val ringRadius = (size.minDimension - strokeWidth) / 2f
            drawCircle(
                color = if (recording) OcRecording else OcTextPrimary,
                radius = ringRadius,
                style = Stroke(width = strokeWidth),
            )
            if (recording) {
                val side = (sizeDp * 0.464f).dp.toPx()
                drawRoundRect(
                    color = OcRecording,
                    topLeft = Offset(center.x - side / 2f, center.y - side / 2f),
                    size = Size(side, side),
                    cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx()),
                )
            } else {
                drawCircle(
                    color = (if (state.isVideo) OcRecording else OcShutter)
                        .copy(alpha = if (state.ready) 1f else 0.45f),
                    radius = (sizeDp * 0.375f).dp.toPx(),
                )
            }
        }
    }
}

// ----- Pills ------------------------------------------------------------------------------------

@Composable
private fun QuickLensPill(
    lenses: List<QuickLens>,
    selectedId: String?,
    onSelect: (String) -> Unit,
) {
    val context = LocalContext.current
    Surface(
        shape = RoundedCornerShape(9.dp),
        color = Color(0xB80D0F14),
        border = BorderStroke(1.dp, Color(0x38F4F2EC)),
        modifier = Modifier.testTag("quick_lens_pill"),
    ) {
        Row(
            modifier = Modifier.padding(2.dp),
            horizontalArrangement = Arrangement.spacedBy(1.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            for (lens in lenses) {
                val selected = lens.physicalId == selectedId
                Box(
                    modifier = Modifier
                        .height(30.dp)
                        .widthIn(min = 38.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (selected) OcAccent else Color.Transparent)
                        .clickable(role = Role.Button) { onSelect(lens.physicalId) }
                        .semantics {
                            contentDescription = context.getString(R.string.ocui_lens_select_cd, lens.label)
                        }
                        .padding(horizontal = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = lens.label,
                        color = if (selected) OcOnAccent else Color(0xFFF4F2EC),
                        fontFamily = OcFontDisplay,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun FormatSheet(
    effective: CaptureFormat,
    rawAvailable: Boolean,
    onSelect: (CaptureFormat) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    SheetPanel(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 18.dp, end = 12.dp, bottom = 24.dp)
                .testTag("format_sheet"),
        ) {
            SheetHandle()
            Box(modifier = Modifier.padding(horizontal = 0.dp)) {
                SheetHeader(
                    title = context.getString(R.string.ocui_format_dialog_title),
                    onDone = onDismiss,
                )
            }
            Text(
                text = context.getString(R.string.ocui_format_sheet_subtitle, formatLabel(effective)),
                color = OcTextSecondary,
                fontSize = 12.5.sp,
                lineHeight = 18.sp,
                modifier = Modifier.padding(end = 6.dp, top = 4.dp, bottom = 14.dp),
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for (format in CaptureFormat.values()) {
                    val selected = format == effective
                    val enabled = !format.savesRaw || rawAvailable
                    val label = formatLabel(format)
                    val description = when (format) {
                        CaptureFormat.JPG -> context.getString(R.string.ocui_format_jpg_desc)
                        CaptureFormat.RAW -> context.getString(R.string.ocui_format_raw_desc)
                        CaptureFormat.JPG_RAW -> context.getString(R.string.ocui_format_jpg_raw_desc)
                    }
                    val shape = RoundedCornerShape(12.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 62.dp)
                            .clip(shape)
                            .background(if (selected) OcAccentSoft else OcCardDeep)
                            .border(1.dp, if (selected) Color(0x8CFFB547) else OcLine, shape)
                            .clickable(enabled = enabled, role = Role.RadioButton) { onSelect(format) }
                            .semantics {
                                contentDescription = "$label. $description"
                                this.selected = selected
                            }
                            .alpha(if (enabled) 1f else 0.42f)
                            .testTag("format_option_${format.name}")
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(if (selected) OcAccent else Color.Transparent)
                                .border(1.5.dp, if (selected) OcAccent else OcLineStrong, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (selected) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_oc_check),
                                    contentDescription = null,
                                    tint = OcOnAccent,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                        Spacer(Modifier.width(11.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (format == CaptureFormat.JPG_RAW) "JPG + RAW" else label,
                                color = OcTextPrimary,
                                fontFamily = OcFontDisplay,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                lineHeight = 19.sp,
                            )
                            Text(
                                text = description,
                                color = OcTextSecondary,
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                                modifier = Modifier.padding(top = 3.dp),
                            )
                        }
                    }
                }
            }
            if (!rawAvailable) {
                Text(
                    text = context.getString(R.string.ocui_format_raw_unavailable),
                    color = OcWarning,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 14.dp, end = 6.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_oc_info),
                    contentDescription = null,
                    tint = OcAccent,
                    modifier = Modifier.padding(top = 2.dp).size(15.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = context.getString(R.string.ocui_format_sheet_note),
                    color = OcTextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                )
            }
        }
    }
}

@Composable
private fun MoreSheet(
    state: CameraScreenState,
    targetTag: String?,
    onPhotoMode: (String) -> Unit,
    onStepResolution: (Int) -> Unit,
    onSelectResolution: (Int) -> Unit,
    onStepVideoResolution: (Int) -> Unit,
    onSelectVideoResolution: (Int) -> Unit,
    onStepWhiteBalance: (Int) -> Unit,
    onSelectWhiteBalance: (Int) -> Unit,
    onStepTimer: (Int) -> Unit,
    onSelectTimer: (Int) -> Unit,
    onStepRepeat: (Int) -> Unit,
    onSelectRepeat: (Int) -> Unit,
    onStepFocus: (Int) -> Unit,
    onSelectFocus: (Int) -> Unit,
    onStepNrMode: (Int) -> Unit,
    onSelectNrMode: (Int) -> Unit,
    onStepGrid: (Int) -> Unit,
    onSelectGrid: (Int) -> Unit,
    onToggleAutoStabilise: () -> Unit,
    onAllSettings: () -> Unit,
    onShowPhotoModeHelp: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val targetRequester = remember { BringIntoViewRequester() }
    LaunchedEffect(targetTag) {
        if (targetTag != null) {
            delay(180)
            targetRequester.bringIntoView()
        }
    }
    fun targetModifier(tag: String): Modifier =
        if (targetTag == tag) Modifier.bringIntoViewRequester(targetRequester) else Modifier
    var picker by remember { mutableStateOf<StepperPickerRequest?>(null) }
    fun openPicker(
        tag: String,
        title: String,
        entries: List<String>,
        selectedIndex: Int,
        onSelect: (Int) -> Unit,
    ) {
        if (entries.isEmpty()) return
        val clamped = selectedIndex.coerceIn(0, entries.lastIndex)
        picker = StepperPickerRequest(
            tag = tag,
            title = title,
            entries = entries,
            selectedIndex = clamped,
            onSelectIndex = onSelect,
        )
    }
    SheetPanel(onDismiss = onDismiss, color = OcSurface) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(start = 18.dp, end = 18.dp, bottom = 22.dp)
                .testTag("more_sheet"),
        ) {
            SheetHandle()
            SheetHeader(
                title = context.getString(R.string.ocui_more_title),
                onDone = onDismiss,
            )
            Text(
                text = context.getString(R.string.ocui_more_subtitle),
                color = OcTextSecondary,
                fontSize = 12.5.sp,
                lineHeight = 18.sp,
                modifier = Modifier.padding(top = 4.dp, end = 44.dp),
            )

            if (!state.isVideo && state.photoModes.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = context.getString(R.string.ocui_more_photo_mode).uppercase(Locale.ROOT),
                        color = OcTextFaint,
                        fontFamily = OcFontDisplay,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.3.sp,
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(role = Role.Button, onClick = onShowPhotoModeHelp)
                            .semantics {
                                contentDescription = context.getString(R.string.ocui_more_photo_mode_help_cd)
                            }
                            .testTag("photo_mode_help"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_oc_help),
                            contentDescription = null,
                            tint = OcAccent,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
                for (row in state.photoModes.chunked(2)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 7.dp),
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        for (option in row) {
                            val selected = option.selected
                            val shortKey = option.prefValue.removePrefix("preference_photo_mode_")
                            val highlighted = targetTag == "photo_mode_$shortKey"
                            val shape = RoundedCornerShape(10.dp)
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 46.dp)
                                    .then(
                                        if (highlighted) {
                                            Modifier.bringIntoViewRequester(targetRequester)
                                        } else {
                                            Modifier
                                        },
                                    )
                                    .clip(shape)
                                    .background(if (selected) OcAccentSoft else OcCardDeep)
                                    .border(
                                        1.dp,
                                        if (highlighted) OcAccent else if (selected) Color(0x94FFB547) else OcLine,
                                        shape,
                                    )
                                    .clickable(enabled = !selected, role = Role.RadioButton) {
                                        onPhotoMode(option.prefValue)
                                    }
                                    .semantics {
                                        contentDescription = "${option.label}: ${option.description}"
                                        this.selected = selected
                                    }
                                    .testTag("photo_mode_$shortKey")
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(17.dp)
                                        .clip(CircleShape)
                                        .background(if (selected) OcAccent else Color.Transparent)
                                        .border(1.5.dp, if (selected) OcAccent else OcLineStrong, CircleShape),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (selected) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_oc_check),
                                            contentDescription = null,
                                            tint = OcOnAccent,
                                            modifier = Modifier.size(11.dp),
                                        )
                                    }
                                }
                                Spacer(Modifier.width(7.dp))
                                Text(
                                    text = option.shortLabel,
                                    color = if (selected) OcAccent else Color(0xFFD8D6D0),
                                    fontFamily = OcFontDisplay,
                                    fontSize = 12.5.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    lineHeight = 16.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (row.size == 1) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }

            MoreSectionLabel(
                if (state.isVideo) {
                    context.getString(R.string.ocui_more_section_video_capture)
                } else {
                    context.getString(R.string.ocui_more_section_photo_capture)
                },
            )
            MoreCard {
                var hasRow = false
                if (!state.isVideo && state.resolutionEntries.isNotEmpty()) {
                    val label = context.getString(R.string.ocui_more_resolution)
                    MoreStepperRow(
                        label = label,
                        helper = context.getString(R.string.ocui_more_helper_resolution),
                        value = state.resolutionEntries.getOrNull(state.resolutionIndex).orEmpty(),
                        canPrev = state.resolutionIndex > 0,
                        canNext = state.resolutionIndex < state.resolutionEntries.lastIndex,
                        onPrev = { onStepResolution(-1) },
                        onNext = { onStepResolution(1) },
                        onValueClick = {
                            openPicker(
                                "resolution", label, state.resolutionEntries, state.resolutionIndex, onSelectResolution,
                            )
                        },
                        tag = "resolution",
                        modifier = Modifier.then(targetModifier("resolution")),
                        highlighted = targetTag == "resolution",
                    )
                    hasRow = true
                }
                if (state.isVideo && state.videoResolutionEntries.isNotEmpty()) {
                    if (hasRow) MoreRowDivider()
                    val label = context.getString(R.string.video_quality)
                    MoreStepperRow(
                        label = label,
                        helper = context.getString(R.string.ocui_more_helper_video_quality),
                        value = state.videoResolutionEntries.getOrNull(state.videoResolutionIndex).orEmpty(),
                        canPrev = state.videoResolutionIndex > 0,
                        canNext = state.videoResolutionIndex < state.videoResolutionEntries.lastIndex,
                        onPrev = { onStepVideoResolution(-1) },
                        onNext = { onStepVideoResolution(1) },
                        onValueClick = {
                            openPicker(
                                "video_resolution", label, state.videoResolutionEntries,
                                state.videoResolutionIndex, onSelectVideoResolution,
                            )
                        },
                        tag = "video_resolution",
                        modifier = Modifier.then(targetModifier("video_resolution")),
                        highlighted = targetTag == "video_resolution",
                    )
                    hasRow = true
                }
                if (state.whiteBalanceEntries.isNotEmpty()) {
                    if (hasRow) MoreRowDivider()
                    val label = context.getString(R.string.white_balance)
                    MoreStepperRow(
                        label = label,
                        helper = context.getString(R.string.ocui_more_helper_white_balance),
                        value = state.whiteBalanceEntries.getOrNull(state.whiteBalanceIndex).orEmpty(),
                        canPrev = state.whiteBalanceIndex > 0,
                        canNext = state.whiteBalanceIndex < state.whiteBalanceEntries.lastIndex,
                        onPrev = { onStepWhiteBalance(-1) },
                        onNext = { onStepWhiteBalance(1) },
                        onValueClick = {
                            openPicker(
                                "white_balance", label, state.whiteBalanceEntries,
                                state.whiteBalanceIndex, onSelectWhiteBalance,
                            )
                        },
                        tag = "white_balance",
                        modifier = Modifier.then(targetModifier("white_balance")),
                        highlighted = targetTag == "white_balance",
                    )
                    hasRow = true
                }
                if (state.nrModeEntries.isNotEmpty()) {
                    if (hasRow) MoreRowDivider()
                    val label = context.getString(R.string.preference_nr_mode)
                    MoreStepperRow(
                        label = label,
                        helper = context.getString(R.string.ocui_more_helper_nr_mode),
                        value = state.nrModeEntries.getOrNull(state.nrModeIndex).orEmpty(),
                        canPrev = state.nrModeIndex > 0,
                        canNext = state.nrModeIndex < state.nrModeEntries.lastIndex,
                        onPrev = { onStepNrMode(-1) },
                        onNext = { onStepNrMode(1) },
                        onValueClick = {
                            openPicker(
                                "nr_mode", label, state.nrModeEntries, state.nrModeIndex, onSelectNrMode,
                            )
                        },
                        tag = "nr_mode",
                        modifier = Modifier.then(targetModifier("nr_mode")),
                        highlighted = targetTag == "nr_mode",
                    )
                    hasRow = true
                }
                if (hasRow) MoreRowDivider()
                val timerLabel = context.getString(R.string.preference_timer)
                MoreStepperRow(
                    label = timerLabel,
                    helper = context.getString(R.string.ocui_more_helper_timer),
                    value = state.timerEntries.getOrNull(state.timerIndex).orEmpty(),
                    canPrev = state.timerIndex > 0,
                    canNext = state.timerIndex < state.timerEntries.lastIndex,
                    onPrev = { onStepTimer(-1) },
                    onNext = { onStepTimer(1) },
                    onValueClick = {
                        openPicker("timer", timerLabel, state.timerEntries, state.timerIndex, onSelectTimer)
                    },
                    tag = "timer",
                    modifier = Modifier.then(targetModifier("timer")),
                    highlighted = targetTag == "timer",
                )
                hasRow = true
                if (state.focusEntries.isNotEmpty()) {
                    if (hasRow) MoreRowDivider()
                    val label = context.getString(R.string.focus_mode)
                    MoreStepperRow(
                        label = label,
                        helper = context.getString(R.string.ocui_more_helper_focus),
                        value = state.focusEntries.getOrNull(state.focusIndex).orEmpty(),
                        canPrev = state.focusIndex > 0,
                        canNext = state.focusIndex < state.focusEntries.lastIndex,
                        onPrev = { onStepFocus(-1) },
                        onNext = { onStepFocus(1) },
                        onValueClick = {
                            openPicker("focus", label, state.focusEntries, state.focusIndex, onSelectFocus)
                        },
                        tag = "focus",
                        modifier = Modifier.then(targetModifier("focus")),
                        highlighted = targetTag == "focus",
                    )
                    hasRow = true
                }
                if (!state.isVideo && state.repeatEntries.isNotEmpty()) {
                    if (hasRow) MoreRowDivider()
                    val label = context.getString(R.string.preference_burst_mode)
                    MoreStepperRow(
                        label = label,
                        helper = context.getString(R.string.ocui_more_helper_repeat),
                        value = state.repeatEntries.getOrNull(state.repeatIndex).orEmpty(),
                        canPrev = state.repeatIndex > 0,
                        canNext = state.repeatIndex < state.repeatEntries.lastIndex,
                        onPrev = { onStepRepeat(-1) },
                        onNext = { onStepRepeat(1) },
                        onValueClick = {
                            openPicker("repeat", label, state.repeatEntries, state.repeatIndex, onSelectRepeat)
                        },
                        tag = "repeat",
                        modifier = Modifier.then(targetModifier("repeat")),
                        highlighted = targetTag == "repeat",
                    )
                }
            }

            MoreSectionLabel(context.getString(R.string.ocui_more_section_guides))
            MoreCard {
                val gridLabel = context.getString(R.string.grid)
                MoreStepperRow(
                    label = gridLabel,
                    helper = context.getString(R.string.ocui_more_helper_grid),
                    value = state.gridEntries.getOrNull(state.gridIndex).orEmpty(),
                    canPrev = state.gridIndex > 0,
                    canNext = state.gridIndex < state.gridEntries.lastIndex,
                    onPrev = { onStepGrid(-1) },
                    onNext = { onStepGrid(1) },
                    onValueClick = {
                        openPicker("grid", gridLabel, state.gridEntries, state.gridIndex, onSelectGrid)
                    },
                    tag = "grid",
                    modifier = Modifier.then(targetModifier("grid")),
                    highlighted = targetTag == "grid",
                )
                if (state.supportsAutoStabilise) {
                    MoreRowDivider()
                    MoreSwitchRow(
                        label = context.getString(R.string.preference_auto_stabilise),
                        helper = context.getString(R.string.ocui_more_helper_auto_level),
                        checked = state.autoStabilise,
                        highlighted = targetTag == "more_auto_level",
                        onToggle = onToggleAutoStabilise,
                        tag = "more_auto_level",
                        modifier = Modifier.then(targetModifier("more_auto_level")),
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 18.dp)
                    .heightIn(min = 54.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(OcAccentSoft)
                    .border(1.dp, Color(0x5CFFB547), RoundedCornerShape(12.dp))
                    .clickable(role = Role.Button, onClick = onAllSettings)
                    .testTag("more_all_settings")
                    .padding(start = 14.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painter = painterResource(R.drawable.settings),
                    contentDescription = null,
                    tint = OcAccent,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(9.dp))
                Text(
                    text = context.getString(R.string.ocui_more_all_settings),
                    color = OcAccent,
                    fontFamily = OcFontDisplay,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    painter = painterResource(R.drawable.ic_oc_chevron_right),
                    contentDescription = null,
                    tint = OcAccent,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
    picker?.let { request ->
        StepperValuePickerDialog(request = request, onDismiss = { picker = null })
    }
}

@Composable
private fun MoreSectionLabel(title: String) {
    Text(
        text = title,
        color = OcTextFaint,
        fontFamily = OcFontDisplay,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.3.sp,
        modifier = Modifier.padding(top = 18.dp, start = 2.dp, end = 2.dp, bottom = 8.dp),
    )
}

@Composable
private fun MoreCard(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(OcCardDeep)
            .border(1.dp, OcLine, RoundedCornerShape(12.dp)),
        content = { content() },
    )
}

@Composable
private fun MoreRowDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(OcLine),
    )
}

@Composable
private fun MoreStepperRow(
    label: String,
    value: String,
    canPrev: Boolean,
    canNext: Boolean,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onValueClick: (() -> Unit)? = null,
    tag: String,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    helper: String? = null,
) {
    val context = LocalContext.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .background(if (highlighted) OcAccentSoft else Color.Transparent)
            .padding(start = 13.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(
                text = label,
                color = OcTextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                lineHeight = 19.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (helper != null) {
                Text(
                    text = helper,
                    color = OcTextSecondary,
                    fontSize = 11.5.sp,
                    lineHeight = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        Row(
            modifier = Modifier
                .height(44.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(OcCardDeep)
                .border(1.dp, OcLine, RoundedCornerShape(10.dp)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StepperButton(
                symbol = "-",
                contentDescription = context.getString(R.string.ocui_more_prev, label),
                enabled = canPrev,
                onClick = onPrev,
                testTag = "${tag}_prev",
            )
            Box(Modifier.width(1.dp).height(44.dp).background(OcLine))
            Box(
                modifier = Modifier
                    .widthIn(min = 58.dp, max = 96.dp)
                    .height(44.dp)
                    .clickable(enabled = onValueClick != null, role = Role.Button) {
                        onValueClick?.invoke()
                    }
                    .semantics(mergeDescendants = true) { }
                    .testTag("${tag}_value")
                    .padding(horizontal = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = value,
                    color = OcTextPrimary,
                    fontFamily = OcFontDisplay,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(Modifier.width(1.dp).height(44.dp).background(OcLine))
            StepperButton(
                symbol = "+",
                contentDescription = context.getString(R.string.ocui_more_next, label),
                enabled = canNext,
                onClick = onNext,
                testTag = "${tag}_next",
            )
        }
    }
}

@Composable
private fun StepperButton(
    symbol: String,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
    testTag: String,
) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { this.contentDescription = contentDescription }
            .alpha(if (enabled) 1f else 0.42f)
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(if (symbol == "+") R.drawable.ic_oc_add else R.drawable.ic_oc_remove),
            contentDescription = null,
            tint = if (enabled) OcTextPrimary else Color(0xFF555B67),
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
private fun MoreSwitchRow(
    label: String,
    helper: String?,
    checked: Boolean,
    highlighted: Boolean,
    onToggle: () -> Unit,
    tag: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .background(if (highlighted) OcAccentSoft else Color.Transparent)
            .clickable(role = Role.Checkbox, onClick = onToggle)
            .semantics { selected = checked }
            .testTag(tag)
            .padding(start = 13.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(
                text = label,
                color = OcTextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                lineHeight = 19.sp,
            )
            if (helper != null) {
                Text(
                    text = helper,
                    color = OcTextSecondary,
                    fontSize = 11.5.sp,
                    lineHeight = 15.sp,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        OcSwitch(checked = checked)
    }
}

@Composable
private fun OcSwitch(checked: Boolean) {
    Box(
        modifier = Modifier
            .width(48.dp)
            .height(28.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (checked) OcAccent else OcSwitchTrack)
            .border(1.dp, if (checked) OcAccent else OcLineStrong, RoundedCornerShape(14.dp)),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .padding(start = if (checked) 25.dp else 3.dp)
                .size(20.dp)
                .clip(CircleShape)
                .background(if (checked) OcOnAccent else Color(0xFFA9ADB7)),
        )
    }
}

@Composable
private fun PausedPreviewOverlay(
    state: CameraScreenState,
    onTrash: () -> Unit,
    onShare: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xC7050609))
            .navigationBarsPadding()
            .padding(horizontal = 18.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Spacer(Modifier.height(1.dp))
        Column(
            modifier = Modifier.weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(OcAccentSoft)
                    .border(1.dp, Color(0x66FFB547), RoundedCornerShape(20.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_oc_check),
                    contentDescription = null,
                    tint = OcAccent,
                    modifier = Modifier.size(28.dp),
                )
            }
            Spacer(Modifier.height(16.dp))
            Text(
                text = context.getString(R.string.ocui_pause_hint),
                color = OcTextPrimary,
                fontFamily = OcFontDisplay,
                fontSize = 22.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.33).sp,
                lineHeight = 26.sp,
            )
            if (!state.pauseActionsVisible) {
                Text(
                    text = context.getString(R.string.ocui_modern_saving),
                    color = OcTextSecondary,
                    fontFamily = OcFontMono,
                    fontSize = 10.5.sp,
                    letterSpacing = 0.4.sp,
                    modifier = Modifier.padding(top = 8.dp).testTag("pause_saving"),
                )
            }
            Box(
                modifier = Modifier
                    .padding(top = 14.dp)
                    .width(168.dp)
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color(0x24F4F2EC)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(if (state.pauseActionsVisible) 1f else 0.62f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(2.dp))
                        .background(OcAccent),
                )
            }
            Text(
                text = context.getString(R.string.ocui_pause_resume_hint),
                color = OcTextFaint,
                fontSize = 11.5.sp,
                modifier = Modifier.padding(top = 10.dp),
            )
        }
        if (state.pauseActionsVisible) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("pause_actions"),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .widthIn(min = 124.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(OcRecordingSoft)
                        .border(1.dp, Color(0x6BFF5D5D), RoundedCornerShape(12.dp))
                        .clickable(role = Role.Button, onClick = onTrash)
                        .semantics { contentDescription = context.getString(R.string.trash) }
                        .testTag("pause_trash")
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.baseline_delete_white_48),
                        contentDescription = null,
                        tint = OcRecording,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(7.dp))
                    Text(
                        text = context.getString(R.string.trash),
                        color = OcRecording,
                        fontFamily = OcFontDisplay,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Spacer(Modifier.width(10.dp))
                Row(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .widthIn(min = 124.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(OcSurface)
                        .border(1.dp, OcLineStrong, RoundedCornerShape(12.dp))
                        .clickable(role = Role.Button, onClick = onShare)
                        .semantics { contentDescription = context.getString(R.string.share) }
                        .testTag("pause_share")
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.share),
                        contentDescription = null,
                        tint = OcTextPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(7.dp))
                    Text(
                        text = context.getString(R.string.share),
                        color = OcTextPrimary,
                        fontFamily = OcFontDisplay,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        } else {
            Spacer(Modifier.height(1.dp))
        }
    }
}

@Composable
private fun ExposureSlidersPanel(
    snapshot: ExposureUiSnapshot,
    onToggleShutterAuto: () -> Unit,
    onToggleIsoAuto: () -> Unit,
    onSelectShutter: (Long) -> Unit,
    onSelectIso: (Int) -> Unit,
) {
    val context = LocalContext.current
    val warning = snapshot.statusColor == OcWarning.toArgb()
    val program = when {
        snapshot.autoShutter && snapshot.autoIso -> "PROGRAM"
        !snapshot.autoShutter && snapshot.autoIso -> "SHUTTER PRIORITY"
        snapshot.autoShutter && !snapshot.autoIso -> "ISO PRIORITY"
        else -> "MANUAL"
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 10.dp, end = 10.dp, top = 0.dp, bottom = 3.dp)
            .testTag("exposure_panel"),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "EXPOSURE",
                color = Color(0xDBF4F2EC),
                fontFamily = OcFontDisplay,
                fontSize = 8.5.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.85.sp,
                style = LocalTextStyle.current.copy(shadow = CameraTextShadow),
            )
            Text(
                text = program,
                color = OcCyan,
                fontFamily = OcFontMono,
                fontSize = 8.sp,
                letterSpacing = 0.64.sp,
                style = LocalTextStyle.current.copy(shadow = CameraTextShadow),
            )
        }
        ExposureSliderRow(
            name = "SHUTTER",
            value = if (snapshot.autoShutter) {
                context.getString(R.string.ocui_exposure_shutter_auto_value)
            } else {
                snapshot.shutterValueLabel
            },
            auto = snapshot.autoShutter,
            index = snapshot.shutterIndex,
            count = snapshot.shutterOptions.size,
            sliderDescription = context.getString(R.string.ocui_exposure_shutter_section),
            autoDescription = context.getString(R.string.ocui_exposure_auto_shutter_cd),
            onToggleAuto = onToggleShutterAuto,
            onIndexSelected = { idx ->
                snapshot.shutterOptions.getOrNull(idx)?.let { option -> onSelectShutter(option.nanoseconds) }
            },
            autoTag = "shutter_auto",
            sliderTag = "shutter_slider",
        )
        ExposureSliderRow(
            name = "ISO",
            value = if (snapshot.autoIso) {
                context.getString(R.string.ocui_exposure_iso_auto_value)
            } else {
                snapshot.isoValueLabel
            },
            auto = snapshot.autoIso,
            index = snapshot.isoIndex,
            count = snapshot.isoOptions.size,
            sliderDescription = context.getString(R.string.ocui_exposure_iso_section),
            autoDescription = context.getString(R.string.ocui_exposure_auto_iso_cd),
            onToggleAuto = onToggleIsoAuto,
            onIndexSelected = { idx ->
                snapshot.isoOptions.getOrNull(idx)?.let { option -> onSelectIso(option.value) }
            },
            autoTag = "iso_auto",
            sliderTag = "iso_slider",
        )
        if (warning && snapshot.panelStatus.isNotEmpty()) {
            Row(
                modifier = Modifier.padding(bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_oc_info),
                    contentDescription = null,
                    tint = Color(snapshot.statusColor),
                    modifier = Modifier.size(11.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = snapshot.panelStatus,
                    color = Color(snapshot.statusColor),
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Medium,
                    lineHeight = 12.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = LocalTextStyle.current.copy(shadow = CameraTextShadow),
                )
            }
        }
    }
}

@Composable
private fun ExposureSliderRow(
    name: String,
    value: String,
    auto: Boolean,
    index: Int,
    count: Int,
    sliderDescription: String,
    autoDescription: String,
    onToggleAuto: () -> Unit,
    onIndexSelected: (Int) -> Unit,
    autoTag: String,
    sliderTag: String,
) {
    val context = LocalContext.current
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 32.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = name,
            color = Color(0xFFEAE7DF),
            fontFamily = OcFontDisplay,
            fontSize = 8.5.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.5.sp,
            maxLines = 1,
            style = LocalTextStyle.current.copy(shadow = CameraTextShadow),
            modifier = Modifier.width(44.dp),
        )
        Text(
            text = value,
            color = if (auto) OcTextPrimary else OcAccent,
            fontFamily = OcFontDisplay,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = LocalTextStyle.current.copy(shadow = CameraTextShadow),
            modifier = Modifier.width(48.dp),
        )
        SteppedSlider(
            index = index,
            count = count,
            dimmed = auto,
            contentDescription = sliderDescription,
            onIndexSelected = onIndexSelected,
            testTag = sliderTag,
            heightDp = 22,
            modifier = Modifier.weight(1f),
        )
        Box(
            modifier = Modifier
                .height(26.dp)
                .width(40.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(if (auto) OcCyan else Color(0xBD0D0F14))
                .border(1.dp, if (auto) Color.Transparent else Color(0x3DF4F2EC), RoundedCornerShape(6.dp))
                .clickable(role = Role.Button, onClick = onToggleAuto)
                .semantics { contentDescription = autoDescription }
                .testTag(autoTag),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = context.getString(R.string.ocui_exposure_auto_toggle),
                color = if (auto) OcOnCyan else Color(0xFFF4F2EC),
                fontFamily = OcFontDisplay,
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.6.sp,
                maxLines = 1,
            )
        }
    }
}

// ----- Sheets -----------------------------------------------------------------------------------

@Composable
private fun SheetPanel(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = OcSheetSurface,
    content: @Composable () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(OcScrim)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onDismiss,
                ),
        )
        Surface(
            modifier = modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent()
                        }
                    }
                },
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            color = color,
            border = BorderStroke(1.dp, OcLineStrong),
            content = content,
        )
    }
}

@Composable
private fun PhotoModeHelpSheet(
    photoModes: List<PhotoModeOption>,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    SheetPanel(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(start = 18.dp, end = 10.dp, bottom = 24.dp)
                .testTag("photo_mode_help_sheet"),
        ) {
            SheetHandle()
            SheetHeader(
                title = context.getString(R.string.ocui_photo_mode_help_title),
                onDone = onDismiss,
                doneTag = "photo_mode_help_done",
            )
            val activeMode = photoModes.firstOrNull { it.selected }?.label.orEmpty()
            Text(
                text = if (activeMode.isNotEmpty()) {
                    context.getString(R.string.ocui_photo_mode_help_subtitle_format, photoModes.size, activeMode)
                } else {
                    context.getString(R.string.ocui_photo_mode_help_subtitle)
                },
                color = OcTextSecondary,
                fontSize = 12.5.sp,
                lineHeight = 18.sp,
                modifier = Modifier.padding(top = 4.dp, bottom = 6.dp, end = 8.dp),
            )
            for ((index, option) in photoModes.withIndex()) {
                val shortKey = option.prefValue.removePrefix("preference_photo_mode_")
                if (index > 0) {
                    Box(Modifier.fillMaxWidth().padding(end = 8.dp).height(1.dp).background(OcLine))
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("photo_mode_help_row_$shortKey")
                        .padding(start = 4.dp, end = 8.dp, top = 13.dp, bottom = 13.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (option.selected) OcAccentSoft else OcCardDeep)
                            .border(
                                1.dp,
                                if (option.selected) Color(0x8CFFB547) else OcLine,
                                RoundedCornerShape(8.dp),
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = (index + 1).toString().padStart(2, '0'),
                            color = if (option.selected) OcAccent else OcTextFaint,
                            fontFamily = OcFontMono,
                            fontSize = 9.5.sp,
                        )
                    }
                    Spacer(Modifier.width(11.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = option.label,
                            color = if (option.selected) OcAccent else OcTextPrimary,
                            fontFamily = OcFontDisplay,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            lineHeight = 19.sp,
                        )
                        Text(
                            text = option.description,
                            color = OcTextSecondary,
                            fontSize = 12.5.sp,
                            lineHeight = 19.sp,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SheetHeader(
    title: String,
    onDone: () -> Unit,
    doneTag: String = "sheet_done",
) {
    val context = LocalContext.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            color = OcTextPrimary,
            fontFamily = OcFontDisplay,
            fontSize = 21.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.42).sp,
            lineHeight = 24.sp,
            modifier = Modifier.weight(1f),
        )
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable(role = Role.Button, onClick = onDone)
                .semantics { contentDescription = context.getString(R.string.ocui_modern_done) }
                .testTag(doneTag),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_oc_close),
                contentDescription = null,
                tint = OcTextSecondary,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun SheetHandle() {
    Box(
        modifier = Modifier
            .padding(top = 10.dp, bottom = 12.dp)
            .size(width = 38.dp, height = 4.dp)
            .clip(RoundedCornerShape(2.dp))
            .background(Color(0x3DF4F2EC)),
    )
}

@Composable
private fun SteppedSlider(
    index: Int,
    count: Int,
    dimmed: Boolean,
    contentDescription: String,
    onIndexSelected: (Int) -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
    heightDp: Int = 42,
) {
    if (count <= 1) return
    var thumb by remember { mutableFloatStateOf(index.toFloat()) }
    var dragging by remember { mutableStateOf(false) }
    var lastIndex by remember { mutableIntStateOf(index) }
    val currentOnSelected by rememberUpdatedState(onIndexSelected)

    LaunchedEffect(index) {
        if (!dragging && lastIndex != index) {
            thumb = index.toFloat()
            lastIndex = index
        }
    }
    val accentColor = if (dimmed) OcCyan else OcAccent
    Canvas(
        modifier = modifier
            .height(heightDp.dp)
            .pointerInput(count) {
                fun selectAt(x: Float) {
                    val pad = 7.dp.toPx()
                    val usable = (size.width - 2 * pad).coerceAtLeast(1f)
                    val fraction = ((x - pad) / usable).coerceIn(0f, 1f)
                    val idx = (fraction * (count - 1)).roundToInt().coerceIn(0, count - 1)
                    thumb = idx.toFloat()
                    if (idx != lastIndex) {
                        lastIndex = idx
                        currentOnSelected(idx)
                    }
                }
                awaitEachGesture {
                    val down = awaitFirstDown()
                    dragging = true
                    try {
                        selectAt(down.position.x)
                        drag(down.id) { change ->
                            selectAt(change.position.x)
                            change.consume()
                        }
                    } finally {
                        dragging = false
                    }
                }
            }
            .semantics { this.contentDescription = contentDescription }
            .testTag(testTag),
    ) {
        val trackHeight = 3.dp.toPx()
        val thumbRadius = 7.dp.toPx()
        val pad = 7.dp.toPx()
        val usable = (size.width - 2 * pad).coerceAtLeast(1f)
        val fraction = (thumb / (count - 1)).coerceIn(0f, 1f)
        val thumbX = pad + fraction * usable
        val cy = size.height / 2f
        drawRoundRect(
            color = Color(0x47F4F2EC),
            topLeft = Offset(pad, cy - trackHeight / 2f),
            size = Size(usable, trackHeight),
            cornerRadius = CornerRadius(trackHeight / 2f),
        )
        drawRoundRect(
            color = accentColor,
            topLeft = Offset(pad, cy - trackHeight / 2f),
            size = Size((thumbX - pad).coerceAtLeast(0f), trackHeight),
            cornerRadius = CornerRadius(trackHeight / 2f),
        )
        // One tick per selectable step under the mini track; quarter positions are taller.
        val lastIndex = (count - 1).coerceAtLeast(1)
        val tickWidth = 1.dp.toPx()
        val minorTop = cy + trackHeight / 2f + 1.5.dp.toPx()
        val minorBottom = minorTop + 2.dp.toPx()
        val majorBottom = minorBottom + 2.dp.toPx()
        for (i in 0 until count) {
            val x = pad + (i / lastIndex.toFloat()) * usable
            val major = i == 0 || i == lastIndex || i == lastIndex / 4 ||
                i == lastIndex / 2 || i == (lastIndex * 3) / 4
            drawLine(
                color = Color(0xFFF4F2EC).copy(alpha = if (major) 0.58f else 0.32f),
                start = Offset(x, minorTop),
                end = Offset(x, if (major) majorBottom else minorBottom),
                strokeWidth = tickWidth,
            )
        }
        drawCircle(
            color = OcBg,
            radius = thumbRadius,
            center = Offset(thumbX, cy),
        )
        drawCircle(
            color = accentColor,
            radius = thumbRadius,
            center = Offset(thumbX, cy),
            style = Stroke(width = 2.dp.toPx()),
        )
    }
}

@Composable
private fun RangeLabels(min: String, max: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(text = min, color = OcTextSecondary, fontSize = 11.sp, maxLines = 1)
        Text(text = max, color = OcTextSecondary, fontSize = 11.sp, maxLines = 1)
    }
}

@Composable
private fun LensSheet(
    lenses: List<QuickLens>,
    includedIds: Set<String>,
    onToggle: (String, Boolean) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val primaryFov = lenses.firstOrNull { it.isPrimary }?.horizontalFovDegrees
        ?: lenses.firstOrNull()?.horizontalFovDegrees ?: 0.0

    SheetPanel(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(start = 18.dp, end = 12.dp, bottom = 24.dp)
                .testTag("lens_sheet"),
        ) {
            SheetHandle()
            SheetHeader(
                title = context.getString(R.string.ocui_lens_sheet_title),
                onDone = onDismiss,
            )
            Text(
                text = context.getString(R.string.ocui_lens_sheet_subtitle),
                color = OcTextSecondary,
                fontSize = 12.5.sp,
                lineHeight = 18.sp,
                modifier = Modifier.padding(top = 4.dp, bottom = 14.dp, end = 6.dp),
            )

            for ((index, lens) in lenses.withIndex()) {
                val included = lens.physicalId in includedIds
                val role = lensRole(context, lens, primaryFov)
                val description = context.getString(
                    R.string.ocui_lens_role_fov,
                    role,
                    lens.horizontalFovDegrees.roundToInt(),
                )
                val stateCd = context.getString(
                    if (included) R.string.ocui_modern_lens_included_cd else R.string.ocui_modern_lens_hidden_cd,
                    lens.label,
                )
                val shape = RoundedCornerShape(12.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = 6.dp)
                        .heightIn(min = 64.dp)
                        .clip(shape)
                        .background(if (included) OcAccentSoft else OcCardDeep)
                        .border(1.dp, if (included) Color(0x80FFB547) else OcLine, shape)
                        .clickable(role = Role.Checkbox) { onToggle(lens.physicalId, !included) }
                        .semantics { contentDescription = "$description. $stateCd" }
                        .testTag("lens_row_${lens.physicalId}")
                        .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(OcSurface)
                            .border(1.dp, if (included) OcAccent else OcLine, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = lens.label,
                            color = if (included) OcAccent else OcTextPrimary,
                            fontFamily = OcFontDisplay,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                    Spacer(Modifier.width(11.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = role,
                            color = OcTextPrimary,
                            fontFamily = OcFontDisplay,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            lineHeight = 18.sp,
                        )
                        Text(
                            text = "${lens.horizontalFovDegrees.roundToInt()}° field of view",
                            color = OcTextSecondary,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            modifier = Modifier.padding(top = 3.dp),
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(if (included) OcAccent else Color.Transparent)
                            .border(1.5.dp, if (included) OcAccent else OcLineStrong, RoundedCornerShape(7.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (included) {
                            Icon(
                                painter = painterResource(R.drawable.ic_oc_check),
                                contentDescription = null,
                                tint = OcOnAccent,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                }
                if (index < lenses.lastIndex) Spacer(Modifier.height(8.dp))
            }

            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 6.dp)
                    .heightIn(min = 46.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(OcCardDeep)
                    .border(1.dp, OcLineStrong, RoundedCornerShape(12.dp))
                    .clickable(role = Role.Button, onClick = onReset)
                    .testTag("lens_reset")
                    .padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_oc_arrow_back),
                    contentDescription = null,
                    tint = OcTextPrimary,
                    modifier = Modifier.size(17.dp),
                )
                Spacer(Modifier.width(7.dp))
                Text(
                    text = context.getString(R.string.ocui_modern_reset),
                    color = OcTextPrimary,
                    fontFamily = OcFontDisplay,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp, end = 6.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_oc_info),
                    contentDescription = null,
                    tint = OcAccent,
                    modifier = Modifier.padding(top = 2.dp).size(15.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = context.getString(R.string.ocui_lens_sheet_note),
                    color = OcTextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                )
            }
        }
    }
}

private fun lensRole(context: android.content.Context, lens: QuickLens, primaryFov: Double): String {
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
