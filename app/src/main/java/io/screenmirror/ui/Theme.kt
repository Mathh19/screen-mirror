package io.screenmirror.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import io.screenmirror.R
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Design tokens — single source for every visual value (docs/DESIGN_SYSTEM.md). */
object Tokens {
    // Palette from the brand reference (U-03): #6667FD · #66FDB1 · #1C1A26 · #000000
    val Bg = Color(0xFF000000)
    val Surface = Color(0xE61C1A26) // 90 %: keeps TextSecondary ≥ 4.5:1 over bright video
    val SurfaceStroke = Color(0x14FFFFFF) // 8 %
    val TextPrimary = Color(0xFFF7F7FB)
    val TextSecondary = Color(0xFFA6A4B8)
    val Accent = Color(0xFF6667FD)
    val AccentAlt = Color(0xFF66FDB1)
    val AccentSoft = Color(0xFF9091FE) // section labels (reference: violet uppercase captions)
    val Live = AccentAlt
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

    val RadiusCard = 16.dp
    val RadiusChip = 12.dp
    val Stroke = 1.dp
    val FocusStroke = 2.dp
    val Touch = 48.dp
    val FloatingButton = 56.dp
    val RecordButton = 64.dp
    val Illustration = 96.dp
    val MeterHeight = 6.dp
    /** Peak below this (≈ -46 dBFS) counts as silence in the audio meter. */
    const val SilenceLevel = 0.005f
    val RingStroke = 3.dp
    const val GlowAlpha = 0.25f
    const val GlowWidthFactor = 4f
    const val SpinMs = 1_600
    val SidePanelWidth = 360.dp
    val CompactBreakpoint = 600.dp
    const val SheetMaxHeightFraction = 0.7f
    const val DisabledAlpha = 0.38f

    const val FadeMs = 200
    const val OverlayTimeoutMs = 4_000L
    const val PulseMs = 1_000
    const val PulseMinAlpha = 0.25f
    const val TimerTickMs = 500L
}

/** Satoshi, fetched at build time (see app/build.gradle.kts). */
val Satoshi = FontFamily(
    Font(R.font.satoshi_regular, FontWeight.Normal),
    Font(R.font.satoshi_medium, FontWeight.Medium),
    Font(R.font.satoshi_bold, FontWeight.Bold),
)

object Type {
    val Metric = TextStyle(fontFamily = Satoshi, fontSize = 28.sp, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum", color = Tokens.TextPrimary)
    val Title = TextStyle(fontFamily = Satoshi, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Tokens.TextPrimary)
    val Body = TextStyle(fontFamily = Satoshi, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Tokens.TextPrimary)
    val Label = TextStyle(fontFamily = Satoshi, fontSize = 12.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.8.sp, color = Tokens.AccentSoft)
    val Caption = TextStyle(fontFamily = Satoshi, fontSize = 12.sp, fontWeight = FontWeight.Normal, color = Tokens.TextSecondary)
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
