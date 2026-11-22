package io.screenmirror.ui

import android.app.Activity
import android.content.Context
import android.net.Uri
import android.os.SystemClock
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import io.screenmirror.domain.PresetMode
import io.screenmirror.domain.presets
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.systemGestures
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.viewinterop.AndroidView
import io.screenmirror.app.Connection
import io.screenmirror.app.MonitorController
import io.screenmirror.app.Notice
import io.screenmirror.app.NoticeItem
import io.screenmirror.app.UiState
import io.screenmirror.domain.Bounds
import io.screenmirror.domain.Guides
import io.screenmirror.domain.ScaleMode
import io.screenmirror.domain.SignalHealth
import io.screenmirror.domain.VideoFormat
import io.screenmirror.domain.Zoom
import io.screenmirror.domain.scaleBounds
import io.screenmirror.domain.doubleTapped
import io.screenmirror.domain.signalHealth
import io.screenmirror.domain.swipeLevel
import io.screenmirror.media.AudioMonitor
import io.screenmirror.media.FrameRenderer
import io.screenmirror.media.uri
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// ponytail: pt-BR literals live here; move to strings.xml when a second language is needed (B-07).

/** Index of the "Ajustes" block in the TV bar; also where focus returns by default. */
private const val TV_SETTINGS_BLOCK = 4

