package io.screenmirror.ui

import android.os.SystemClock
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import io.screenmirror.R
import io.screenmirror.app.Connection
import io.screenmirror.app.MonitorController
import io.screenmirror.app.Notice
import io.screenmirror.app.UiState
import io.screenmirror.domain.ScaleMode
import io.screenmirror.domain.VideoFormat
import io.screenmirror.domain.VideoMode
import io.screenmirror.media.AudioMonitor
import io.screenmirror.media.FrameRenderer
import kotlinx.coroutines.delay

// ponytail: pt-BR literals live here; move to strings.xml when a second language is needed.

@Composable
fun MonitorScreen(c: MonitorController) {
    val s = c.state
    val streaming = s.connection == Connection.STREAMING
    var overlay by remember { mutableStateOf(true) }
    var panel by remember { mutableStateOf(false) }
    var touchedAt by remember { mutableLongStateOf(0L) }
    val rootFocus = remember { FocusRequester() }
    val settingsFocus = remember { FocusRequester() }
    var restoreFocus by remember { mutableStateOf(false) }

    // RF-07: overlay hides after a timeout (even with D-pad focus on a control), never while the panel is open,
    // without signal or while an error notice waits to be dismissed.
    val errorShown = s.notice?.isError == true
    LaunchedEffect(overlay, panel, touchedAt, streaming, errorShown) {
        if (overlay && !panel && streaming && !errorShown) {
            delay(Tokens.OverlayTimeoutMs)
            overlay = false
        }
    }
    // CA-05: hidden controls can't hold focus; park it on the root so any D-pad key reaches onPreviewKeyEvent.
    LaunchedEffect(overlay) { if (!overlay) rootFocus.requestFocus() }
    BackHandler(enabled = panel && streaming) { panel = false; restoreFocus = true }
    // CA-05: closing the panel from inside it hands focus back to "Ajustes" (composed again in this same frame).
    LaunchedEffect(restoreFocus) {
        if (restoreFocus) { settingsFocus.requestFocus(); restoreFocus = false }
    }
    LaunchedEffect(s.notice) {
        // Errors stay until dismissed; informative notices auto-hide.
        if (s.notice != null && !s.notice.isError) { delay(Tokens.OverlayTimeoutMs); c.dismissNotice() }
    }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(Tokens.Bg)
            .onPreviewKeyEvent { overlay = true; touchedAt = SystemClock.elapsedRealtime(); false }
            .focusRequester(rootFocus)
            .focusable()
            .pointerInput(Unit) { detectTapGestures { overlay = !overlay; if (!overlay) panel = false } },
    ) {
        val compact = maxWidth < Tokens.CompactBreakpoint
        val sheetMaxHeight = maxHeight * Tokens.SheetMaxHeightFraction
        VideoSurface(c.renderer)
        if (!streaming) EmptyState(s.connection)

        AnimatedVisibility(
            visible = overlay || !streaming,
            enter = fadeIn(tween(Tokens.FadeMs)),
            exit = fadeOut(tween(Tokens.FadeMs)),
        ) {
            Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(Tokens.Lg)) {
                // Wide layout: keep pill and buttons clear of the side panel.
                val clearPanel = if (panel && !compact) Modifier.padding(end = Tokens.SidePanelWidth + Tokens.Lg) else Modifier
                Column(Modifier.align(Alignment.TopCenter).then(clearPanel), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(Tokens.Sm)) {
                    if (streaming) StatusPill(s, compact)
                    s.notice?.let { NoticeCard(it, s.noticeDetail, c::dismissNotice) }
                }
                if (streaming && !(panel && compact)) {
                    Row(
                        Modifier.align(if (compact) Alignment.BottomCenter else Alignment.BottomEnd).then(clearPanel),
                        horizontalArrangement = Arrangement.spacedBy(Tokens.Lg),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RoundButton(
                            "Ajustes",
                            onClick = { panel = !panel; touchedAt = SystemClock.elapsedRealtime() },
                            modifier = Modifier.focusRequester(settingsFocus),
                        ) {
                            Icon(Icons.Filled.Settings, contentDescription = null, tint = Tokens.TextPrimary)
                        }
                        RecordButton(s.recording, enabled = streaming) { c.toggleRecording() }
                        if (s.recording) Pill { RecordingTimer(s.recordingSince) }
                    }
                }
                if (panel && streaming) {
                    val panelModifier = if (compact) {
                        Modifier.align(Alignment.BottomCenter).fillMaxWidth().heightIn(max = sheetMaxHeight)
                    } else {
                        Modifier.align(Alignment.CenterEnd).width(Tokens.SidePanelWidth).fillMaxHeight()
                    }
                    SettingsPanel(s, c, panelModifier.pointerInput(Unit) { detectTapGestures { } }) { panel = false; restoreFocus = true }
                }
            }
        }
    }
}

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

