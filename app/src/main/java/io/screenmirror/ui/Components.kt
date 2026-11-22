package io.screenmirror.ui

import android.net.Uri
import android.util.Size as AndroidSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val CardShape = RoundedCornerShape(Tokens.RadiusCard)
private val ChipShape = RoundedCornerShape(Tokens.RadiusChip)

/** Opaque-enough surface for panels and cards (§3.1, 96 %). */
@Composable
fun GlassCard(modifier: Modifier = Modifier, shape: Shape = CardShape, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .clip(shape)
            .background(Tokens.SurfacePanel)
            .border(Tokens.Stroke, Tokens.Border, shape)
            .padding(Tokens.Lg),
        verticalArrangement = Arrangement.spacedBy(Tokens.Sm),
        content = content,
    )
}

@Composable
fun SectionLabel(text: String) = Text(text.uppercase(), style = Type.Label)

/**
 * §3.5 focus: 3dp text-colored ring with 3dp black breathing room, drawn outside the element, only while navigating
 * by keyboard/D-pad. On TV the element also gets the pressed surface behind it and grows to 1.04.
 * Must come before any clip() in the chain, or the ring is clipped away.
 */
@Composable
internal fun focusRing(interaction: InteractionSource, shape: Shape): Modifier {
    val focused by interaction.collectIsFocusedAsState()
    val keyboard = LocalInputModeManager.current.inputMode == InputMode.Keyboard
    if (!focused || !keyboard) return Modifier
    val tv = LocalTv.current
    val grow = if (tv) Modifier.graphicsLayer { scaleX = Tokens.TvFocusScale; scaleY = Tokens.TvFocusScale } else Modifier
    return grow.drawWithCache {
        val gap = Tokens.FocusGapWidth.toPx()
        val ring = Tokens.FocusStroke.toPx()
        val fill = shape.createOutline(size, layoutDirection, this)
        onDrawWithContent {
            if (tv) drawOutline(fill, Tokens.SurfacePressed)
            drawContent()
            outlineAround(shape, gap / 2, gap, Tokens.FocusGap)
            outlineAround(shape, gap + ring / 2, ring, Tokens.Text)
        }
    }
}

private fun DrawScope.outlineAround(shape: Shape, grow: Float, width: Float, color: Color) {
    val outline = shape.createOutline(Size(size.width + 2 * grow, size.height + 2 * grow), layoutDirection, this)
    translate(-grow, -grow) { drawOutline(outline, color, style = Stroke(width)) }
}

@Composable
private fun pressScale(interaction: MutableInteractionSource): Pair<Boolean, Float> {
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) Tokens.PressedScale else 1f, tween(Tokens.ChipMs), label = "press")
    return pressed to scale
}

/**
 * §4.7: 48dp chip, label (14 Bold) with an optional caption suffix under it ("sem compressão", "não suportado").
 * A radio option by default; [toggle] makes it an independent on/off chip (§12.1, `Role.Switch`, "ligado/desligado").
 * The label wraps to 2 centered lines before it ellipsizes, so narrow columns at large font scales stay readable.
 */
@Composable
fun OptionChip(
    text: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    suffix: String? = null,
    enabled: Boolean = true,
    minWidth: Dp = Tokens.Touch,
    toggle: Boolean = false,
    description: String? = null,
    horizontalPadding: Dp = Tokens.Md,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier
            .defaultMinSize(minWidth = minWidth, minHeight = Tokens.Touch)
            .alpha(if (enabled) 1f else Tokens.DisabledAlpha)
            .then(focusRing(interaction, ChipShape))
            .clip(ChipShape)
            .then(selectionFill(selected, interaction))
            .then(
                if (toggle) Modifier.toggleable(selected, interaction, indication = null, enabled = enabled, role = Role.Switch) { onClick() }
                else Modifier.selectable(selected, enabled = enabled, role = Role.RadioButton, interactionSource = interaction, indication = null, onClick = onClick),
            )
            .semantics {
                description?.let { contentDescription = it }
                if (toggle) stateDescription = if (selected) "ligado" else "desligado"
            }
            .padding(horizontal = horizontalPadding, vertical = Tokens.Xs),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(text, style = Type.Chip, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
        suffix?.let { Text(it, style = Type.Caption, maxLines = 1) }
    }
}

