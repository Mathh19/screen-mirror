package io.screenmirror.ui

import android.net.Uri
import android.util.Size as AndroidSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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

@Composable
fun OptionChip(text: String, selected: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val fill = if (selected) {
        Modifier.background(Tokens.VioletSelected).border(Tokens.Stroke, Tokens.Violet, ChipShape)
    } else {
        Modifier.border(Tokens.Stroke, Tokens.Border, ChipShape)
    }
    Box(
        Modifier
            .defaultMinSize(minWidth = Tokens.Touch, minHeight = Tokens.Touch)
            .alpha(if (enabled) 1f else Tokens.DisabledAlpha)
            .then(focusRing(interaction, ChipShape))
            .clip(ChipShape)
            .then(fill)
            .selectable(selected, enabled = enabled, role = Role.RadioButton, interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = Tokens.Md),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = Type.Body, maxLines = 1, softWrap = false) }
}

/** §4.3: round overlay button (Ajustes, close). Pressed: 0.94 + pressed surface. */
@Composable
fun RoundButton(
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = Tokens.SettingsButton,
    content: @Composable () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val (pressed, scale) = pressScale(interaction)
    Box(
        modifier
            .size(size)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .then(focusRing(interaction, CircleShape))
            .clip(CircleShape)
            .background(if (pressed) Tokens.SurfacePressed else Tokens.Surface)
            .border(Tokens.Stroke, Tokens.Border, CircleShape)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** Full-width text action (e.g. "Licenças de código aberto"). */
@Composable
fun ListButton(text: String, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        Modifier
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
fun TextAction(text: String, color: Color, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        Modifier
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
            .size(Tokens.RecordButton)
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
            .clickable(enabled = enabled && !saving, interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = if (recording) "Parar gravação" else "Gravar" },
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

/** §4.5: last recording, 56dp; thumbnail when the system can make one, play icon on top. */
@Composable
fun LastRecordingButton(uri: Uri, onClick: () -> Unit) {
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
        Modifier
            .size(Tokens.Thumbnail)
            .then(focusRing(interaction, shape))
            .clip(shape)
            .background(Tokens.Surface)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "Abrir última gravação" },
        contentAlignment = Alignment.Center,
    ) {
        thumb?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize()) }
        Box(Modifier.matchParentSize().border(Tokens.ThumbnailStroke, Tokens.Text, shape))
        Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = Tokens.Text)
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

/** Brand illustration: gradient ring with a soft glow (reference: "pulse" ring). Spins while busy. */
@Composable
fun SignalRing(spinning: Boolean) {
    val rotation = if (spinning) spinDegrees() else 0f
    val brush = Brush.sweepGradient(listOf(Tokens.Violet, Tokens.Mint, Tokens.Violet))
    Canvas(Modifier.size(Tokens.Illustration).rotate(rotation)) { // decorative: no semantics
        val stroke = Tokens.RingStroke.toPx()
        val radius = size.minDimension / 2 - stroke * Tokens.GlowWidthFactor / 2
        drawCircle(brush, radius, alpha = Tokens.GlowAlpha, style = Stroke(stroke * Tokens.GlowWidthFactor))
        drawCircle(brush, radius, style = Stroke(stroke))
    }
}

/** §4.1 status pill: 40dp, fully rounded overlay surface. */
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
