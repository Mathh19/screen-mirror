package io.screenmirror.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import io.screenmirror.R
import io.screenmirror.app.MonitorController
import io.screenmirror.app.UiState
import io.screenmirror.domain.AUDIO_BITRATE
import io.screenmirror.domain.Guides
import io.screenmirror.domain.Orientation
import io.screenmirror.domain.Preset
import io.screenmirror.domain.PresetMode
import io.screenmirror.domain.REPLAY_SECONDS
import io.screenmirror.domain.ScaleMode
import io.screenmirror.domain.VideoFormat
import io.screenmirror.domain.VideoMode
import io.screenmirror.domain.recordingSecondsLeft
import io.screenmirror.domain.scaleBounds
import io.screenmirror.domain.videoBitrate
import io.screenmirror.media.AudioMonitor
import io.screenmirror.media.Recorder
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val ChipShape = RoundedCornerShape(Tokens.RadiusChip)
private val CardShape = RoundedCornerShape(Tokens.RadiusCard)

/**
 * §4.10: Ajustes → [recording notice] → QUALIDADE → TAMANHO DA IMAGEM (+ girar/espelhar) → GUIAS → SOM (+ atraso) →
 * GRAVAÇÕES → Sobre a placa → footer.
 * [sheet] = bottom sheet (< 600dp) with a handle; else the full-height side panel.
 */