/** [pip]: the activity is a picture-in-picture window (I-09): video only. */
@Composable
fun MonitorScreen(c: MonitorController, pip: Boolean) {
    val s = c.state
    val tv = LocalTv.current
    val context = LocalContext.current
    val streaming = s.connection == Connection.STREAMING
    var overlay by remember { mutableStateOf(true) }
    var panel by remember { mutableStateOf(false) }
    var touchedAt by remember { mutableLongStateOf(0L) }
    val rootFocus = remember { FocusRequester() }
    val settingsFocus = remember { FocusRequester() }
    val galleryFocus = remember { FocusRequester() } // GRAVAÇÕES › "Ver gravações"
    val thumbFocus = remember { FocusRequester() } // overlay "última gravação"
    // I-17 / B-24: the newest video comes from MediaStore, so it survives sessions; a new save refreshes the list.
    val library = remember { Library(context.contentResolver) }
    LaunchedEffect(s.lastRecording) { library.reload() }
    var gallery by remember { mutableStateOf(false) }
    var galleryFrom by remember { mutableStateOf<FocusRequester?>(null) }
    var restoreFocus by remember { mutableStateOf(false) }
    var tvOpenedFrom by remember { mutableIntStateOf(TV_SETTINGS_BLOCK) }
    // I-02: screen-only, never remembered; back to 1× on a new mode, image size or connection (§12.2).
    var zoom by remember { mutableStateOf(Zoom()) }
    var zoomHintAt by remember { mutableLongStateOf(0L) }
    var zoomHint by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    // BUG-03: a new pinch (or a reset) takes over from a running double-tap animation instead of fighting it.
    var resetJob by remember { mutableStateOf<Job?>(null) }
    LaunchedEffect(s.mode, s.scale, streaming) { resetJob?.cancel(); zoom = Zoom() }
    LaunchedEffect(zoomHintAt) { if (zoomHintAt > 0) { zoomHint = true; delay(Tokens.ZoomHintMs); zoomHint = false } }
    SideEffect {
        c.renderer.zoom = zoom
        c.renderer.scale = if (pip) ScaleMode.FIT else s.scale // §13.4: the window already has the image's ratio
    }
    val resetZoom = {
        val from = zoom
        resetJob?.cancel()
        resetJob = scope.launch {
            animate(1f, 0f, animationSpec = tween(Tokens.ZoomResetMs)) { t, _ -> zoom = Zoom(1 + (from.scale - 1) * t, from.panX * t, from.panY * t) }
        }
    }

    // RF-07: controls hide after a timeout (even with D-pad focus on one), never while the panel is open or without signal.
    // Notices are not part of the controls (§4.2), so an error waiting for ✕ no longer pins them.
    LaunchedEffect(overlay, panel, touchedAt, streaming, gallery) {
        if (overlay && !panel && !gallery && streaming) {
            delay(Tokens.OverlayTimeoutMs)
            overlay = false
        }
    }
    // CA-05: hidden controls can't hold focus; park it on the root so any D-pad key reaches onPreviewKeyEvent.
    LaunchedEffect(overlay) { if (!overlay && !gallery) rootFocus.requestFocus() }
    LaunchedEffect(streaming) { if (!streaming) panel = false } // the panel never reopens by itself on reconnect
    BackHandler(enabled = panel) { panel = false; restoreFocus = true }
    // CA-05: closing the panel from inside it hands focus back to what opened it (composed again in this same frame).
    LaunchedEffect(restoreFocus) {
        if (restoreFocus) { settingsFocus.requestFocus(); restoreFocus = false }
    }
    val touch = { touchedAt = SystemClock.elapsedRealtime() }
    val togglePanel = { panel = !panel; touch() }
    val closePanel = { panel = false; restoreFocus = true }
    val openLast = { s.lastRecording?.let { if (!openVideo(context, it)) c.showNotice(Notice.NO_PLAYER) }; Unit }
    val openGallery = { from: FocusRequester -> galleryFrom = from; gallery = true; touch(); scope.launch { library.reload() }; Unit }
    BackHandler(enabled = gallery) { gallery = false } // registered after the panel's, so it wins while both are open
    // §14.3: closing hands the focus back to what opened it; if that is gone (last video deleted), to Ajustes or the root.
    LaunchedEffect(gallery) {
        if (gallery) return@LaunchedEffect
        val from = galleryFrom ?: return@LaunchedEffect
        galleryFrom = null
        listOf(from, settingsFocus, rootFocus).firstOrNull { runCatching { it.requestFocus() }.isSuccess }
    }
    // I-07: never remembered, the app always opens unlocked (PO). Touch only: keys, Back and the D-pad keep working.
    var locked by remember { mutableStateOf(false) }
    var unlockHintAt by remember { mutableLongStateOf(0L) }
    var unlockHint by remember { mutableStateOf(false) }
    LaunchedEffect(unlockHintAt) { if (unlockHintAt > 0) { unlockHint = true; delay(Tokens.UnlockHintMs); unlockHint = false } }
    val lock = { locked = true; overlay = false; panel = false; c.showNotice(Notice.TOUCH_LOCKED) }
    val unlock = { locked = false; unlockHintAt = 0L; unlockHint = false; overlay = true; touch() }
    // I-08: window brightness only, never remembered (null = the system's); the system value is back once the app leaves.
    var brightness by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(brightness, pip) { // a floating window must not hold the whole screen's brightness
        val window = (context as? Activity)?.window ?: return@LaunchedEffect
        window.attributes = window.attributes.apply { screenBrightness = brightness?.takeIf { !pip } ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE }
    }
    var swipeHint by remember { mutableStateOf(SwipeHint(brightness = false, 0f, enabled = true)) }
    var swipeShown by remember { mutableStateOf(false) }
    var swipeEndAt by remember { mutableLongStateOf(0L) }
    LaunchedEffect(swipeEndAt) { if (swipeEndAt > 0) { delay(Tokens.GestureHintMs); swipeShown = false } }
    var scaleHintAt by remember { mutableLongStateOf(0L) }
    var scaleHint by remember { mutableStateOf(false) }
    LaunchedEffect(scaleHintAt) { if (scaleHintAt > 0) { scaleHint = true; delay(Tokens.GestureHintMs); scaleHint = false } }
    val presets = remember(s.modes) { presets(s.modes) }
    val preset = presets.firstOrNull { it.mode == s.mode && it.fps == s.fps }
    // §13.4: entering PiP closes everything and goes back to 1×; it comes back with the controls hidden, lock kept.
    var toastedUpTo by remember { mutableLongStateOf(0L) }
    LaunchedEffect(pip) {
        if (!pip) return@LaunchedEffect
        panel = false; overlay = false; gallery = false; resetJob?.cancel(); zoom = Zoom()
        unlockHintAt = 0L; unlockHint = false; swipeShown = false; scaleHint = false; zoomHint = false
        toastedUpTo = SystemClock.elapsedRealtimeNanos() // NoticeItem ids are creation times
    }
    // §13.4: notices don't fit the window, so replay outcomes become a system Toast; an error still waits in the app.
    LaunchedEffect(pip, s.notices) {
        if (!pip) return@LaunchedEffect
        s.notices.filter { it.id > toastedUpTo }.forEach { item ->
            val text = pipToast(item.notice) ?: return@forEach
            Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
            if (!item.notice.isError) c.dismissNotice(item.id)
        }
        s.notices.maxOfOrNull { it.id }?.let { toastedUpTo = maxOf(toastedUpTo, it) }
    }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(Tokens.Bg)
            .onPreviewKeyEvent { overlay = true; touch(); false }
            .focusRequester(rootFocus)
            .focusable(),
    ) {
        val compact = maxWidth < Tokens.CompactBreakpoint
        val controls = overlay && streaming
        val enter = fadeIn(tween(Tokens.FadeInMs, easing = Tokens.FadeInEasing))
        val exit = fadeOut(tween(Tokens.FadeOutMs))
        val margin = if (compact) Tokens.MarginCompact else Tokens.MarginWide
        val pillTop = if (compact) Tokens.PillTopCompact else Tokens.PillTopWide
        // Same rectangle the renderer draws the 1× image in (the SurfaceView fills this box).
        val (viewW, viewH) = constraints.maxWidth to constraints.maxHeight
        val image = s.mode?.takeIf { streaming }?.let { scaleBounds(s.scale, it.width, it.height, viewW, viewH) }
        // BUG-01: rotating the screen (configChanges keeps this composition) resizes the view; pull the pan back inside.
        LaunchedEffect(viewW, viewH) { image?.let { zoom = zoom.clamped(viewW, viewH, it, Tokens.ZoomMax) } }
        val zoomable = image != null && !tv && !panel && !locked && !pip
        val zoomed = zoom.scale > 1f
        // §13.3 / RN-15: swipes and the Ajustar↔Preencher double tap only at 1×, unlocked, with nothing open, never on TV.
        val gestures = zoomable && !zoomed
        val edges = WindowInsets.systemGestures
        val density = LocalDensity.current
        val direction = LocalLayoutDirection.current
        val edgeInsets = IntRect(edges.getLeft(density, direction), edges.getTop(density), edges.getRight(density, direction), edges.getBottom(density))
        VideoSurface(c.renderer)
        if (pip) {
            // §13.4: nothing is readable at this size; only the recording dot, or the still ring without a card.
            if (!streaming) SignalRing(null, spinning = false, Modifier.align(Alignment.Center).fillMaxHeight(Tokens.PipEmptyRingFraction).aspectRatio(1f))
            else if (s.recording || s.micActive) {
                // §14.4: the Mic beside the dot, same bg outline; Android 10–11 has no system mic indicator.
                val outlined = Modifier.border(Tokens.ThumbnailStroke, Tokens.Bg, CircleShape).padding(Tokens.ThumbnailStroke)
                Row(Modifier.align(Alignment.TopStart).padding(Tokens.Sm), horizontalArrangement = Arrangement.spacedBy(Tokens.Xs)) {
                    if (s.recording) Box(outlined) { PulsingDot(Tokens.Red, pulsing = true) }
                    if (s.micActive) MicOnIcon(outlined)
                }
            }
            return@BoxWithConstraints
        }
        // Tap = controls (waits for a possible double tap: zoom reset or Ajustar↔Preencher, §12.2/§13.3); drags = swipe or
        // zoom. The drag detector comes after the tap one, so it consumes a drag before the tap detector could take it as a tap.
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(zoomed, gestures) {
                    val doubleTap: ((Offset) -> Unit)? = when {
                        zoomed -> { _ -> resetZoom() }
                        gestures -> { _ -> c.setScale(c.state.scale.doubleTapped()); scaleHintAt = SystemClock.elapsedRealtime() }
                        else -> null
                    }
                    detectTapGestures(onDoubleTap = doubleTap) { overlay = !overlay; if (!overlay) panel = false }
                }
                .pointerInput(zoomable, gestures, image, edgeInsets) {
                    if (image == null || (!zoomable && !gestures)) return@pointerInput
                    var brightSide = false
                    var startLevel = 0f
                    videoDrags(
                        // Not from a system gesture edge: the notification shade and Back keep working.
                        canSwipeAt = { p ->
                            gestures && p.x > edgeInsets.left && p.x < size.width - edgeInsets.right &&
                                p.y > edgeInsets.top && p.y < size.height - edgeInsets.bottom
                        },
                        onSwipeStart = { p ->
                            brightSide = p.x < size.width / 2
                            startLevel = if (brightSide) brightness ?: systemBrightness(context) else c.state.volume
                            swipeEndAt = 0L
                        },
                        onSwipe = { dy ->
                            val floor = if (brightSide) Tokens.BrightnessMin else 0f
                            val level = swipeLevel(startLevel, dy, size.height.toFloat(), Tokens.GestureFullSwipe, floor)
                            swipeHint = when {
                                brightSide -> SwipeHint(brightness = true, level, enabled = true).also { brightness = level }
                                c.state.soundPlaying -> SwipeHint(brightness = false, level, enabled = true).also { c.setVolume(level) }
                                else -> SwipeHint(brightness = false, c.state.volume, enabled = false) // no sound: nothing changes
                            }
                            swipeShown = true
                        },
                        onSwipeEnd = { swipeEndAt = SystemClock.elapsedRealtime() },
                        onTransform = if (!zoomable) null else { centroid, pan, factor ->
                            resetJob?.cancel()
                            zoom = zoom.pinched(factor, centroid.x, centroid.y, pan.x, pan.y, viewW, viewH, image, Tokens.ZoomMax)
                            if (factor != 1f) zoomHintAt = SystemClock.elapsedRealtime()
                        },
                    )
                },
        )
        if (image != null && s.guides != Guides.NONE) GuidesOverlay(s.guides, image, zoom)
        if (!streaming) EmptyState(s.connection, margin)
        // §13.3: centered, no focus or description (they only echo the gesture).
        AnimatedVisibility(swipeShown, Modifier.align(Alignment.Center), enter = enter, exit = exit) { SwipeIndicator(swipeHint) }
        AnimatedVisibility(scaleHint && !swipeShown, Modifier.align(Alignment.Center), enter = enter, exit = exit) {
            Pill(Modifier.clearAndSetSemantics { }) { Text(scaleLabel(s.scale), style = Type.Chip, maxLines = 1) }
        }

        // §3.1: phone footer sits on a 60 % → 0 black scrim.
        AnimatedVisibility(controls && compact && !panel, Modifier.align(Alignment.BottomCenter), enter = enter, exit = exit) {
            Box(Modifier.fillMaxWidth().height(Tokens.ScrimHeight).background(Tokens.Scrim))
        }

        // §3.6: pill, notices and buttons slide clear of the side panel in 200ms.
        val panelWidth = if (panel && !compact) Tokens.SidePanelWidth else 0.dp
        val shift by animateDpAsState(panelWidth, tween(Tokens.ShiftMs), label = "shift")
        // Decided by the width left beside the panel and the cutout/bars, not the screen: a landscape phone keeps only ~392dp.
        val safe = WindowInsets.safeDrawing
        val sideInsets = with(density) { (safe.getLeft(this, direction) + safe.getRight(this, direction)).toDp() }
        val narrow = maxWidth - panelWidth - sideInsets < Tokens.NarrowControlsBreakpoint
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(start = margin, end = margin, bottom = margin)) {
            val clearPanel = Modifier.padding(end = shift)
            val zoomButton = controls && zoomed && !locked
            val zoomShown = (zoomHint && !locked) || zoomButton
            // §12.2 narrow: the zoom pill drops to its own row under the status pill, so notices step down below it
            // (controls hidden = no status pill, so the step also covers the pill's row).
            // §14.4: controls hidden (or touch locked) = a mini pill where the lock sits, so an open mic is never invisible.
            val micPill = !controls && streaming && s.micActive
            val belowZoom = when {
                !narrow -> 0.dp
                zoomShown && controls -> Tokens.PillHeight
                zoomShown -> Tokens.PillHeight * 2 + Tokens.Sm
                micPill -> Tokens.PillHeight // the mini pill takes the status pill's row (spacedBy adds the Sm)
                else -> 0.dp
            }
            val noticeStep by animateDpAsState(belowZoom, tween(Tokens.ShiftMs), label = "noticeStep")
            // Narrow: the centered pill keeps a lock-sized gap on both sides so it never reaches the lock.
            val clearLock = if (narrow && !tv) Modifier.padding(horizontal = Tokens.Touch + Tokens.Sm) else Modifier
            Column(
                Modifier.align(Alignment.TopCenter).then(clearPanel).padding(top = pillTop),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Tokens.Sm),
            ) {
                AnimatedVisibility(controls, clearLock, enter = enter, exit = exit) {
                    StatusPill(s, narrow, showFps = !(narrow && density.fontScale > Tokens.PillFpsMaxFontScale))
                }
                if (noticeStep > 0.dp && s.notices.isNotEmpty()) Spacer(Modifier.height(noticeStep))
                // §4.2: notices stay visible with the controls hidden; over the gallery they are drawn by it (§14.3).
                if (!gallery) Notices(s, c, openLast)
            }
            // §12.2: 48dp targets centered on the pill's 40dp row (narrow: the zoom pill on the row below it).
            val touchInset = (Tokens.Touch - Tokens.PillHeight) / 2
            val besidePill = Modifier.padding(top = pillTop - touchInset)
            // §13.2: wide = the zoom pill sits left of Silenciar, fixed even while the button is hidden.
            val zoomRow = if (narrow) Modifier.padding(top = pillTop + Tokens.PillHeight + Tokens.Sm - touchInset)
            else besidePill.padding(end = if (tv) 0.dp else Tokens.Touch + Tokens.Sm)
            AnimatedVisibility(micPill, Modifier.align(Alignment.TopStart).padding(top = pillTop), enter = enter, exit = exit) {
                Pill(Modifier.clearAndSetSemantics { contentDescription = "Microfone ligado" }) {
                    if (s.recording) PulsingDot(Tokens.Red, pulsing = true)
                    MicOnIcon()
                }
            }
            // §12.4: touch formats only. Keys can bring the controls back while locked; OK here then unlocks at once.
            if (!tv) AnimatedVisibility(controls, Modifier.align(Alignment.TopStart).then(besidePill), enter = enter, exit = exit) {
                RoundButton(if (locked) "Destravar toque" else "Travar toque", onClick = if (locked) unlock else lock, size = Tokens.Touch) {
                    Icon(if (locked) Icons.Filled.Lock else AppIcons.LockOpen, contentDescription = null, tint = Tokens.Text, modifier = Modifier.size(Tokens.IconSmall))
                }
            }
            // §13.2: mirrors the lock; the TV mutes from its Som block instead.
            if (!tv) AnimatedVisibility(controls && !locked, Modifier.align(Alignment.TopEnd).then(clearPanel).then(besidePill), enter = enter, exit = exit) {
                MuteButton(s, onToggle = { c.setMuted(!s.muted) })
            }
            // Composed after the lock and Silenciar so focus goes lock -> Silenciar -> zoom (§13.1).
            AnimatedVisibility(zoomShown, Modifier.align(Alignment.TopEnd).then(clearPanel).then(zoomRow), enter = enter, exit = exit) {
                ZoomIndicator(zoom.scale, onReset = if (zoomButton) resetZoom else null)
            }
            // §14: the thumbnail is the newest video and opens the gallery; the TV reaches it from the panel only.
            val last = library.videos?.firstOrNull()?.uri
            val onLast = { openGallery(thumbFocus) }
            val bottom = when {
                compact -> Alignment.BottomCenter
                tv -> Alignment.BottomCenter
                else -> Alignment.BottomEnd
            }
            AnimatedVisibility(
                controls && !(panel && (compact || tv)), // the sheet covers the phone footer; TV hides its bar (§4.13)
                Modifier.align(bottom).then(clearPanel),
                enter = enter,
                exit = exit,
            ) {
                when {
                    tv -> TvBar(s, preset, tvOpenedFrom, settingsFocus, c::toggleRecording, { c.setMuted(!s.muted) }, c::saveReplay) { index -> tvOpenedFrom = index; panel = true; touch() }
                    compact -> PhoneControls(s, last, thumbFocus, settingsFocus, togglePanel, c::toggleRecording, onLast, c::saveReplay)
                    else -> WideControls(s, last, thumbFocus, narrow, panel, settingsFocus, togglePanel, c::toggleRecording, onLast, c::saveReplay)
                }
            }
        }

        // §4.10: < 600dp bottom sheet (≤ 72 %, 45 % scrim, tap outside closes); ≥ 600dp full-height side panel.
        val slide = tween<IntOffset>(Tokens.PanelMs, easing = Tokens.PanelEasing)
        AnimatedVisibility(panel && compact, enter = fadeIn(tween(Tokens.PanelMs)), exit = fadeOut(tween(Tokens.PanelMs))) {
            Box(Modifier.fillMaxSize().background(Tokens.SheetScrim).pointerInput(Unit) { detectTapGestures { closePanel() } })
        }
        val noTaps = Modifier.pointerInput(Unit) { detectTapGestures { } } // taps inside don't reach the video
        if (compact) {
            AnimatedVisibility(
                panel, Modifier.align(Alignment.BottomCenter),
                enter = slideInVertically(slide) { it }, exit = slideOutVertically(slide) { it },
            ) {
                SettingsPanel(
                    s, c, presets, sheet = true,
                    noTaps.fillMaxWidth().heightIn(max = maxHeight * Tokens.SheetMaxHeightFraction), galleryFocus, { openGallery(galleryFocus) }, closePanel,
                )
            }
        } else {
            AnimatedVisibility(
                panel, Modifier.align(Alignment.CenterEnd),
                enter = slideInHorizontally(slide) { it }, exit = slideOutHorizontally(slide) { it },
            ) {
                SettingsPanel(s, c, presets, sheet = false, noTaps.width(Tokens.SidePanelWidth).fillMaxHeight(), galleryFocus, { openGallery(galleryFocus) }, closePanel)
            }
        }

        // §14.3: over the video and the panel, under the touch lock; it fades in and the session goes on behind it.
        AnimatedVisibility(gallery, enter = fadeIn(tween(Tokens.FadeInMs, easing = Tokens.FadeInEasing)), exit = fadeOut(tween(Tokens.FadeOutMs))) {
            GalleryScreen(s, library, margin, onNotice = c::showNotice, onClose = { gallery = false }) { Notices(s, c, openLast) }
        }

        // §12.4: locked = one transparent layer over everything that eats every touch and only shows the unlock hint.
        if (locked) {
            Box(
                Modifier.fillMaxSize().pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false).consume()
                        unlockHintAt = SystemClock.elapsedRealtime()
                        do {
                            val event = awaitPointerEvent()
                            event.changes.forEach { it.consume() }
                        } while (event.changes.any { it.pressed })
                    }
                },
            )
            AnimatedVisibility(unlockHint, Modifier.align(Alignment.Center).padding(horizontal = margin), enter = enter, exit = exit) {
                UnlockHint(onTouch = { unlockHintAt = SystemClock.elapsedRealtime() }, onUnlock = unlock)
            }
        }
    }
}
/** §13.4 Toast text for the notices a PiP action (or the RN-16 timer) can cause; null = waits for the app. */
internal fun pipToast(notice: Notice): String? = when (notice) {
    Notice.REPLAY_SAVED -> "Replay salvo em Filmes/ScreenMirror"
    Notice.TIMER_SAVED -> "Tempo do timer acabou. Gravação salva em Filmes/ScreenMirror"
    Notice.REPLAY_FAILED -> "Não foi possível salvar o replay. Abra o app para ver o motivo."
    Notice.REPLAY_LOW_STORAGE -> REPLAY_LOW_STORAGE_TEXT
    else -> null
}