@Composable
private fun StatusPill(s: UiState, compact: Boolean) = Pill {
    PulsingDot(if (s.recording) Tokens.Record else Tokens.Live, pulsing = s.recording)
    Text("${s.mode?.label ?: ""} · ${if (s.appliedFps > 0) s.appliedFps else s.fps} fps", style = Type.Body)
    if (!compact) Text("${s.measuredFps} fps reais", style = Type.Caption)
}

@Composable
private fun RecordingTimer(since: Long) {
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(since) { while (true) { now = SystemClock.elapsedRealtime(); delay(Tokens.TimerTickMs) } }
    val secs = ((now - since) / 1000).coerceAtLeast(0)
    Text("%02d:%02d".format(secs / 60, secs % 60), style = Type.Metric)
}

@Composable
private fun EmptyState(connection: Connection) = Box(Modifier.fillMaxSize().padding(Tokens.Xl), contentAlignment = Alignment.Center) {
    GlassCard(Modifier.widthIn(max = Tokens.SidePanelWidth)) {
        val (title, body) = when (connection) {
            Connection.WAITING_PERMISSION -> "Permita o acesso à placa" to "Aceite o pedido de permissão USB para exibir o sinal."
            Connection.CONNECTING -> "Conectando…" to "Negociando resolução com a placa de captura."
            else -> "Conecte a placa de captura" to "Ligue o cabo HDMI na placa e a placa no aparelho via USB-OTG."
        }
        SignalRing(spinning = connection == Connection.CONNECTING)
        Text(title, style = Type.Title)
        Text(body, style = Type.Body.copy(color = Tokens.TextSecondary))
    }
}

@Composable
private fun NoticeCard(notice: Notice, detail: String?, onDismiss: () -> Unit) {
    val (text, color) = when (notice) {
        Notice.RECORDING_SAVED -> "Gravação salva em Filmes/ScreenMirror" to Tokens.Live
        Notice.RECORDING_FAILED -> "Não foi possível gravar nesta resolução" to Tokens.Record
        Notice.LOW_STORAGE -> "Pouco espaço livre (mínimo 500 MB)" to Tokens.Warning
        Notice.SIGNAL_LOST -> "Sinal perdido" to Tokens.Warning
        Notice.NO_SUPPORTED_FORMAT -> "A placa usa um formato de vídeo ainda não suportado" to Tokens.Warning
        Notice.OPEN_FAILED -> "Não foi possível abrir a placa" to Tokens.Record
        Notice.MODE_FAILED -> "A placa recusou essa resolução/fps" to Tokens.Warning
        Notice.PERMISSION_DENIED -> "Permissão negada — reconecte a placa para tentar de novo" to Tokens.Warning
        Notice.FPS_ADJUSTED -> "A placa não aceitou essa taxa de quadros" to Tokens.Warning
    }
    val interaction = remember { MutableInteractionSource() }
    Pill(
        Modifier
            .widthIn(max = Tokens.SidePanelWidth)
            .defaultMinSize(minHeight = Tokens.Touch)
            .then(focusRing(interaction, RoundedCornerShape(Tokens.RadiusChip))) // border draws over the Pill's own fill
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClickLabel = "Dispensar", onClick = onDismiss),
    ) {
        PulsingDot(color, pulsing = false)
        Column {
            Text(text, style = Type.Body)
            detail?.let { Text(it, style = Type.Caption, maxLines = 2, overflow = TextOverflow.Ellipsis) }
        }
    }
}