@Composable
internal fun SettingsPanel(
    s: UiState,
    c: MonitorController,
    presets: List<PresetMode>,
    sheet: Boolean,
    modifier: Modifier,
    onOpenLast: () -> Unit,
    onClose: () -> Unit,
) {
    val locked = s.recording // RN-04
    val current = presets.firstOrNull { it.mode == s.mode && it.fps == s.fps }
    var advanced by remember { mutableStateOf(current == null) } // a custom mode is only visible in Avançado
    var licenses by remember { mutableStateOf(false) }
    if (licenses) LicensesPanel { licenses = false }
    var about by remember { mutableStateOf(false) }
    val card = s.card
    if (about && card != null) AboutCardPanel(card, s.modes, s.audio == AudioMonitor.Result.STARTED) { about = false }
    LaunchedEffect(card) { if (card == null) about = false } // §12.6: unplugging the card closes it
    // CA-05: D-pad lands on the 1st enabled control (presets are disabled while recording).
    val firstControl = remember { FocusRequester() }
    val focusPreset = !locked && presets.isNotEmpty()
    LaunchedEffect(Unit) { firstControl.requestFocus() }

    val shape = if (sheet) RoundedCornerShape(topStart = Tokens.RadiusSheet, topEnd = Tokens.RadiusSheet) else RectangleShape
    val insets = if (sheet) WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom else WindowInsetsSides.Vertical + WindowInsetsSides.End
    Column(modifier.clip(shape).background(Tokens.SurfacePanel).border(Tokens.Stroke, Tokens.Border, shape)) {
        if (sheet) {
            Box(
                Modifier.align(Alignment.CenterHorizontally).padding(top = Tokens.Sm)
                    .size(Tokens.SheetHandleWidth, Tokens.SheetHandleHeight).clip(CircleShape).background(Tokens.BarOff),
            )
        }
        Column(
            Modifier.verticalScroll(rememberScrollState()).windowInsetsPadding(WindowInsets.safeDrawing.only(insets)).padding(Tokens.Lg),
            verticalArrangement = Arrangement.spacedBy(Tokens.Md),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Ajustes", style = Type.Title, modifier = Modifier.weight(1f))
                RoundButton("Fechar ajustes", onClick = onClose, size = Tokens.Touch) {
                    Icon(Icons.Filled.Close, contentDescription = null, tint = Tokens.Text, modifier = Modifier.size(Tokens.IconSmall))
                }
            }
            if (locked) {
                Text(
                    "Pare a gravação para alterar qualidade, som, replay ou girar a imagem.", style = Type.Body,
                    modifier = Modifier.fillMaxWidth().clip(CardShape).background(Tokens.WarningFill)
                        .border(Tokens.Stroke, Tokens.WarningBorder, CardShape).padding(Tokens.Md),
                )
            }

            Section("Qualidade")
            presets.forEachIndexed { i, p ->
                val focus = if (i == 0 && focusPreset) Modifier.focusRequester(firstControl) else Modifier
                PresetCard(p, selected = p == current, enabled = !locked, modifier = focus) { c.selectMode(p.mode, p.fps) }
            }
            if (current == null) s.mode?.let { Text("Personalizado: ${it.label} · ${s.fps} fps", style = Type.Caption) }
            AdvancedToggle(advanced, if (focusPreset) Modifier else Modifier.focusRequester(firstControl)) { advanced = !advanced }
            // ponytail: no "Aplicando…" chip state (§4.7) — the controller has no pending-mode flag; the pill shows the new mode once applied.
            if (advanced) AdvancedOptions(s, c, locked)

            Section("Tamanho da imagem")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Tokens.Sm)) {
                ScaleMode.entries.forEach { mode ->
                    ScaleOption(mode, selected = s.scale == mode, Modifier.weight(1f)) { c.setScale(mode) }
                }
            }
            Text(scaleDescription(s.scale), style = Type.Caption)
            OrientationRow(s.orientation, enabled = !locked, onChange = c::setOrientation)
            Text("Girar e espelhar também valem para a gravação.", style = Type.Caption)

            Section("Guias")
            Guides.entries.chunked(2).forEach { row -> // §12.3: single choice, 2 columns, free while recording
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Tokens.Sm)) {
                    row.forEach { g -> OptionChip(guidesLabel(g), selected = s.guides == g, Modifier.weight(1f)) { c.setGuides(g) } }
                }
            }
            Text("Só aparecem na tela; não vão para a gravação.", style = Type.Caption)

            Section("Som")
            SwitchRow("Som da placa", s.audioOn, enabled = !locked, onChange = c::setAudioOn)
            val (status, dot) = soundStatus(s.audioOn, s.audio, s.audioLevel, s.audioInput, s.muted)
            StatusLine(status, dot)
            if (s.audioOn && s.audio != AudioMonitor.Result.STARTED) s.audioError?.let { Text(it, style = Type.Technical, maxLines = 2, overflow = TextOverflow.Ellipsis) } // for bug reports
            if (s.audioOn && s.audio == AudioMonitor.Result.STARTED) SoundMeter(s.audioLevel)
            VolumeRow(s.volume, enabled = s.audioOn, onChange = c::setVolume)
            AudioDelayRow(s.audioDelayMs, enabled = s.audioOn && s.audio != AudioMonitor.Result.NO_DEVICE, onChange = c::setAudioDelay)

            Section("Gravações")
            RecordingsRow(s.lastRecording != null, onOpenLast)
            ReplayOptions(s, enabled = !locked, onChange = c::setReplay) // BUG-04: locked like RN-04, it changes the encoder
            if (card != null) ListButton("Sobre a placa") { about = true } // works while recording (§12.6)

            Column(Modifier.padding(top = Tokens.Sm)) {
                Text("${stringResource(R.string.app_name)} ${appVersion()}", style = Type.Caption)
                TextAction("Licenças de código aberto", Tokens.VioletText) { licenses = true }
            }
        }
    }
}

@Composable
private fun Section(title: String) = Box(Modifier.padding(top = Tokens.Sm)) { SectionLabel(title) }

// ---- quality (§4.6, §4.7) ------------------------------------------------------------------------

internal fun presetName(p: Preset) = when (p) {
    Preset.LOW_LATENCY -> "Menor atraso"
    Preset.BALANCED -> "Equilibrado"
    Preset.BEST_QUALITY -> "Melhor qualidade"
}

private fun presetPurpose(p: Preset) = when (p) {
    Preset.LOW_LATENCY -> "ideal para jogos"
    Preset.BALANCED -> "uso geral"
    Preset.BEST_QUALITY -> "mais nítido"
}

private fun presetIcon(p: Preset): ImageVector = when (p) {
    Preset.LOW_LATENCY -> AppIcons.Bolt
    Preset.BALANCED -> Icons.Filled.ThumbUp
    Preset.BEST_QUALITY -> AppIcons.Hd
}

