package io.screenmirror.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

private val CardShape = RoundedCornerShape(Tokens.RadiusCard)
private val ChipShape = RoundedCornerShape(Tokens.RadiusChip)

/** Glass surface used by every panel (DESIGN_SYSTEM: GlassCard). */
@Composable
fun GlassCard(modifier: Modifier = Modifier, shape: Shape = CardShape, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .clip(shape)
            .background(Tokens.Surface)
            .border(Tokens.Stroke, Tokens.SurfaceStroke, shape)
            .padding(Tokens.Lg),
        verticalArrangement = Arrangement.spacedBy(Tokens.Sm),
        content = content,
    )
}

@Composable
fun SectionLabel(text: String) = Text(text.uppercase(), style = Type.Label)

/** Focus ring for D-pad / keyboard navigation (CA-05). */
@Composable
internal fun focusRing(interaction: MutableInteractionSource, shape: Shape): Modifier {
    val focused by interaction.collectIsFocusedAsState()
    return if (focused) Modifier.border(Tokens.FocusStroke, Tokens.Focus, shape) else Modifier
}

@Composable
fun OptionChip(text: String, selected: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val fill = if (selected) Modifier.background(Tokens.Gradient) else Modifier.border(Tokens.Stroke, Tokens.SurfaceStroke, ChipShape)
    Box(
        Modifier
            .defaultMinSize(minWidth = Tokens.Touch, minHeight = Tokens.Touch)
            .alpha(if (enabled) 1f else Tokens.DisabledAlpha)
            .clip(ChipShape)
            .then(fill)
            .then(focusRing(interaction, ChipShape))
            .selectable(selected, enabled = enabled, role = Role.RadioButton, interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = Tokens.Md),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = if (selected) Type.Body.copy(color = Tokens.OnGradient) else Type.Body, maxLines = 1, softWrap = false) }
}

@Composable
fun RoundButton(description: String, onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier
            .size(Tokens.FloatingButton)
            .clip(CircleShape)
            .background(Tokens.Surface)
            .border(Tokens.Stroke, Tokens.SurfaceStroke, CircleShape)
            .then(focusRing(interaction, CircleShape))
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
            .clip(ChipShape)
            .border(Tokens.Stroke, Tokens.SurfaceStroke, ChipShape)
            .then(focusRing(interaction, ChipShape))
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = Tokens.Md),
        contentAlignment = Alignment.CenterStart,
    ) { Text(text, style = Type.Body) }
}

/** Idle: red dot. Recording: red rounded square. */
@Composable
fun RecordButton(recording: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        Modifier
            .size(Tokens.RecordButton)
            .alpha(if (enabled) 1f else Tokens.DisabledAlpha)
            .clip(CircleShape)
            .background(Tokens.Surface)
            .border(Tokens.FocusStroke, Tokens.Record, CircleShape)
            .then(focusRing(interaction, CircleShape))
            .clickable(enabled = enabled, interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = if (recording) "Parar gravação" else "Iniciar gravação" },
        contentAlignment = Alignment.Center,
    ) {
        val inner = if (recording) Tokens.Xl else Tokens.Xl + Tokens.Sm
        Box(Modifier.size(inner).clip(if (recording) RoundedCornerShape(Tokens.Xs) else CircleShape).background(Tokens.Record))
    }
}

@Composable
fun PulsingDot(color: Color, pulsing: Boolean) {
    val alpha = if (pulsing) {
        val t = rememberInfiniteTransition(label = "pulse")
        t.animateFloat(1f, Tokens.PulseMinAlpha, infiniteRepeatable(tween(Tokens.PulseMs), RepeatMode.Reverse), label = "alpha").value
    } else 1f
    Box(Modifier.size(Tokens.Sm + Tokens.Xs / 2).alpha(alpha).clip(CircleShape).background(color))
}

/** Brand illustration: gradient ring with a soft glow (reference: "pulse" ring). Spins while busy. */
@Composable
fun SignalRing(spinning: Boolean) {
    val rotation = if (spinning) {
        rememberInfiniteTransition(label = "spin")
            .animateFloat(0f, 360f, infiniteRepeatable(tween(Tokens.SpinMs, easing = LinearEasing)), label = "deg").value
    } else 0f
    val brush = Brush.sweepGradient(listOf(Tokens.Accent, Tokens.AccentAlt, Tokens.Accent))
    Canvas(Modifier.size(Tokens.Illustration).rotate(rotation)) { // decorative: no semantics
        val stroke = Tokens.RingStroke.toPx()
        val radius = size.minDimension / 2 - stroke * Tokens.GlowWidthFactor / 2
        drawCircle(brush, radius, alpha = Tokens.GlowAlpha, style = Stroke(stroke * Tokens.GlowWidthFactor))
        drawCircle(brush, radius, style = Stroke(stroke))
    }
}

@Composable
fun Pill(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(Tokens.RadiusChip)
    Row(
        modifier.clip(shape).background(Tokens.Surface).border(Tokens.Stroke, Tokens.SurfaceStroke, shape)
            .padding(horizontal = Tokens.Md, vertical = Tokens.Sm),
        horizontalArrangement = Arrangement.spacedBy(Tokens.Sm),
        verticalAlignment = Alignment.CenterVertically,
    ) { content() }
}