@Composable
private fun SettingsPanel(s: UiState, c: MonitorController, modifier: Modifier, onClose: () -> Unit) {
    val firstControl = remember { FocusRequester() }
    LaunchedEffect(Unit) { firstControl.requestFocus() } // CA-05: D-pad lands inside the panel
    var licenses by remember { mutableStateOf(false) }
    if (licenses) LicensesPanel { licenses = false }
    GlassCard(modifier.verticalScroll(rememberScrollState())) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Ajustes", style = Type.Title, modifier = Modifier.weight(1f))
            RoundButton("Fechar ajustes", onClick = onClose, modifier = Modifier.focusRequester(firstControl)) {
                Icon(Icons.Filled.Close, contentDescription = null, tint = Tokens.TextPrimary)
            }
        }
        val locked = s.recording // RN-04
        if (locked) Text("Pare a gravação para alterar resolução, fps ou áudio", style = Type.Caption.copy(color = Tokens.Warning))

        SectionLabel("Resolução")
        ChipRow {
            val usable = s.modes.filter { it.supported }
            s.modes.sortedWith(
                compareByDescending<VideoMode> { it.supported }.thenByDescending { it.width * it.height }.thenBy { it.format },
            ) // RN-02: MJPEG before YUY2 at the same size
                .distinctBy { Triple(it.label, it.supported, if (it.supported) it.format else null) }
                .forEach { m ->
                    val bothFormats = m.supported && usable.any { it.label == m.label && it.format != m.format }
                    val label = when {
                        !m.supported -> "${m.label} · não suportado"
                        bothFormats && m.format == VideoFormat.YUY2 -> "${m.label} · sem compressão"
                        else -> m.label
                    }
                    OptionChip(label, selected = m == s.mode, enabled = m.supported && !locked) { c.selectMode(m) }
                }
        }

        SectionLabel("Taxa de quadros")
        ChipRow {
            s.mode?.fpsOptions?.forEach { fps ->
                OptionChip("$fps fps", selected = fps == s.fps, enabled = !locked) { c.selectFps(fps) }
            }
        }

        SectionLabel("Tela")
        ChipRow {
            listOf(ScaleMode.FIT to "Ajustar", ScaleMode.FILL to "Preencher", ScaleMode.STRETCH to "Esticar", ScaleMode.ORIGINAL to "1:1")
                .forEach { (mode, label) -> OptionChip(label, selected = s.scale == mode) { c.setScale(mode) } }
        }

        SectionLabel("Áudio")
        // One toggleable Row: TalkBack reads "Som da placa, chave" once; the Switch is display-only.
        val audioInteraction = remember { MutableInteractionSource() }
        Row(
            Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = Tokens.Touch)
                .then(focusRing(audioInteraction, RoundedCornerShape(Tokens.RadiusChip)))
                .toggleable(
                    value = s.audioOn, interactionSource = audioInteraction, indication = null,
                    enabled = !locked, role = Role.Switch, onValueChange = c::setAudioOn,
                )
                .padding(horizontal = Tokens.Xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Som da placa", style = Type.Body, modifier = Modifier.weight(1f))
            Switch(
                checked = s.audioOn,
                onCheckedChange = null,
                enabled = !locked,
                colors = SwitchDefaults.colors(checkedTrackColor = Tokens.Accent, checkedThumbColor = Tokens.TextPrimary),
            )
        }
        audioStatus(s.audio)?.let { Text(it, style = Type.Caption.copy(color = Tokens.Warning)) }
        if (s.audioOn && s.audio != AudioMonitor.Result.STARTED) s.audioError?.let { Text(it, style = Type.Caption) } // for bug reports
        if (s.audio == AudioMonitor.Result.STARTED) AudioLevel(s.audioInput, s.audioLevel)
        val sliderInteraction = remember { MutableInteractionSource() }
        Slider(
            value = s.volume,
            onValueChange = c::setVolume,
            enabled = s.audioOn,
            colors = SliderDefaults.colors(thumbColor = Tokens.AccentAlt, activeTrackColor = Tokens.Accent),
            interactionSource = sliderInteraction,
            modifier = Modifier.then(focusRing(sliderInteraction, RoundedCornerShape(Tokens.RadiusChip)))
                .semantics { contentDescription = "Volume" },
        )

        SectionLabel("Sobre")
        Text("${stringResource(R.string.app_name)} ${appVersion()}", style = Type.Body)
        ListButton("Licenças de código aberto") { licenses = true }
        Spacer(Modifier.heightIn(min = Tokens.Xs))
    }
}

// getPackageInfo(String, Int) is deprecated on API 33+ but still correct; our own package never throws.
@Suppress("DEPRECATION")
@Composable
private fun appVersion(): String {
    val context = LocalContext.current
    return remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "" }
}

private fun audioStatus(result: AudioMonitor.Result?) = when (result) {
    AudioMonitor.Result.NO_PERMISSION -> "Sem permissão de microfone — o vídeo segue funcionando"
    AudioMonitor.Result.NO_DEVICE -> "A placa não expôs entrada de áudio"
    AudioMonitor.Result.FAILED -> "Falha ao iniciar o áudio"
    else -> null
}

@Composable
private fun ChipRow(content: @Composable () -> Unit) = Row(
    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
    horizontalArrangement = Arrangement.spacedBy(Tokens.Sm),
) { content() }

/** Live input meter: tells "no audio arriving" apart from "arriving but not audible". */
@Composable
private fun AudioLevel(input: String?, level: Float) {
    val name = input ?: "USB"
    val text = when {
        level < 0f -> "Conectando ao áudio…" // no reading yet
        level > Tokens.SilenceLevel -> "Recebendo áudio de $name"
        else -> "Conectado a $name — sem som chegando"
    }
    Text(text, style = Type.Caption)
    Box(
        Modifier.fillMaxWidth().height(Tokens.MeterHeight).clip(RoundedCornerShape(Tokens.MeterHeight))
            .background(Tokens.SurfaceStroke),
    ) {
        Box(
            Modifier.fillMaxWidth(level.coerceIn(0f, 1f)).height(Tokens.MeterHeight)
                .clip(RoundedCornerShape(Tokens.MeterHeight)).background(Tokens.Gradient),
        )
    }
}