/** §4.6 radio card: 40dp icon | name + "resolução · fps · finalidade" | 24dp radio. */
@Composable
private fun PresetCard(p: PresetMode, selected: Boolean, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val fill = if (selected) Modifier.background(Tokens.PresetSelected).border(Tokens.Stroke, Tokens.Violet, CardShape)
    else selectionFill(false, interaction, CardShape)
    val accent = if (selected) Tokens.Mint else Tokens.Text
    Row(
        modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = Tokens.PresetMinHeight)
            .alpha(if (enabled) 1f else Tokens.DisabledAlpha)
            .then(focusRing(interaction, CardShape))
            .clip(CardShape)
            .then(fill)
            .selectable(selected, enabled = enabled, role = Role.RadioButton, interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = Tokens.Md, vertical = Tokens.Sm),
        horizontalArrangement = Arrangement.spacedBy(Tokens.Md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(Tokens.IconBox), contentAlignment = Alignment.Center) { Icon(presetIcon(p.preset), contentDescription = null, tint = accent) }
        Column(Modifier.weight(1f)) {
            Text(presetName(p.preset), style = Type.Item)
            Text("${p.mode.label} · ${p.fps} fps · ${presetPurpose(p.preset)}", style = Type.Caption)
        }
        Box(
            Modifier.size(Tokens.Radio).border(Tokens.RadioStroke, if (selected) Tokens.Mint else Tokens.TextSecondary, CircleShape),
            contentAlignment = Alignment.Center,
        ) { if (selected) Box(Modifier.size(Tokens.RadioDot).clip(CircleShape).background(Tokens.Mint)) }
    }
}

@Composable
private fun AdvancedToggle(open: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val turn by animateFloatAsState(if (open) HALF_TURN else 0f, tween(Tokens.ChipMs), label = "chevron")
    Row(
        modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = Tokens.Touch)
            .then(focusRing(interaction, ChipShape))
            .clip(ChipShape)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .semantics { stateDescription = if (open) "aberto" else "fechado" }
            .padding(horizontal = Tokens.Xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Avançado", style = Type.Item)
            Text("Escolher resolução e taxa de quadros", style = Type.Caption)
        }
        Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null, tint = Tokens.Text, modifier = Modifier.rotate(turn))
    }
}

private const val HALF_TURN = 180f

@OptIn(ExperimentalLayoutApi::class) // FlowRow: stable enough in foundation 1.7, the API only lacks overflow handling
@Composable
private fun AdvancedOptions(s: UiState, c: MonitorController, locked: Boolean) {
    SectionLabel("Resolução")
    // §4.7: 2-column grid, no hidden horizontal scroll.
    resolutionOptions(s.modes).chunked(2).forEach { row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Tokens.Sm)) {
            row.forEach { (m, suffix) ->
                OptionChip(m.label, selected = m == s.mode, Modifier.weight(1f), suffix, enabled = m.supported && !locked) { c.selectMode(m) }
            }
            if (row.size == 1) Spacer(Modifier.weight(1f))
        }
    }
    SectionLabel("Taxa de quadros")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Tokens.Sm), verticalArrangement = Arrangement.spacedBy(Tokens.Sm)) {
        s.mode?.fpsOptions?.forEach { fps ->
            OptionChip("$fps fps", selected = fps == s.fps, enabled = !locked, minWidth = Tokens.ChipMinWidth) { c.selectFps(fps) }
        }
    }
}

/**
 * §11: supported sizes largest first, then the unsupported ones. A size offered in MJPEG and YUY2 shows MJPEG first
 * (plain label) and YUY2 with "sem compressão"; an unsupported format is listed only for sizes we can't show at all.
 */