private const val REPLAY_LOW_STORAGE_TEXT = "Pouco espaço livre. O replay precisa de pelo menos 500 MB."

@Composable
private fun VideoSurface(renderer: FrameRenderer) = AndroidView(
    modifier = Modifier.fillMaxSize(),
    factory = { context ->
        SurfaceView(context).apply {
            holder.addCallback(object : SurfaceHolder.Callback {
                override fun surfaceCreated(holder: SurfaceHolder) = Unit
                override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) =
                    renderer.attach(holder.surface, width, height)
                override fun surfaceDestroyed(holder: SurfaceHolder) = renderer.detach()
            })
        }
    },
)

/** §12.3: inner line positions as fractions of the image, the same on both axes (safe area draws rectangles instead). */
internal fun guideLines(g: Guides): List<Float> {
    val n = when (g) {
        Guides.THIRDS -> 3
        Guides.GRID -> Tokens.GridDivisions
        Guides.NONE, Guides.SAFE_AREA -> return emptyList()
    }
    return (1 until n).map { it.toFloat() / n }
}

/** §12.3: on the zoomed image rectangle, 3dp dark halo under a 1dp light line so it reads on any video. Decorative only. */
@Composable
private fun GuidesOverlay(guides: Guides, image: Bounds, zoom: Zoom) = Canvas(Modifier.fillMaxSize()) {
    val (cx, cy) = size.width / 2 to size.height / 2
    val left = zoom.x(image.left, cx)
    val right = zoom.x(image.right, cx)
    val top = zoom.y(image.top, cy)
    val bottom = zoom.y(image.bottom, cy)
    val widths = listOf(Tokens.GuideHalo to Tokens.GuideHaloStroke.toPx(), Tokens.GuideLine to Tokens.GuideStroke.toPx())
    guideLines(guides).forEach { f ->
        val x = left + (right - left) * f
        val y = top + (bottom - top) * f
        widths.forEach { (color, width) ->
            drawLine(color, Offset(x, top), Offset(x, bottom), width)
            drawLine(color, Offset(left, y), Offset(right, y), width)
        }
    }
    if (guides == Guides.SAFE_AREA) {
        val dash = Tokens.Dash.toPx()
        listOf(Tokens.SafeAreaAction to null, Tokens.SafeAreaTitle to PathEffect.dashPathEffect(floatArrayOf(dash, dash))).forEach { (fraction, effect) ->
            val inset = Offset((right - left) * (1 - fraction) / 2, (bottom - top) * (1 - fraction) / 2)
            val area = Size((right - left) * fraction, (bottom - top) * fraction)
            widths.forEach { (color, width) -> drawRect(color, Offset(left, top) + inset, area, style = Stroke(width, pathEffect = effect)) }
        }
    }
}

