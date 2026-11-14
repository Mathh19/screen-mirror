package io.screenmirror.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import io.screenmirror.R
import io.screenmirror.domain.CardAudio
import io.screenmirror.domain.CardInfo
import io.screenmirror.domain.VideoFormat
import io.screenmirror.domain.VideoMode
import kotlinx.coroutines.delay

/**
 * §12.6 "Sobre a placa": what the card announces, plus "Copiar relatório" (clipboard only — nothing leaves the
 * device without the user pasting it). [audioPlaying]: the app is receiving 48 kHz stereo from the card anyway.
 */
@Composable
internal fun AboutCardPanel(card: CardInfo, modes: List<VideoMode>, audioPlaying: Boolean, onClose: () -> Unit) =
    AppDialog("Sobre a placa", onClose) {
        val context = LocalContext.current
        val app = "${stringResource(R.string.app_name)} ${appVersion()}"
        val lines = remember(modes) { videoLines(modes) }
        val shown = lines.take(MAX_VIDEO_LINES)
        val audio = cardAudio(card.audio, audioPlaying)
        var copied by remember { mutableStateOf(false) }
        LaunchedEffect(copied) { if (copied) { delay(Tokens.CopiedMs); copied = false } }
        val copy = remember { FocusRequester() }
        LaunchedEffect(Unit) { copy.requestFocus() }

        // Name and ids scroll with the lists, so a 360dp-tall landscape screen still shows more than a sliver.
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(bottom = Tokens.Sm)) {
            Text(cardName(card), style = Type.Item)
            Text(cardIds(card), style = Type.Technical, modifier = Modifier.padding(bottom = Tokens.Sm))
            SectionLabel("Vídeo")
            if (lines.isEmpty()) FocusableItem { Text(NO_MODES, style = Type.Body) }
            shown.forEach { FocusableItem { InfoRow(it.text, it.suffix, it.format) } }
            if (lines.size > shown.size) FocusableItem { Text(moreModes(lines.size - shown.size), style = Type.Caption) }
            SectionLabel("Som")
            FocusableItem {
                if (audio == null) Text(NO_AUDIO, style = Type.Body)
                else InfoRow(audioText(audio), unsupported(audio.supported), audioTech(audio))
            }
        }
        val copyButton = @Composable { modifier: Modifier ->
            PrimaryButton(
                if (copied) "Copiado" else "Copiar relatório",
                modifier.padding(top = Tokens.Sm).focusRequester(copy),
                icon = if (copied) Icons.Filled.Check else null,
            ) {
                val device = "${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
                val report = cardReport(card, modes, audio, app, device)
                context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Sobre a placa", report))
                copied = true
            }
        }
        // ≥ 480dp (landscape phones): one action row, so the lists keep the height.
        if (LocalConfiguration.current.screenWidthDp >= Tokens.NarrowControlsBreakpoint.value) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Tokens.Sm)) {
                copyButton(Modifier.weight(1f))
                Box(Modifier.padding(top = Tokens.Sm)) { TextAction("Fechar", Tokens.VioletText, onClose) }
            }
        } else {
            copyButton(Modifier.fillMaxWidth())
            Box(Modifier.align(Alignment.End)) { TextAction("Fechar", Tokens.VioletText, onClose) }
        }
    }

/** Body text + optional caption suffix on the left, technical name in mono on the right. */
@Composable
private fun InfoRow(text: String, suffix: String?, tech: String) =
    Row(horizontalArrangement = Arrangement.spacedBy(Tokens.Sm), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(text, style = Type.Body)
            suffix?.let { Text(it, style = Type.Caption) }
        }
        Text(tech, style = Type.Technical)
    }

private const val NO_MODES = "A placa não informou nenhum modo."
private const val NO_AUDIO = "Esta placa não envia som"
/** SEC-04: the device decides how many modes it announces; the list and the report stay bounded. */
private const val MAX_VIDEO_LINES = 48
private const val MAX_REPORT_CHARS = 4_000
private const val HZ_PER_KHZ = 1_000
private const val HZ_PER_TENTH_KHZ = 100