/** §3.1 chip surfaces: selected = violet 20 % + violet border; pressed = pressed surface; else surface2 + border. */
@Composable
internal fun selectionFill(selected: Boolean, interaction: MutableInteractionSource, shape: Shape = ChipShape): Modifier {
    val pressed by interaction.collectIsPressedAsState()
    val fill by animateColorAsState(
        when {
            selected -> Tokens.VioletSelected
            pressed -> Tokens.SurfacePressed
            else -> Tokens.Surface2
        },
        tween(Tokens.ChipMs), label = "chip",
    )
    return Modifier.background(fill).border(Tokens.Stroke, if (selected) Tokens.Violet else Tokens.Border, shape)
}

/**
 * §4.3: round overlay button (Ajustes, close). Pressed: 0.94 + pressed surface.
 * [selected] lays the §3.1 selection surface over it (Silenciado, §13.2); disabled = 45 %.
 */
@Composable
fun RoundButton(
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = Tokens.SettingsButton,
    enabled: Boolean = true,
    selected: Boolean = false,
    content: @Composable () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val (pressed, scale) = pressScale(interaction)
    val selection = if (selected) Modifier.background(Tokens.VioletSelected).border(Tokens.Stroke, Tokens.Violet, CircleShape) else Modifier
    Box(
        modifier
            .size(size)
            .alpha(if (enabled) 1f else Tokens.DisabledAlpha)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .then(focusRing(interaction, CircleShape))
            .clip(CircleShape)
            .background(if (pressed) Tokens.SurfacePressed else Tokens.Surface)
            .border(Tokens.Stroke, Tokens.Border, CircleShape)
            .then(selection)
            .clickable(enabled = enabled, interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** Full-width text action (e.g. "Licenças de código aberto"). */
@Composable
fun ListButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = Tokens.Touch)
            .then(focusRing(interaction, ChipShape))
            .clip(ChipShape)
            .border(Tokens.Stroke, Tokens.Border, ChipShape)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = Tokens.Md),
        contentAlignment = Alignment.CenterStart,
    ) { Text(text, style = Type.Body) }
}

/** Inline text action inside a notice (e.g. "Abrir"), 48dp target. */
@Composable
fun TextAction(text: String, color: Color, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier
            .defaultMinSize(minWidth = Tokens.Touch, minHeight = Tokens.Touch)
            .then(focusRing(interaction, ChipShape))
            .clip(ChipShape)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = Tokens.Sm),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = Type.Item.copy(color = color)) }
}

/**
 * §4.4: idle = 52dp red dot, recording = 24dp red square (160ms morph), pressed = 0.94 + darker core,
 * saving = spinning arc ring + core at 40 %, disabled = 45 %.
 */
@Composable
fun RecordButton(recording: Boolean, saving: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val (pressed, scale) = pressScale(interaction)
    val core by animateDpAsState(if (recording) Tokens.RecordSquare else Tokens.RecordDot, tween(Tokens.MorphMs), label = "core")
    val radius by animateDpAsState(if (recording) Tokens.RecordSquareRadius else Tokens.RecordDot / 2, tween(Tokens.MorphMs), label = "radius")
    val arcStart = if (saving) spinDegrees() else 0f
    Box(
        Modifier
            .requiredSize(Tokens.RecordButton) // never squeezed by a tight row
            .alpha(if (enabled) 1f else Tokens.DisabledAlpha)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .then(focusRing(interaction, CircleShape))
            .clip(CircleShape)
            .background(Tokens.RecordFill)
            .drawBehind {
                val stroke = Tokens.RecordRingStroke.toPx()
                val inset = stroke / 2
                drawArc(
                    Tokens.RecordRing, startAngle = arcStart, sweepAngle = if (saving) SAVING_SWEEP else FULL_SWEEP, useCenter = false,
                    topLeft = Offset(inset, inset), size = Size(size.width - stroke, size.height - stroke),
                    style = Stroke(stroke, cap = StrokeCap.Round),
                )
            }
            // Saving keeps it enabled (focusable) so D-pad focus isn't lost; the tap is ignored instead.
            .clickable(enabled = enabled, interactionSource = interaction, indication = null, role = Role.Button) { if (!saving) onClick() }
            .semantics {
                contentDescription = if (recording) "Parar gravação" else "Gravar"
                if (!enabled) stateDescription = "aguarde"
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(core).alpha(if (saving) Tokens.SavingAlpha else 1f).clip(RoundedCornerShape(radius))
                .background(if (pressed) Tokens.RedPressed else Tokens.Red),
        )
    }
}