private enum class Drag { UNDECIDED, SWIPE, TRANSFORM }

/**
 * One finger stream for §13.3 swipes and §12.2 zoom: past the touch slop, a mostly vertical 1-finger drag that
 * [canSwipeAt] allows is a swipe ([onSwipe] gets the y travel since it started); anything else is the transform. A 2nd
 * finger ends a swipe and turns it into a pinch. Both consume, so a drag is never a tap.
 */
private suspend fun PointerInputScope.videoDrags(
    canSwipeAt: (Offset) -> Boolean,
    onSwipeStart: (Offset) -> Unit,
    onSwipe: (dy: Float) -> Unit,
    onSwipeEnd: () -> Unit,
    onTransform: ((centroid: Offset, pan: Offset, factor: Float) -> Unit)?,
) = awaitEachGesture {
    val down = awaitFirstDown(requireUnconsumed = false)
    val swipeable = canSwipeAt(down.position)
    var drag = Drag.UNDECIDED
    var moved = Offset.Zero
    var originY = 0f
    do {
        val event = awaitPointerEvent()
        if (event.changes.any { it.isConsumed }) break
        if (event.changes.count { it.pressed } > 1 && drag != Drag.TRANSFORM) {
            if (drag == Drag.SWIPE) onSwipeEnd()
            drag = Drag.TRANSFORM
        }
        val finger = event.changes.firstOrNull { it.id == down.id }
        if (drag == Drag.UNDECIDED) {
            moved += event.calculatePan()
            if (moved.getDistance() > viewConfiguration.touchSlop) {
                val vertical = swipeable && finger != null && abs(moved.y) > abs(moved.x)
                drag = if (vertical) Drag.SWIPE else Drag.TRANSFORM
                if (vertical && finger != null) { originY = finger.position.y; onSwipeStart(down.position) }
            }
        }
        when (drag) {
            Drag.SWIPE -> finger?.let { onSwipe(it.position.y - originY) }
            Drag.TRANSFORM -> onTransform?.let { transform ->
                val factor = event.calculateZoom()
                val pan = event.calculatePan()
                if (factor != 1f || pan != Offset.Zero) transform(event.calculateCentroid(useCurrent = false), pan, factor)
            }
            Drag.UNDECIDED -> Unit
        }
        if (drag != Drag.UNDECIDED) event.changes.forEach { if (it.positionChanged()) it.consume() }
    } while (event.changes.any { it.pressed })
    if (drag == Drag.SWIPE) onSwipeEnd()
}