internal fun resolutionOptions(modes: List<VideoMode>): List<Pair<VideoMode, String?>> {
    val usable = modes.filter { it.supported }
    return modes
        .filter { m -> m.supported || usable.none { it.label == m.label } }
        .sortedWith(compareByDescending<VideoMode> { it.supported }.thenByDescending { it.pixels }.thenBy { it.format })
        .distinctBy { Triple(it.label, it.supported, if (it.supported) it.format else null) }
        .map { m ->
            val bothFormats = m.supported && usable.any { it.label == m.label && it.format != m.format }
            m to when {
                !m.supported -> "não suportado"
                bothFormats && m.format == VideoFormat.YUY2 -> "sem compressão"
                else -> null
            }
        }
}

// ---- image size (§4.8) ---------------------------------------------------------------------------

internal fun scaleLabel(mode: ScaleMode) = when (mode) {
    ScaleMode.FIT -> "Ajustar"
    ScaleMode.FILL -> "Preencher"
    ScaleMode.STRETCH -> "Esticar"
    ScaleMode.ORIGINAL -> "1:1"
}

private fun scaleDescription(mode: ScaleMode) = when (mode) {
    ScaleMode.FIT -> "Imagem inteira, com faixas pretas se preciso."
    ScaleMode.FILL -> "Ocupa a tela toda; corta as bordas."
    ScaleMode.STRETCH -> "Ocupa a tela toda; distorce a imagem."
    ScaleMode.ORIGINAL -> "Um pixel da placa = um pixel da tela."
}

/** A 40×28 screen with the image drawn where [scaleBounds] puts it; Preencher shows the cropped overflow faded. */
@Composable
private fun ScaleOption(mode: ScaleMode, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier
            .defaultMinSize(minHeight = Tokens.Touch)
            .then(focusRing(interaction, ChipShape))
            .clip(ChipShape)
            .then(selectionFill(selected, interaction))
            .selectable(selected, role = Role.RadioButton, interactionSource = interaction, indication = null, onClick = onClick)
            .padding(vertical = Tokens.Md),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Tokens.Sm),
    ) {
        Canvas(Modifier.size(Tokens.ScaleFrameWidth, Tokens.ScaleFrameHeight)) { // decorative: the label names it
            val b = scaleBounds(
                mode, Tokens.ScaleImageWidth.roundToPx(), Tokens.ScaleImageHeight.roundToPx(), size.width.roundToInt(), size.height.roundToInt(),
            )
            val topLeft = Offset(b.left, b.top)
            val image = Size(b.right - b.left, b.bottom - b.top)
            if (mode == ScaleMode.FILL) drawRect(Tokens.GradientSignal, topLeft, image, alpha = Tokens.ScaleOverflowAlpha)
            clipRect { drawRect(Tokens.GradientSignal, topLeft, image) }
            drawRect(if (selected) Tokens.Text else Tokens.TextSecondary, style = Stroke(Tokens.ScaleFrameStroke.toPx()))
        }
        Text(scaleLabel(mode), style = Type.Caption.copy(color = if (selected) Tokens.Text else Tokens.TextSecondary), maxLines = 1)
    }
}

/**
 * §12.1: three independent on/off chips in equal columns; they change the recording, so recording locks them.
 * Three columns of a 360dp sheet leave ~100dp each: tighter side padding so "Espelhar" fits at +30 % font.
 */
@Composable
private fun OrientationRow(o: Orientation, enabled: Boolean, onChange: (Orientation) -> Unit) =
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(Tokens.Sm)) {
        val chip = Modifier.weight(1f).fillMaxHeight() // a 2-line label grows all three alike
        val pad = Tokens.Xs
        OptionChip("Girar 180°", o.rotate180, chip, enabled = enabled, toggle = true, description = "Girar 180 graus", horizontalPadding = pad) {
            onChange(o.copy(rotate180 = !o.rotate180))
        }
        OptionChip("Espelhar ↔", o.mirrorH, chip, enabled = enabled, toggle = true, description = "Espelhar na horizontal", horizontalPadding = pad) {
            onChange(o.copy(mirrorH = !o.mirrorH))
        }
        OptionChip("Espelhar ↕", o.mirrorV, chip, enabled = enabled, toggle = true, description = "Espelhar na vertical", horizontalPadding = pad) {
            onChange(o.copy(mirrorV = !o.mirrorV))
        }
    }