internal data class VideoLine(val text: String, val suffix: String?, val format: String)

/** One line per format and resolution, supported first, largest first (§11 order). Callers show [MAX_VIDEO_LINES]. */
internal fun videoLines(modes: List<VideoMode>): List<VideoLine> = modes
    .sortedWith(
        compareByDescending<VideoMode> { it.supported }.thenByDescending { it.pixels }
            .thenBy { it.format }.thenBy { it.formatName },
    )
    .distinctBy { it.label to it.formatName }
    .map { m ->
        val fps = m.fpsOptions.takeIf { it.isNotEmpty() }?.joinToString(", ", prefix = " · ", postfix = " fps") ?: ""
        val suffix = if (m.format == VideoFormat.YUY2 && m.supported) "sem compressão" else unsupported(m.supported)
        VideoLine(m.label + fps, suffix, m.formatName)
    }

private fun moreModes(n: Int) = "e mais $n"

private fun unsupported(supported: Boolean) = if (supported) null else "não suportado"

/**
 * Descriptor audio if any; else, if the system input is playing, it is 48 kHz stereo 16-bit (ADR-002).
 * Sound that is playing is supported whatever the descriptors say (BUG-02: the system input plays it).
 */
internal fun cardAudio(fromDescriptors: CardAudio?, playing: Boolean): CardAudio? = when {
    !playing -> fromDescriptors
    fromDescriptors != null -> fromDescriptors.copy(supported = true)
    else -> CardAudio(48_000, 2, 16, supported = true)
}

/** "48 kHz · estéreo", "44,1 kHz · mono". */
internal fun audioText(a: CardAudio): String {
    val khz = a.rateHz / HZ_PER_KHZ
    val tenth = a.rateHz % HZ_PER_KHZ / HZ_PER_TENTH_KHZ
    val rate = if (tenth == 0) "$khz kHz" else "$khz,$tenth kHz"
    val channels = when (a.channels) { 1 -> "mono"; 2 -> "estéreo"; else -> "${a.channels} canais" }
    return "$rate · $channels"
}

private fun audioTech(a: CardAudio) = "UAC · ${a.bits} bit"

/** Falls back to §4.11's piece name when the card has no (printable) iProduct. */
private fun cardName(card: CardInfo) = card.name.ifEmpty { "Placa de captura" }

/** "VID:PID 534d:2109 · UVC 1.00"; bcdUVC digits are hex nibbles. */
internal fun cardIds(card: CardInfo): String {
    val ids = "VID:PID ${hex(card.vendorId, 4)}:${hex(card.productId, 4)}"
    val v = card.uvcVersion
    return if (v == 0) ids else "$ids · UVC ${hex(v shr 8 and 0xFF, 1)}.${hex(v and 0xFF, 2)}"
}

private fun hex(v: Int, digits: Int) = v.toString(16).padStart(digits, '0')

/**
 * Plain-text report for support (§12.6): app, device, card and the same lists as the dialog. Only sanitized
 * fields go in (the name, fourccs and numbers), and the whole text is capped at [MAX_REPORT_CHARS].
 */
internal fun cardReport(card: CardInfo, modes: List<VideoMode>, audio: CardAudio?, app: String, device: String): String {
    val all = videoLines(modes)
    val lines = all.take(MAX_VIDEO_LINES)
    val text = buildString {
        appendLine(app)
        appendLine("Aparelho: $device")
        appendLine("Placa: ${cardName(card)}")
        appendLine(cardIds(card))
        appendLine("Vídeo:")
        if (lines.isEmpty()) appendLine("  $NO_MODES")
        lines.forEach { l -> appendLine("  " + listOfNotNull(l.text, l.format, l.suffix).joinToString(" · ")) }
        if (all.size > lines.size) appendLine("  ${moreModes(all.size - lines.size)}")
        append("Som: ")
        append(if (audio == null) NO_AUDIO else listOfNotNull(audioText(audio), audioTech(audio), unsupported(audio.supported)).joinToString(" · "))
    }
    return if (text.length <= MAX_REPORT_CHARS) text else text.take(MAX_REPORT_CHARS - 1) + "…"
}