// ponytail: linear read of a 0..255 setting that many phones map through a gamma curve, so the 1st move may jump a
// little; the real curve needs hidden APIs.
/** §13.3 start point: the system brightness setting as 0..1. */
private fun systemBrightness(context: Context): Float =
    android.provider.Settings.System.getInt(context.contentResolver, android.provider.Settings.System.SCREEN_BRIGHTNESS, MAX_BRIGHTNESS) /
        MAX_BRIGHTNESS.toFloat()

private const val MAX_BRIGHTNESS = 255

private data class SwipeHint(val brightness: Boolean, val level: Float, val enabled: Boolean)

/** §13.3: 56dp pill with icon, a vertical gradient bar filling from the bottom and the value; 45 % with no sound. */
@Composable
private fun SwipeIndicator(h: SwipeHint) = Column(
    Modifier
        .width(Tokens.GestureCard)
        .alpha(if (h.enabled) 1f else Tokens.DisabledAlpha)
        .clip(CircleShape)
        .background(Tokens.SurfacePanel)
        .border(Tokens.Stroke, Tokens.Border, CircleShape)
        .clearAndSetSemantics { }
        .padding(vertical = Tokens.Lg),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(Tokens.Sm),
) {
    val icon = when {
        h.brightness -> AppIcons.Brightness
        !h.enabled || h.level <= 0f -> AppIcons.VolumeOff
        else -> AppIcons.VolumeUp
    }
    Icon(icon, contentDescription = null, tint = Tokens.Text, modifier = Modifier.size(Tokens.Icon))
    Box(Modifier.size(Tokens.MeterHeight, Tokens.GestureTrack).clip(CircleShape).background(Tokens.BarOff), contentAlignment = Alignment.BottomCenter) {
        Box(Modifier.fillMaxWidth().fillMaxHeight(h.level.coerceIn(0f, 1f)).background(Tokens.GradientSignal))
    }
    val value = if (h.enabled) "${(h.level * PERCENT).roundToInt()}%" else "Sem som"
    Text(value, style = Type.Chip, textAlign = TextAlign.Center, maxLines = 2)
}

/** §12.4: "hold the lock for 2 s" card shown on any touch while locked. */
@Composable
private fun UnlockHint(onTouch: () -> Unit, onUnlock: () -> Unit) = GlassCard(Modifier.widthIn(max = Tokens.NoticeMaxWidth)) {
    HoldToUnlock(Modifier.align(Alignment.CenterHorizontally), onTouch, onUnlock)
    Text("Toque e segure 2 s para destravar", style = Type.Body, textAlign = TextAlign.Center, modifier = Modifier.align(Alignment.CenterHorizontally))
}

/**
 * §12.4: only a NEW touch that starts on the lock counts, so a resting palm can't unlock. A gradient ring fills in
 * [Tokens.UnlockHoldMs]; letting go early rewinds it. TalkBack's double tap (an action, not a touch) unlocks directly.
 */
@Composable
private fun HoldToUnlock(modifier: Modifier, onTouch: () -> Unit, onUnlock: () -> Unit) {
    val progress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val ring = Modifier.drawWithContent {
        drawContent()
        val stroke = Tokens.RingStroke.toPx()
        drawArc(
            Tokens.GradientSignal, startAngle = RING_START, sweepAngle = FULL_TURN * progress.value, useCenter = false,
            topLeft = Offset(stroke / 2, stroke / 2), size = Size(size.width - stroke, size.height - stroke), style = Stroke(stroke, cap = StrokeCap.Round),
        )
    }
    // Initial pass + consume: RoundButton's own click never sees a finger, so a plain tap does nothing.
    val hold = Modifier.pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial).consume()
            onTouch()
            val filling = scope.launch {
                val left = ((1f - progress.value) * Tokens.UnlockHoldMs).toInt()
                progress.animateTo(1f, tween(left, easing = LinearEasing))
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                onUnlock()
            }
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                event.changes.forEach { it.consume() }
            } while (event.changes.any { it.pressed })
            if (filling.isActive) {
                filling.cancel()
                scope.launch { progress.animateTo(0f, tween(Tokens.ChipMs)) }
            }
        }
    }
    RoundButton("Destravar toque: toque e segure", onClick = onUnlock, modifier = modifier.then(ring).then(hold)) {
        Icon(Icons.Filled.Lock, contentDescription = null, tint = Tokens.Text)
    }
}

private const val RING_START = -90f // 12 o'clock
private const val FULL_TURN = 360f

// ---- overlay controls (§4.1–4.5, §5) ---------------------------------------------------------

@Composable
private fun SettingsButton(focus: FocusRequester, onClick: () -> Unit) = RoundButton("Ajustes", onClick, Modifier.focusRequester(focus)) {
    Icon(AppIcons.Tune, contentDescription = null, tint = Tokens.Text)
}

@Composable
private fun SaveReplayButton(s: UiState, onSave: () -> Unit) = ReplayButton(s.replayBufferedSeconds, s.replaySeconds, s.replaySaving, onSave)