private fun guidesLabel(g: Guides) = when (g) {
    Guides.NONE -> "Nenhuma"
    Guides.THIRDS -> "Terços"
    Guides.GRID -> "Grade"
    Guides.SAFE_AREA -> "Área segura"
}

// ---- sound (§4.9, §7.4) --------------------------------------------------------------------------

/** §7.4 status line and its dot color (null = no dot). */
internal fun soundStatus(on: Boolean, result: AudioMonitor.Result?, level: Float, input: String?, muted: Boolean = false): Pair<String, Color?> {
    val card = input ?: "USB"
    return when {
        !on -> "Desligado. O vídeo continua normal." to null
        result == AudioMonitor.Result.NO_PERMISSION -> "Sem permissão de microfone. O vídeo continua normal." to Tokens.Yellow
        result == AudioMonitor.Result.NO_DEVICE -> "Esta placa não envia som" to Tokens.TextSecondary
        result == AudioMonitor.Result.FAILED -> "Não foi possível iniciar o som" to Tokens.Red
        result == AudioMonitor.Result.STARTED && muted -> "Silenciado. A gravação continua com som." to null // §13.2
        result == null || level < 0f -> "Conectando ao som da placa…" to Tokens.TextSecondary // no reading yet
        level > Tokens.SilenceLevel -> "Recebendo áudio de $card" to Tokens.Mint
        else -> "Conectado a $card, mas nenhum som está chegando" to Tokens.Yellow
    }
}

@Composable
private fun StatusLine(text: String, dot: Color?) = Row(horizontalArrangement = Arrangement.spacedBy(Tokens.Sm), verticalAlignment = Alignment.CenterVertically) {
    dot?.let { Box(Modifier.size(Tokens.NoticeDot).clip(CircleShape).background(it)) }
    // 2 lines, not 1: the longest fixed messages already wrap on a 360dp phone; the name is capped at the source.
    Text(text, style = Type.Caption, maxLines = 2, overflow = TextOverflow.Ellipsis)
}

/** One toggleable row: TalkBack reads "Som da placa, chave" once; the switch is drawn only. */
@Composable
private fun SwitchRow(label: String, on: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = Tokens.Touch)
            .then(focusRing(interaction, ChipShape))
            .clip(ChipShape)
            .toggleable(value = on, interactionSource = interaction, indication = null, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .padding(start = Tokens.Xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = Type.Item, modifier = Modifier.weight(1f))
        SoundSwitch(on, Modifier.alpha(if (enabled) 1f else Tokens.DisabledAlpha))
    }
}

/** §4.9: 52×32 track (on = signal gradient + white thumb; off = #3A3748 + secondary thumb) in a 64×48 target. */
@Composable
private fun SoundSwitch(on: Boolean, modifier: Modifier) = Box(modifier.size(Tokens.SwitchTargetWidth, Tokens.Touch), contentAlignment = Alignment.Center) {
    val thumb by animateDpAsState(if (on) Tokens.SwitchThumbOn else Tokens.SwitchThumbOff, tween(Tokens.ChipMs), label = "thumb")
    val offCenter = Tokens.SwitchThumbInset + Tokens.SwitchThumbOn / 2
    val center by animateDpAsState(if (on) Tokens.SwitchTrackWidth - offCenter else offCenter, tween(Tokens.ChipMs), label = "thumbX")
    val track = if (on) Modifier.background(Tokens.GradientSignal) else Modifier.background(Tokens.SwitchOff)
    Box(Modifier.size(Tokens.SwitchTrackWidth, Tokens.SwitchTrackHeight).clip(CircleShape).then(track), contentAlignment = Alignment.CenterStart) {
        Box(Modifier.offset { IntOffset((center - thumb / 2).roundToPx(), 0) }.size(thumb).clip(CircleShape).background(if (on) Tokens.Text else Tokens.TextSecondary))
    }
}

