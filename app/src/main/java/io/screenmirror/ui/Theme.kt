package io.screenmirror.ui

import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.screenmirror.R

/** Design tokens — single source for every visual value (docs/DESIGN_SYSTEM.md v0.2 §3). */
object Tokens {
    // §3.1 colors. Surfaces are solid-alpha, no blur (§11: Compose has no backdrop blur).
    val Bg = Color(0xFF000000)
    private val SurfaceBase = Color(0xFF1C1A26)
    val Surface = SurfaceBase.copy(alpha = 0.90f) // overlays: pill, notices, round buttons
    val SurfacePanel = SurfaceBase.copy(alpha = 0.96f) // panel, sheet, dialogs, cards
    val SurfaceTvBar = SurfaceBase.copy(alpha = 0.92f)
    val Surface2 = Color(0xFF252233)
    val SurfacePressed = Color(0xFF2E2B40)
    val Border = Color(0x14FFFFFF) // 8 %
    val Text = Color(0xFFF7F7FB)
    val TextSecondary = Color(0xFFA6A4B8)
    val Violet = Color(0xFF6667FD) // never for text (3.6:1)
    val VioletText = Color(0xFF9A9BFF)
    val VioletStrong = Color(0xFF5B5CF6)
    val VioletSelected = Violet.copy(alpha = 0.20f)
    val OnPrimary = Color(0xFFFFFFFF)
    val Mint = Color(0xFF66FDB1)
    val Red = Color(0xFFFF4D6D)
    val RedPressed = Color(0xFFE0405E)
    val Yellow = Color(0xFFFBBF24)
    val GradientSignal = Brush.linearGradient(listOf(Violet, Mint)) // decorative only
    val RecordRing = Text.copy(alpha = 0.90f)
    val RecordFill = SurfaceBase.copy(alpha = 0.60f)
    val Scrim = Brush.verticalGradient(listOf(Color.Transparent, Bg.copy(alpha = 0.60f)))
    val BarOff = Text.copy(alpha = 0.20f) // unlit bar of the health / sound meters
    val FocusGap = Bg // black breathing room that keeps the ring visible over any video

    // §3.3 spacing (4dp grid)
    val Xs = 4.dp
    val Sm = 8.dp
    val Md = 12.dp
    val Lg = 16.dp
    val Xl = 20.dp
    val Xxl = 24.dp
    val Xxxl = 32.dp
    val MarginCompact = 16.dp
    val MarginWide = 24.dp
    val PillTopCompact = 20.dp
    val PillTopWide = 16.dp

    // §3.3 shape
    val RadiusTag = 6.dp
    val RadiusChip = 12.dp
    val RadiusThumbnail = 14.dp
    val RadiusCard = 16.dp
    val RadiusSheet = 24.dp
    val Stroke = 1.dp
    val FocusStroke = 3.dp
    val FocusGapWidth = 3.dp
    val RecordRingStroke = 3.dp
    val ThumbnailStroke = 2.dp

    // §3.3 sizes
    val Touch = 48.dp
    val SettingsButton = 56.dp
    val RecordButton = 72.dp
    val RecordDot = 52.dp
    val RecordSquare = 24.dp
    val RecordSquareRadius = 6.dp
    val Thumbnail = 56.dp
    val PillHeight = 40.dp
    val NoticeMaxWidth = 360.dp
    val NoticeDot = 8.dp
    val LiveDot = 10.dp
    val Icon = 24.dp
    val IconSmall = 18.dp
    val Divider = 16.dp
    val BarWidth = 3.dp
    val BarGap = 2.dp
    val BarMaxHeight = 14.dp
    val ScrimHeight = 200.dp
    val TvBlockMinHeight = 56.dp
    val TvBlockMinWidth = 104.dp // §13.5: 6 blocks (with Replay) must fit 720dp at 1,25×
    val SidePanelWidth = 360.dp
    val CompactBreakpoint = 600.dp
    /**
     * Width left beside the side panel and the side insets under which the controls use the phone layout (compact
     * pill, timer on top, §13.1). 640dp: below it the wide row with Replay and the full pill no longer fit.
     */
    val NarrowControlsBreakpoint = 640.dp
    /** §13.1: in narrow, above this font scale the pill drops its "· 60". */
    const val PillFpsMaxFontScale = 1.15f
    const val SheetMaxHeightFraction = 0.72f
    const val DisabledAlpha = 0.45f
    const val SavingAlpha = 0.40f
    const val PressedScale = 0.94f
    const val TvFocusScale = 1.04f
    /** §3.2: on TV the whole UI (dp and sp) is scaled. */
    const val TvScale = 1.25f