/** Phone portrait: timer above a footer of Ajustes · [Replay] · Gravar · Última. */
@Composable
private fun PhoneControls(
    s: UiState,
    last: Uri?,
    lastFocus: FocusRequester,
    settingsFocus: FocusRequester,
    onSettings: () -> Unit,
    onRecord: () -> Unit,
    onOpenLast: () -> Unit,
    onSaveReplay: () -> Unit,
) = Column(
    Modifier.fillMaxWidth(),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(Tokens.Md),
) {
    if (s.recording) RecordingTimer(s, wide = false)
    // §13.1: two equal gaps keep Gravar centered; Replay sits in the middle of the left one.
    // ponytail: the gap fits Replay from 360dp (§5 base); a 320dp phone would need it on the timer row.
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        SettingsButton(settingsFocus, onSettings)
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { if (s.replayActive) SaveReplayButton(s, onSaveReplay) }
        RecordButton(s.recording, s.saving, enabled = !s.replaySaving, onClick = onRecord)
        Spacer(Modifier.weight(1f))
        last?.let { LastRecordingButton(it, Modifier.focusRequester(lastFocus), onOpenLast) } ?: Spacer(Modifier.size(Tokens.Thumbnail)) // keeps Gravar centered
    }
}

/**
 * Landscape / tablet: bottom-right row [timer] · [última] · Ajustes · [Replay] · Gravar; [narrow] puts the timer above
 * the row and, with the [panel] open, keeps only Replay and Gravar (§13.1: the panel has its own close).
 */
@Composable
private fun WideControls(
    s: UiState,
    last: Uri?,
    lastFocus: FocusRequester,
    narrow: Boolean,
    panel: Boolean,
    settingsFocus: FocusRequester,
    onSettings: () -> Unit,
    onRecord: () -> Unit,
    onOpenLast: () -> Unit,
    onSaveReplay: () -> Unit,
) = Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(Tokens.Md)) {
    if (s.recording && narrow) RecordingTimer(s, wide = false)
    Row(horizontalArrangement = Arrangement.spacedBy(Tokens.Lg), verticalAlignment = Alignment.CenterVertically) {
        if (s.recording && !narrow) RecordingTimer(s, wide = true)
        if (!(narrow && panel)) {
            last?.let { LastRecordingButton(it, Modifier.focusRequester(lastFocus), onOpenLast) }
            SettingsButton(settingsFocus, onSettings)
        }
        if (s.replayActive) SaveReplayButton(s, onSaveReplay)
        RecordButton(s.recording, s.saving, enabled = !s.replaySaving, onClick = onRecord)
    }
}

@Composable
private fun RecordingTimer(s: UiState, wide: Boolean) {
    val now = clockMs(s.recordingSince)
    val secs = ((now - s.recordingSince) / 1000).coerceAtLeast(0)
    val shape = RoundedCornerShape(Tokens.RadiusCard)
    Column(
        Modifier.clip(shape).background(Tokens.Surface).border(Tokens.Stroke, Tokens.Border, shape)
            .padding(horizontal = Tokens.Lg, vertical = Tokens.Sm),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(elapsedText(secs), style = if (wide) Type.MetricWide else Type.Metric)
        Text(recordingSubline(s.timerSecondsLeft(now), s.recordingSecondsLeft - secs), style = Type.Caption)
    }
}

/** elapsedRealtime(), refreshed every [Tokens.TimerTickMs] (restarts when [key] changes). */
@Composable
internal fun clockMs(key: Long): Long {
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(key) { while (true) { now = SystemClock.elapsedRealtime(); delay(Tokens.TimerTickMs) } }
    return now
}

internal fun elapsedText(secs: Long) = "%02d:%02d".format(secs / 60, secs % 60)

/** §4.4 "Espaço para ~4 h 50 min" under the timer. */
internal fun spaceLeftText(seconds: Long): String {
    val minutes = seconds.coerceAtLeast(0) / 60
    return when {
        minutes < 1 -> "Espaço para menos de 1 min"
        minutes < 60 -> "Espaço para ~$minutes min"
        else -> "Espaço para ~${minutes / 60} h ${minutes % 60} min"
    }
}

/** §14.2: the line under the timer is whichever ends first, the RN-16 timer ([timerLeft], null = off) or the space. */
internal fun recordingSubline(timerLeft: Long?, spaceLeft: Long): String =
    if (timerLeft != null && timerLeft <= spaceLeft) "Para sozinha em ${timerShort(timerLeft)}" else spaceLeftText(spaceLeft)

/** §14.2 TV 4th line: "para em ~17 min". */
internal fun tvTimerText(seconds: Long) = "para em ${timerShort(seconds)}"

/** "~17 min" · "~1 h 05 min" · last minute "42 s"; always minutes, never 17:56 (it would read as a clock time). */
private fun timerShort(seconds: Long): String {
    val s = seconds.coerceAtLeast(0)
    val minutes = s / 60
    return when {
        minutes < 1 -> "$s s"
        minutes < 60 -> "~$minutes min"
        else -> "~${minutes / 60} h %02d min".format(minutes % 60)
    }
}

/** §14.2 TV stateDescription: "gravando, para sozinha em 17 minutos" · "em 1 hora e 5 minutos" · "em 42 segundos". */
internal fun timerSpoken(seconds: Long): String {
    val s = seconds.coerceAtLeast(0)
    val (h, m) = s / 3600 to s % 3600 / 60
    fun unit(n: Long, one: String, many: String) = if (n == 1L) "1 $one" else "$n $many"
    val left = when {
        h == 0L && m == 0L -> unit(s, "segundo", "segundos")
        h == 0L -> unit(m, "minuto", "minutos")
        m == 0L -> unit(h, "hora", "horas")
        else -> "${unit(h, "hora", "horas")} e ${unit(m, "minuto", "minutos")}"
    }
    return "gravando, para sozinha em $left"
}

/** Lit bars (0..3) of the pill's sound meter for a linear peak level. */
internal fun meterBars(level: Float): Int = when {
    level > LOUD -> 3
    level > AUDIBLE -> 2
    level > Tokens.SilenceLevel -> 1
    else -> 0
}

private const val AUDIBLE = 0.1f // ≈ -20 dBFS
private const val LOUD = 0.4f // ≈ -8 dBFS

private fun healthColor(h: SignalHealth) = when (h) {
    SignalHealth.GOOD -> Tokens.Mint
    SignalHealth.UNSTABLE -> Tokens.Yellow
    SignalHealth.POOR -> Tokens.Red
}

private fun healthName(h: SignalHealth?) = when (h) {
    SignalHealth.GOOD -> "boa"
    SignalHealth.UNSTABLE -> "instável"
    SignalHealth.POOR -> "ruim"
    null -> "medindo"
}

/**
 * §4.1: dot · mode · [sem compressão] | health bars · [fps reais] | sound. Compact (< 600dp) drops the tag and real fps;
 * [showFps] = false (compact with large text) drops the "· 60" too.
 */
