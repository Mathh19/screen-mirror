package io.screenmirror.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Design tokens — single source for every visual value (docs/DESIGN_SYSTEM.md). */
object Tokens {
    val Bg = Color(0xFF07080D)
    val Surface = Color(0xE6141725) // 90 %: keeps TextSecondary ≥ 4.5:1 over bright video
    val SurfaceStroke = Color(0x14FFFFFF) // 8 %
    val TextPrimary = Color(0xFFF4F5FA)
    val TextSecondary = Color(0xFF9AA0B8)
    val Accent = Color(0xFF7C5CFF)
    val AccentAlt = Color(0xFF22D3EE)
    val Live = Color(0xFF34D399)
    val Record = Color(0xFFFF4D6D)
    val Warning = Color(0xFFFBBF24)
    val Gradient = Brush.linearGradient(listOf(Accent, AccentAlt))
    val OnGradient = Bg // ≥ 4.6:1 across the whole gradient
    val Focus = TextPrimary // visible on gradient and glass alike

    val Xs = 4.dp
    val Sm = 8.dp
    val Md = 12.dp
    val Lg = 16.dp
    val Xl = 24.dp

    val RadiusCard = 20.dp
    val RadiusChip = 12.dp
    val Stroke = 1.dp
    val FocusStroke = 2.dp
    val Touch = 48.dp
    val FloatingButton = 56.dp
    val RecordButton = 64.dp
    val SidePanelWidth = 360.dp
    val CompactBreakpoint = 600.dp
    const val SheetMaxHeightFraction = 0.7f
    const val DisabledAlpha = 0.38f

    const val FadeMs = 200
    const val OverlayTimeoutMs = 4_000L
    const val PulseMs = 1_000
}

object Type {
    val Metric = TextStyle(fontSize = 28.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum", color = Tokens.TextPrimary)
    val Title = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Tokens.TextPrimary)
    val Body = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Tokens.TextPrimary)
    val Label = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.4.sp, color = Tokens.TextSecondary)
}

@Composable
fun AppTheme(content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = darkColorScheme(
        primary = Tokens.Accent,
        secondary = Tokens.AccentAlt,
        background = Tokens.Bg,
        surface = Tokens.Surface,
        onSurface = Tokens.TextPrimary,
        onBackground = Tokens.TextPrimary,
        error = Tokens.Record,
    ),
    content = content,
)