    // §3.1 derived selection / warning surfaces and scrims
    val PresetSelected = Brush.linearGradient(listOf(Violet.copy(alpha = 0.26f), Mint.copy(alpha = 0.06f))) // 135°
    val WarningFill = Yellow.copy(alpha = 0.12f)
    val WarningBorder = Yellow.copy(alpha = 0.35f)
    val SwitchOff = Color(0xFF3A3748)
    val SheetScrim = Bg.copy(alpha = 0.45f)
    const val DialogScrimAlpha = 0.70f // window dim behind the licenses dialog

    // §4.6–4.12 component sizes
    val PresetMinHeight = 64.dp
    val IconBox = 40.dp // preset icon, onboarding permission icon
    val Radio = 24.dp
    val RadioDot = 12.dp
    val RadioStroke = 2.dp
    val ChipMinWidth = 84.dp // fps chips (§4.7)
    val ScaleFrameWidth = 40.dp // §4.8 drawing
    val ScaleFrameHeight = 28.dp
    val ScaleImageWidth = 24.dp // a 16:9-ish source, small enough to show 1:1
    val ScaleImageHeight = 14.dp
    val ScaleFrameStroke = 1.5.dp
    const val ScaleOverflowAlpha = 0.35f // Preencher: the cropped part outside the screen
    val SwitchTrackWidth = 52.dp
    val SwitchTrackHeight = 32.dp
    val SwitchTargetWidth = 64.dp
    val SwitchThumbOn = 24.dp
    val SwitchThumbOff = 16.dp
    val SwitchThumbInset = 4.dp
    val SliderTrack = 4.dp
    val SliderThumb = 20.dp
    val MeterHeight = 6.dp
    val SheetHandleWidth = 32.dp
    val SheetHandleHeight = 4.dp
    val DialogMaxWidth = 400.dp
    val EmptyRing = 108.dp // §4.11: 104–112
    val EmptyRingIcon = 40.dp
    val Piece = 48.dp // §4.11 connection line
    val Dash = 4.dp
    val OnboardingMaxWidth = 880.dp
    val PrimaryButtonHeight = 56.dp
    val PrimaryButtonMinWidth = 168.dp
    val RingStroke = 3.dp
    const val GlowAlpha = 0.25f
    const val GlowWidthFactor = 4f
    /** Peak below this (≈ -46 dBFS) counts as silence in the audio meters. */
    const val SilenceLevel = 0.005f

    // §3.6 motion
    const val FadeInMs = 200
    const val FadeOutMs = 300
    val FadeInEasing = EaseOut
    const val OverlayTimeoutMs = 4_000L
    const val NoticeTimeoutMs = 4_000L
    const val ChipMs = 120
    const val PanelMs = 240
    val PanelEasing = LinearOutSlowInEasing // decelerate
    const val ShiftMs = 200 // pill / buttons moving aside for the panel
    const val MeterMs = 120
    const val MorphMs = 160
    const val SpinMs = 1_400
    const val PulseMs = 1_200
    const val PulseMinAlpha = 0.25f
    const val TimerTickMs = 500L

    // §12 v0.3 features
    val GuideLine = Text.copy(alpha = 0.70f) // framing guides (I-04): light stroke over a dark halo, like the focus ring
    val GuideHalo = Bg.copy(alpha = 0.45f)
    val GuideStroke = 1.dp
    val GuideHaloStroke = 3.dp
    const val SafeAreaAction = 0.90f // solid rectangle
    const val SafeAreaTitle = 0.80f // dashed rectangle
    const val GridDivisions = 4
    const val ZoomMax = 4f // I-02
    const val ZoomResetMs = 200
    const val ZoomHintMs = 1_000L
    const val UnlockHoldMs = 2_000L // I-07
    const val UnlockHintMs = 3_000L
    const val AudioDelayMaxMs = 300 // I-12
    const val AudioDelayStepMs = 10
    const val MixStepPercent = 5 // I-13 mix volumes: ← → in 5% steps (§14.4)
    const val CopiedMs = 2_000L // I-20 "Copiado"

    // §13 v0.4 features
    val GestureTrack = 96.dp // I-08 vertical brightness/volume bar; thickness = MeterHeight
    val GestureCard = 56.dp // I-08 indicator pill width
    /** Fraction of the view height a swipe covers to go 0 → 100 %. Calibration knob: tune on the device. */
    const val GestureFullSwipe = 0.60f
    const val GestureHintMs = ZoomHintMs // gesture bar and the Ajustar/Preencher pill fade after release
    const val BrightnessMin = 0.01f // window brightness floor so the screen never goes black
    const val PipEmptyRingFraction = 0.50f // I-09: empty-state ring height ÷ PiP window height