@Composable
private fun StatusPill(s: UiState, compact: Boolean, showFps: Boolean) = Pill {
    PulsingDot(if (s.recording) Tokens.Red else Tokens.Mint, pulsing = s.recording)
    if (s.micActive) MicOnIcon() // §14.4
    val fps = if (s.appliedFps > 0) s.appliedFps else s.fps
    val mode = s.mode
    val label = when {
        !compact -> "${mode?.label.orEmpty()} · $fps fps"
        showFps -> "${mode?.height ?: 0}p · $fps"
        else -> "${mode?.height ?: 0}p"
    }
    Text(label, style = Type.Body, maxLines = 1)
    if (!compact && mode?.format == VideoFormat.YUY2) {
        Text(
            "sem compressão", style = Type.Caption, maxLines = 1,
            modifier = Modifier.clip(RoundedCornerShape(Tokens.RadiusTag)).background(Tokens.Surface2).padding(horizontal = Tokens.Sm),
        )
    }
    PillDivider()
    val health = signalHealth(s.measuredFps, fps)
    val color = health?.let(::healthColor) ?: Tokens.TextSecondary
    LevelBars(
        HEALTH_BARS, health?.bars ?: 0, color,
        Modifier.semantics { contentDescription = "Saúde do sinal"; stateDescription = healthName(health) },
    )
    if (!compact && health != null) {
        // The bars carry the health color; red text on the pill is only ~4:1, so the number keeps the text color.
        Text("${s.measuredFps} fps reais", style = Type.Caption, maxLines = 1)
    }
    PillDivider()
    if (s.audio == AudioMonitor.Result.STARTED) {
        // §13.2: silenced ≠ off — the bars stay live because the sound still reaches the file.
        if (s.muted) Icon(AppIcons.VolumeOff, contentDescription = "Som silenciado", tint = Tokens.Text, modifier = Modifier.size(Tokens.IconSmall))
        else Icon(AppIcons.VolumeUp, contentDescription = null, tint = Tokens.Text, modifier = Modifier.size(Tokens.IconSmall))
        LevelBars(SOUND_BARS, meterBars(s.audioLevel), Tokens.Mint, Modifier.semantics { contentDescription = "Nível do som" })
    } else {
        Icon(AppIcons.VolumeOff, contentDescription = "Som da placa desligado", tint = Tokens.TextSecondary, modifier = Modifier.size(Tokens.IconSmall))
    }
}

/** §13.2: Silenciar / Ativar som; disabled while no sound is playing. */
@Composable
private fun MuteButton(s: UiState, onToggle: () -> Unit) = RoundButton(
    if (s.muted) "Ativar som" else "Silenciar", onToggle, size = Tokens.Touch, enabled = s.soundPlaying, selected = s.muted && s.soundPlaying,
) {
    Icon(if (s.muted) AppIcons.VolumeOff else AppIcons.VolumeUp, contentDescription = null, tint = Tokens.Text, modifier = Modifier.size(Tokens.IconSmall))
}

/** §12.2 "2,0×". */
internal fun zoomText(scale: Float) = "%.1f×".format(PT_BR, scale)

private val PT_BR = Locale.forLanguageTag("pt-BR")

/** §12.2: zoom value pill; with [onReset] (controls visible) it is a 48dp button back to 1×. */
@Composable
private fun ZoomIndicator(scale: Float, onReset: (() -> Unit)?) {
    val text = zoomText(scale)
    val interaction = remember { MutableInteractionSource() }
    val button = if (onReset == null) Modifier.semantics { contentDescription = "Zoom $text" } else {
        focusRing(interaction, CircleShape).clip(CircleShape)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onReset)
            .semantics { contentDescription = "Zoom $text. Toque para voltar ao tamanho normal" }
    }
    Box(button.defaultMinSize(minWidth = Tokens.Touch, minHeight = Tokens.Touch), contentAlignment = Alignment.Center) {
        Pill { Text(text, style = Type.Chip, maxLines = 1) }
    }
}

private const val HEALTH_BARS = 4
private const val SOUND_BARS = 3

@Composable
private fun PillDivider() = Box(Modifier.width(Tokens.Stroke).height(Tokens.Divider).background(Tokens.Border))

// ---- TV (§4.13) --------------------------------------------------------------------------------

/** Gravar · [Replay] · Qualidade · Tela · Som · Ajustes. OK records, saves the replay or silences (§13); the rest open the panel. */
@Composable
private fun TvBar(
    s: UiState,
    preset: PresetMode?,
    focusIndex: Int,
    focus: FocusRequester,
    onRecord: () -> Unit,
    onMute: () -> Unit,
    onSaveReplay: () -> Unit,
    onOpenPanel: (Int) -> Unit,
) {
    val shape = RoundedCornerShape(Tokens.RadiusSheet)
    Row(
        Modifier.clip(shape).background(Tokens.SurfaceTvBar).border(Tokens.Stroke, Tokens.Border, shape).padding(Tokens.Sm),
        horizontalArrangement = Arrangement.spacedBy(Tokens.Xs),
    ) {
        fun at(index: Int) = if (index == focusIndex) Modifier.focusRequester(focus) else Modifier
        val fps = if (s.appliedFps > 0) s.appliedFps else s.fps
        val now = if (s.recording) clockMs(s.recordingSince) else 0L
        val timerLeft = s.timerSecondsLeft(now) // §14.2: a 4th line only with the timer on
        TvBlock(
            if (s.recording) "Parar" else "Gravar",
            when {
                s.replaySaving -> "Aguarde" // BUG-03: no toggle until the replay is saved
                s.recording -> elapsedText(((now - s.recordingSince) / 1000).coerceAtLeast(0))
                else -> "Pronto"
            },
            at(0), onClick = { if (!s.saving && !s.replaySaving) onRecord() }, // stays focusable while saving so the D-pad doesn't jump
            state = timerLeft?.let(::timerSpoken), extra = timerLeft?.let(::tvTimerText),
        ) {
            val glyph = if (s.recording) RoundedCornerShape(Tokens.RecordSquareRadius) else CircleShape
            Box(Modifier.size(Tokens.Icon).clip(glyph).background(Tokens.Red))
        }
        // §13.5: only with the switch on; empty or saving it stays focusable (the D-pad doesn't jump), OK does nothing.
        if (s.replayActive) {
            val secs = s.replayBufferedSeconds.coerceIn(0, s.replaySeconds)
            TvBlock(
                "Replay", if (s.replaySaving) "Salvando…" else replayClock(secs), Modifier, onClick = { if (secs > 0 && !s.replaySaving) onSaveReplay() },
                description = "Salvar replay", state = replayStateText(secs, s.replaySaving), // same as the touch button (§13.5)
            ) {
                BlockIcon(AppIcons.Replay)
            }
        }
        TvBlock("Qualidade", preset?.let { presetName(it.preset) } ?: "${s.mode?.height ?: 0}p · $fps", at(1), onClick = { onOpenPanel(1) }) { BlockIcon(AppIcons.Hd) }
        TvBlock("Tela", scaleLabel(s.scale), at(2), onClick = { onOpenPanel(2) }) { BlockIcon(AppIcons.AspectRatio) }
        // §13.2: OK silences while sound plays; otherwise it opens the panel (volume and delay live there).
        val sound = when {
            !s.audioOn -> "Desligado"
            s.muted && s.soundPlaying -> "Silenciado"
            else -> "${(s.volume * PERCENT).roundToInt()}%"
        }
        TvBlock("Som", sound, at(3), onClick = { if (s.soundPlaying) onMute() else onOpenPanel(3) }) {
            BlockIcon(if (s.audioOn && !(s.muted && s.soundPlaying)) AppIcons.VolumeUp else AppIcons.VolumeOff)
        }
        TvBlock("Ajustes", "Abrir", at(TV_SETTINGS_BLOCK), onClick = { onOpenPanel(TV_SETTINGS_BLOCK) }) { BlockIcon(AppIcons.Tune) }
    }
}