/** §4.9 meter: 6dp bar, gradient fill proportional to the level, 120ms linear. */
@Composable
private fun SoundMeter(level: Float) {
    val shown by animateFloatAsState(level.coerceIn(0f, 1f), tween(Tokens.MeterMs, easing = LinearEasing), label = "meter")
    Box(
        Modifier.fillMaxWidth().height(Tokens.MeterHeight).clip(CircleShape).background(Tokens.BarOff)
            .semantics { contentDescription = "Nível do som" },
    ) {
        Box(Modifier.fillMaxWidth(shown).height(Tokens.MeterHeight).clip(CircleShape).background(Tokens.GradientSignal))
    }
}

/** §4.9 volume: 4dp gradient track, 20dp white thumb, 48dp touch area, % on the right. Free while recording. */
@Composable
private fun VolumeRow(volume: Float, enabled: Boolean, onChange: (Float) -> Unit) = Row(
    Modifier.fillMaxWidth().alpha(if (enabled) 1f else Tokens.DisabledAlpha),
    horizontalArrangement = Arrangement.spacedBy(Tokens.Md),
    verticalAlignment = Alignment.CenterVertically,
) {
    SignalSlider(volume, onChange, enabled, Modifier.weight(1f).semantics { contentDescription = "Volume" })
    Text("${(volume * PERCENT).roundToInt()}%", style = Type.Chip)
}

/** §12.5: "Atraso do som" + value, the §4.9 slider in 10 ms steps, caption. Free while recording (playback only). */
@Composable
private fun AudioDelayRow(ms: Int, enabled: Boolean, onChange: (Int) -> Unit) = Column(
    Modifier.fillMaxWidth().alpha(if (enabled) 1f else Tokens.DisabledAlpha),
) {
    Row(Modifier.padding(start = Tokens.Xs), verticalAlignment = Alignment.CenterVertically) {
        Text("Atraso do som", style = Type.Item, modifier = Modifier.weight(1f))
        Text(audioDelayLabel(ms), style = Type.Chip)
    }
    val max = Tokens.AudioDelayMaxMs
    val step = Tokens.AudioDelayStepMs
    SignalSlider(
        value = ms.toFloat(),
        onChange = { onChange((it / step).roundToInt() * step) },
        enabled = enabled,
        modifier = Modifier.fillMaxWidth().semantics {
            contentDescription = "Atraso do som"
            stateDescription = if (ms == 0) "Sem atraso" else "$ms milissegundos"
        },
        range = 0f..max.toFloat(),
        steps = max / step - 1, // intermediate positions: 0..300 by 10 = 31 positions
    )
    Text("Se o som chegar antes da imagem, atrase até os dois baterem.", style = Type.Caption)
}

internal fun audioDelayLabel(ms: Int) = if (ms == 0) "Sem atraso" else "+$ms ms"

/** §4.9 slider: 4dp gradient track, 20dp white thumb, 48dp touch area. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SignalSlider(
    value: Float,
    onChange: (Float) -> Unit,
    enabled: Boolean,
    modifier: Modifier,
    range: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
) {
    val interaction = remember { MutableInteractionSource() }
    Slider(
        value = value,
        onValueChange = onChange,
        enabled = enabled,
        valueRange = range,
        steps = steps,
        interactionSource = interaction,
        modifier = modifier.then(focusRing(interaction, ChipShape)),
        thumb = { Box(Modifier.size(Tokens.SliderThumb).clip(CircleShape).background(Tokens.Text)) },
        track = { state ->
            val fill = (state.value - range.start) / (range.endInclusive - range.start)
            Box(Modifier.fillMaxWidth().height(Tokens.SliderTrack).clip(CircleShape).background(Tokens.BarOff)) {
                Box(Modifier.fillMaxWidth(fill.coerceIn(0f, 1f)).height(Tokens.SliderTrack).background(Tokens.GradientSignal))
            }
        },
    )
}

internal const val PERCENT = 100

// ---- recordings (§7.3) ---------------------------------------------------------------------------

private const val BYTES_PER_GB = 1_000_000_000L // SI, like Android's storage settings
private const val BYTES_PER_TENTH_GB = BYTES_PER_GB / 10
private const val SECONDS_PER_HOUR = 3_600L
// Estimate at 1080p60, the heaviest common mode, so the promise holds for any preset.
private val BITRATE_1080P = videoBitrate(1920, 1080, 60) + AUDIO_BITRATE

/** "{n} GB livres · cerca de {h} h em 1080p"; one decimal (rounded down) below 10 GB so 0,5 GB isn't "0 GB" (BUG-05). */
internal fun storageText(freeBytes: Long): String {
    val hours = recordingSecondsLeft(freeBytes, BITRATE_1080P) / SECONDS_PER_HOUR
    val time = if (hours >= 1) "cerca de $hours h" else "menos de 1 h"
    val tenths = freeBytes.coerceAtLeast(0) / BYTES_PER_TENTH_GB
    val gb = if (tenths < 100) "${tenths / 10},${tenths % 10}" else "${tenths / 10}"
    return "$gb GB livres · $time em 1080p"
}