    // §14 v0.5 features
    val GalleryCellMin = 220.dp // I-17 adaptive grid column; fits the 3×48dp action row
    const val ThumbAspect = 16f / 9f // gallery card thumbnail
    val FieldMinHeight = 56.dp // rename text field
    val FieldFocusStroke = 2.dp
}

/** Satoshi, fetched at build time (see app/build.gradle.kts). */
val Satoshi = FontFamily(
    Font(R.font.satoshi_regular, FontWeight.Normal),
    Font(R.font.satoshi_medium, FontWeight.Medium),
    Font(R.font.satoshi_bold, FontWeight.Bold),
)

/** §3.2 type scale. Numbers use tabular figures where they change live. */
object Type {
    private const val TABULAR = "tnum"
    val Display = TextStyle(fontFamily = Satoshi, fontSize = 28.sp, fontWeight = FontWeight.Bold, lineHeight = 1.12.em, color = Tokens.Text)
    val Metric = TextStyle(fontFamily = Satoshi, fontSize = 32.sp, fontWeight = FontWeight.Bold, fontFeatureSettings = TABULAR, color = Tokens.Text)
    val MetricWide = Metric.copy(fontSize = 28.sp)
    val Title = TextStyle(fontFamily = Satoshi, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Tokens.Text)
    val Item = TextStyle(fontFamily = Satoshi, fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFeatureSettings = TABULAR, color = Tokens.Text)
    val Body = TextStyle(fontFamily = Satoshi, fontSize = 14.sp, fontWeight = FontWeight.Medium, lineHeight = 1.4.em, fontFeatureSettings = TABULAR, color = Tokens.Text)
    /** Always rendered uppercase by the caller (SectionLabel). */
    val Label = TextStyle(fontFamily = Satoshi, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.12.em, color = Tokens.VioletText)
    val BlockLabel = Label.copy(fontSize = 10.sp) // TV bar (§4.13)
    val BlockValue = TextStyle(fontFamily = Satoshi, fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFeatureSettings = TABULAR, color = Tokens.Text)
    val Chip = BlockValue // §4.7: 14 Bold
    val Button = Item.copy(color = Tokens.OnPrimary)
    val RoundValue = TextStyle(fontFamily = Satoshi, fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFeatureSettings = TABULAR, color = Tokens.Text) // §13.5 "0:42" inside a 56dp button
    val Caption = TextStyle(fontFamily = Satoshi, fontSize = 12.sp, fontWeight = FontWeight.Medium, fontFeatureSettings = TABULAR, color = Tokens.TextSecondary)
    /** §11: system monospace instead of JetBrains Mono (no new dependency). */
    val Technical = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 11.sp, fontWeight = FontWeight.Normal, color = Tokens.TextSecondary)
}

/** True on Android TV (UiModeManager): scaled UI and the block bar (§4.13). */
val LocalTv = staticCompositionLocalOf { false }

@Composable
fun AppTheme(tv: Boolean, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    val scaled = if (tv) Density(density.density * Tokens.TvScale, density.fontScale) else density
    CompositionLocalProvider(LocalTv provides tv, LocalDensity provides scaled) {
        MaterialTheme(
            colorScheme = darkColorScheme( // §9
                background = Tokens.Bg,
                surface = Tokens.SurfacePanel,
                surfaceVariant = Tokens.Surface2,
                primary = Tokens.VioletStrong,
                onPrimary = Tokens.OnPrimary,
                secondary = Tokens.Mint,
                error = Tokens.Red,
                onSurface = Tokens.Text,
                onSurfaceVariant = Tokens.TextSecondary,
                onBackground = Tokens.Text,
                outline = Tokens.Border,
            ),
            typography = Typography(
                displaySmall = Type.Display, titleLarge = Type.Title, titleSmall = Type.Item,
                bodyMedium = Type.Body, labelMedium = Type.Label, bodySmall = Type.Caption,
            ),
            shapes = Shapes(
                extraSmall = RoundedCornerShape(Tokens.RadiusTag), small = RoundedCornerShape(Tokens.RadiusChip),
                medium = RoundedCornerShape(Tokens.RadiusCard), extraLarge = RoundedCornerShape(Tokens.RadiusSheet),
            ),
            content = content,
        )
    }
}