@Composable
private fun BlockIcon(icon: ImageVector) = Icon(icon, contentDescription = null, tint = Tokens.Text, modifier = Modifier.size(Tokens.Icon))

/** Shares the bar's width (never pushed off it); [description]/[state] replace the merged label + value for TalkBack. */
@Composable
private fun RowScope.TvBlock(
    label: String,
    value: String,
    modifier: Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
    description: String? = null,
    state: String? = null,
    extra: String? = null,
    icon: @Composable () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(Tokens.RadiusCard)
    val texts = if (description != null) Modifier.clearAndSetSemantics { } else Modifier
    Column(
        modifier
            .weight(1f, fill = false)
            .defaultMinSize(minWidth = Tokens.TvBlockMinWidth, minHeight = Tokens.TvBlockMinHeight)
            .then(focusRing(interaction, shape))
            .clip(shape)
            .clickable(enabled = enabled, interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick) // merges label + value
            .semantics {
                description?.let { contentDescription = it }
                state?.let { stateDescription = it }
            }
            .padding(horizontal = Tokens.Md, vertical = Tokens.Sm),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Tokens.Xs),
    ) {
        icon()
        Text(label.uppercase(), style = Type.BlockLabel, maxLines = 1, modifier = texts)
        Text(value, style = Type.BlockValue, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = texts)
        extra?.let { Text(it, style = Type.Caption, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = texts) }
    }
}

// ---- notices (§4.2, §7.5) ----------------------------------------------------------------------

private fun noticeContent(notice: Notice): Pair<String, Color> = when (notice) {
    Notice.RECORDING_SAVED -> "Gravação salva em Filmes/ScreenMirror" to Tokens.Mint
    Notice.TIMER_SAVED -> "Tempo do timer acabou. Gravação salva em Filmes/ScreenMirror" to Tokens.Mint
    Notice.RECORDING_FAILED -> "Não foi possível gravar nesta resolução" to Tokens.Red
    Notice.REPLAY_SAVED -> "Replay salvo em Filmes/ScreenMirror" to Tokens.Mint
    Notice.REPLAY_FAILED -> "Não foi possível salvar o replay" to Tokens.Red
    Notice.REPLAY_LOW_STORAGE -> REPLAY_LOW_STORAGE_TEXT to Tokens.Yellow
    Notice.LOW_STORAGE -> "Pouco espaço livre. A gravação precisa de pelo menos 500 MB." to Tokens.Yellow
    Notice.SIGNAL_LOST -> "Sinal perdido. Confira o cabo HDMI." to Tokens.Yellow
    Notice.NO_SUPPORTED_FORMAT -> "A placa usa um formato de vídeo que ainda não é suportado" to Tokens.Yellow
    Notice.OPEN_FAILED -> "Não foi possível abrir a placa. Desconecte e conecte de novo." to Tokens.Red
    Notice.MODE_FAILED -> "A placa recusou essa resolução. Voltamos para a anterior." to Tokens.Yellow
    Notice.PERMISSION_DENIED -> "Permissão negada. Desconecte e conecte a placa para tentar de novo." to Tokens.Yellow
    Notice.FPS_ADJUSTED -> "A placa não aceitou essa taxa de quadros" to Tokens.Yellow
    Notice.TOUCH_LOCKED -> "Toque travado. Toque e segure o cadeado por 2 s para destravar." to Tokens.Mint
    Notice.VIDEO_DELETED -> "Vídeo apagado." to Tokens.Mint
    Notice.DELETE_FAILED -> "Não foi possível apagar este vídeo." to Tokens.Yellow
    Notice.RENAME_FAILED -> "Não foi possível renomear este vídeo." to Tokens.Yellow
    Notice.NO_PLAYER -> "Nenhum app instalado abre este vídeo." to Tokens.Yellow
    Notice.MIC_DENIED -> "Sem permissão de microfone. A narração ficou desligada." to Tokens.Yellow
    Notice.MIC_STOPPED -> "O microfone parou. A gravação continua só com o som da placa." to Tokens.Yellow
}

/** §4.2 stack, newest last; a saved recording or replay offers "Abrir" (the video itself, not the gallery). */
@Composable
private fun Notices(s: UiState, c: MonitorController, openLast: () -> Unit) = Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(Tokens.Sm),
) {
    s.notices.forEach { item ->
        key(item.id) {
            val saved = item.notice == Notice.RECORDING_SAVED || item.notice == Notice.TIMER_SAVED || item.notice == Notice.REPLAY_SAVED
            val open = if (saved && s.lastRecording != null) openLast else null
            NoticeCard(item, open) { c.dismissNotice(item.id) }
        }
    }
}

/** Errors wait for ✕; the rest leave after 4 s. [onOpen] adds the "Abrir" action (saved recording). */
@Composable
private fun NoticeCard(item: NoticeItem, onOpen: (() -> Unit)?, onDismiss: () -> Unit) {
    val error = item.notice.isError
    if (!error) LaunchedEffect(item.id) { delay(Tokens.NoticeTimeoutMs); onDismiss() }
    val (text, color) = noticeContent(item.notice)
    val shape = RoundedCornerShape(Tokens.RadiusCard)
    val hasAction = onOpen != null || error
    Row(
        Modifier
            .widthIn(max = Tokens.NoticeMaxWidth)
            .defaultMinSize(minHeight = Tokens.Touch)
            .clip(shape)
            .background(Tokens.Surface)
            .border(Tokens.Stroke, Tokens.Border, shape)
            .semantics { liveRegion = LiveRegionMode.Polite }
            .padding(start = Tokens.Lg, end = if (hasAction) Tokens.Xs else Tokens.Lg, top = Tokens.Sm, bottom = Tokens.Sm),
        horizontalArrangement = Arrangement.spacedBy(Tokens.Md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(Tokens.NoticeDot).clip(CircleShape).background(color))
        Column(Modifier.weight(1f, fill = false)) {
            Text(text, style = Type.Body)
            item.detail?.let { Text(it, style = Type.Technical, maxLines = 2, overflow = TextOverflow.Ellipsis) }
        }
        onOpen?.let { TextAction("Abrir", Tokens.Mint, it) }
        if (error) {
            RoundButton("Dispensar", onDismiss, size = Tokens.Touch) {
                Icon(Icons.Filled.Close, contentDescription = null, tint = Tokens.Text, modifier = Modifier.size(Tokens.IconSmall))
            }
        }
    }
}