private const val FULL_SWEEP = 360f
private const val SAVING_SWEEP = 270f

@Composable
private fun spinDegrees(): Float = rememberInfiniteTransition(label = "spin")
    .animateFloat(0f, FULL_SWEEP, infiniteRepeatable(tween(Tokens.SpinMs, easing = LinearEasing)), label = "deg").value

/** §13.5 "0:42" inside the replay button. */
internal fun replayClock(seconds: Int) = "%d:%02d".format(seconds / SECONDS_PER_MINUTE, seconds % SECONDS_PER_MINUTE)

/** §13.5 stateDescription: "últimos 42 segundos" · "últimos 2 minutos" · "vazio" · "salvando". */
internal fun replayStateText(seconds: Int, saving: Boolean): String = when {
    saving -> "salvando"
    seconds <= 0 -> "vazio"
    seconds == SECONDS_PER_MINUTE -> "último minuto"
    seconds % SECONDS_PER_MINUTE == 0 -> "últimos ${seconds / SECONDS_PER_MINUTE} minutos"
    seconds == 1 -> "último segundo"
    else -> "últimos $seconds segundos"
}

internal const val SECONDS_PER_MINUTE = 60

/**
 * §13.5: 56dp round button (like Ajustes) with the replay icon over the buffered time; a gradient ring fills as the
 * buffer fills. Empty = disabled; saving = spinning arc, core at 40 %, taps ignored (still focusable, like Gravar).
 */
@Composable
fun ReplayButton(seconds: Int, duration: Int, saving: Boolean, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val (pressed, scale) = pressScale(interaction)
    val shown = seconds.coerceIn(0, duration.coerceAtLeast(0)) // the ring trims by whole GOPs, so it can run ~1 s over
    val enabled = shown > 0 || saving
    val fill = if (duration > 0) shown / duration.toFloat() else 0f
    val arcStart = if (saving) spinDegrees() else RING_TOP
    Box(
        Modifier
            .requiredSize(Tokens.SettingsButton)
            .alpha(if (enabled) 1f else Tokens.DisabledAlpha)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .then(focusRing(interaction, CircleShape))
            .clip(CircleShape)
            .background(if (pressed) Tokens.SurfacePressed else Tokens.Surface)
            .border(Tokens.Stroke, Tokens.Border, CircleShape)
            .drawBehind {
                val stroke = Tokens.RingStroke.toPx()
                drawArc(
                    Tokens.GradientSignal, startAngle = arcStart, sweepAngle = if (saving) SAVING_SWEEP else FULL_SWEEP * fill, useCenter = false,
                    topLeft = Offset(stroke / 2, stroke / 2), size = Size(size.width - stroke, size.height - stroke), style = Stroke(stroke, cap = StrokeCap.Round),
                )
            }
            .clickable(enabled = enabled, interactionSource = interaction, indication = null, role = Role.Button) { if (!saving) onClick() }
            .semantics { contentDescription = "Salvar replay"; stateDescription = replayStateText(shown, saving) },
        contentAlignment = Alignment.Center,
    ) {
        Column(Modifier.alpha(if (saving) Tokens.SavingAlpha else 1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(AppIcons.Replay, contentDescription = null, tint = Tokens.Text, modifier = Modifier.size(Tokens.IconSmall))
            Text(replayClock(shown), style = Type.RoundValue, maxLines = 1)
        }
    }
}

private const val RING_TOP = -90f

/** §14 (replaces §4.5): newest video, 56dp; thumbnail when the system can make one, VideoLibrary on top. Opens the gallery. */
@Composable
fun LastRecordingButton(uri: Uri, modifier: Modifier, onClick: () -> Unit) {
    val context = LocalContext.current
    val px = with(LocalDensity.current) { Tokens.Thumbnail.roundToPx() }
    var thumb by remember(uri) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(uri) {
        thumb = withContext(Dispatchers.IO) {
            runCatching { context.contentResolver.loadThumbnail(uri, AndroidSize(px, px), null).asImageBitmap() }.getOrNull()
        }
    }
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(Tokens.RadiusThumbnail)
    Box(
        modifier
            .size(Tokens.Thumbnail)
            .then(focusRing(interaction, shape))
            .clip(shape)
            .background(Tokens.Surface)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "Ver gravações" },
        contentAlignment = Alignment.Center,
    ) {
        thumb?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize()) }
        Box(Modifier.matchParentSize().border(Tokens.ThumbnailStroke, Tokens.Text, shape))
        Icon(AppIcons.VideoLibrary, contentDescription = null, tint = Tokens.Text)
    }
}