/** Filmes/ScreenMirror + free space; "Abrir" opens the last recording and is hidden without one (§11). */
@Composable
private fun RecordingsRow(hasLast: Boolean, onOpenLast: () -> Unit) {
    val free by produceState<Long?>(null) { value = withContext(Dispatchers.IO) { runCatching { Recorder.freeBytes() }.getOrNull() } }
    Row(horizontalArrangement = Arrangement.spacedBy(Tokens.Md), verticalAlignment = Alignment.CenterVertically) {
        Icon(AppIcons.Folder, contentDescription = null, tint = Tokens.VioletText)
        Column(Modifier.weight(1f)) {
            Text("Filmes/ScreenMirror", style = Type.Item)
            free?.let { Text(storageText(it), style = Type.Caption) }
        }
        if (hasLast) TextAction("Abrir", Tokens.VioletText, onOpenLast)
    }
}

/** §13.5 chips: "30 s" · "1 min" · "2 min". */
internal fun replayDurationLabel(seconds: Int) =
    if (seconds % SECONDS_PER_MINUTE == 0) "${seconds / SECONDS_PER_MINUTE} min" else "$seconds s"

/** §13.5 chip contentDescription: "30 segundos" · "1 minuto" · "2 minutos". */
internal fun replayDurationDescription(seconds: Int): String {
    val minutes = seconds / SECONDS_PER_MINUTE
    return when {
        seconds % SECONDS_PER_MINUTE != 0 -> "$seconds segundos"
        minutes == 1 -> "1 minuto"
        else -> "$minutes minutos"
    }
}

/**
 * §13.5 / RN-13: switch + caption, then (on) the 3 durations. Those over the 128 MB ceiling stay visible but disabled
 * so the row doesn't jump between qualities; the marked one is the duration in use. None fits = switch disabled.
 * [enabled] = false while recording: everything stays visible but locked.
 */
@Composable
private fun ReplayOptions(s: UiState, enabled: Boolean, onChange: (Boolean, Int?) -> Unit) {
    val fits = s.replayDurations.isNotEmpty()
    SwitchRow("Replay instantâneo", s.replayOn, enabled = fits && enabled) { onChange(it, null) }
    Text("Guarda os últimos instantes para você salvar depois. Gasta mais bateria e esquenta o aparelho.", style = Type.Caption)
    if (!fits) {
        Text("O replay não cabe na memória nesta qualidade.", style = Type.Caption)
        return
    }
    if (!s.replayOn) return
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Tokens.Sm)) {
        REPLAY_SECONDS.forEach { seconds ->
            OptionChip(
                replayDurationLabel(seconds), selected = s.replaySeconds == seconds, Modifier.weight(1f),
                enabled = enabled && seconds in s.replayDurations, description = replayDurationDescription(seconds),
            ) { onChange(true, seconds) }
        }
    }
    if (s.replayDurations.size < REPLAY_SECONDS.size) {
        Text("Na qualidade atual, cabe até ${replayDurationLabel(s.replayDurations.last())}.", style = Type.Caption)
    }
}

// getPackageInfo(String, Int) is deprecated on API 33+ but still correct; our own package never throws.
@Suppress("DEPRECATION")
@Composable
internal fun appVersion(): String {
    val context = LocalContext.current
    return remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "" }
}