/** [count] bars of rising height; the first [lit] in [color], the rest dimmed. One Canvas, no per-bar nodes. */
@Composable
fun LevelBars(count: Int, lit: Int, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.size(Tokens.BarWidth * count + Tokens.BarGap * (count - 1), Tokens.BarMaxHeight)) {
        val w = Tokens.BarWidth.toPx()
        val step = w + Tokens.BarGap.toPx()
        for (i in 0 until count) {
            val h = size.height * (i + 1) / count
            drawRoundRect(if (i < lit) color else Tokens.BarOff, Offset(i * step, size.height - h), Size(w, h), CornerRadius(w / 2))
        }
    }
}

@Composable
fun PulsingDot(color: Color, pulsing: Boolean) {
    val alpha = if (pulsing) {
        val t = rememberInfiniteTransition(label = "pulse")
        t.animateFloat(1f, Tokens.PulseMinAlpha, infiniteRepeatable(tween(Tokens.PulseMs), RepeatMode.Reverse), label = "alpha").value
    } else 1f
    Box(Modifier.size(Tokens.LiveDot).alpha(alpha).clip(CircleShape).background(color))
}

/** §4.11 brand ring (gradient, soft glow) with an optional centered icon. Only the ring spins while busy. */
@Composable
fun SignalRing(icon: ImageVector?, spinning: Boolean, modifier: Modifier) = Box(modifier, contentAlignment = Alignment.Center) {
    val rotation = if (spinning) spinDegrees() else 0f
    val brush = Brush.sweepGradient(listOf(Tokens.Violet, Tokens.Mint, Tokens.Violet))
    Canvas(Modifier.matchParentSize().rotate(rotation)) { // decorative: no semantics
        val stroke = Tokens.RingStroke.toPx()
        val radius = size.minDimension / 2 - stroke * Tokens.GlowWidthFactor / 2
        drawCircle(brush, radius, alpha = Tokens.GlowAlpha, style = Stroke(stroke * Tokens.GlowWidthFactor))
        drawCircle(brush, radius, style = Stroke(stroke))
    }
    icon?.let { Icon(it, contentDescription = null, tint = Tokens.Text, modifier = Modifier.size(Tokens.EmptyRingIcon)) }
}

/** Main call to action (onboarding "Continuar"): violetStrong, white text, 56dp, fully rounded. [icon] leads in mint (§12.6 ✓). */
@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val (_, scale) = pressScale(interaction)
    Box(
        modifier
            .defaultMinSize(minWidth = Tokens.PrimaryButtonMinWidth, minHeight = Tokens.PrimaryButtonHeight)
            .alpha(if (enabled) 1f else Tokens.DisabledAlpha)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .then(focusRing(interaction, CircleShape))
            .clip(CircleShape)
            .background(Tokens.VioletStrong)
            .clickable(enabled = enabled, interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = Tokens.Xxl),
        contentAlignment = Alignment.Center,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(Tokens.Sm), verticalAlignment = Alignment.CenterVertically) {
            icon?.let { Icon(it, contentDescription = null, tint = Tokens.Mint) }
            Text(text, style = Type.Button)
        }
    }
}

/** §4.1 status pill: 40dp, fully rounded overlay surface. */
/** §14.4 privacy indicator: the mic is capturing (recording or replay with the narration on). */
@Composable
fun MicOnIcon(modifier: Modifier = Modifier) =
    Icon(AppIcons.Mic, contentDescription = "Microfone ligado", tint = Tokens.Text, modifier = modifier.size(Tokens.IconSmall))

@Composable
fun Pill(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier.height(Tokens.PillHeight).clip(CircleShape).background(Tokens.Surface).border(Tokens.Stroke, Tokens.Border, CircleShape)
            .padding(horizontal = Tokens.Lg),
        horizontalArrangement = Arrangement.spacedBy(Tokens.Sm),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}
