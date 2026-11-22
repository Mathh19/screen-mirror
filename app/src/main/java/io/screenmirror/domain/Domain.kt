package io.screenmirror.domain

import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/** Pure models and business rules — no Android imports (see ARCHITECTURE.md). */

/** Declaration order = list order on screen (RN-02: MJPEG before YUY2). */
enum class VideoFormat { MJPEG, YUY2, UNSUPPORTED }

enum class ScaleMode { FIT, FILL, STRETCH, ORIGINAL }

/** One resolution announced by the device, with its UVC indexes and frame intervals (100 ns units). */
data class VideoMode(
    val format: VideoFormat,
    val formatIndex: Int,
    val frameIndex: Int,
    val width: Int,
    val height: Int,
    val intervals: List<Int>,
    val maxFrameBytes: Int,
    /** Technical name for reports (B-21): MJPEG, or the fourcc in the format GUID (YUY2, NV12, H264…), else its hex. */
    val formatName: String = format.name,
) {
    val supported get() = format != VideoFormat.UNSUPPORTED && fpsOptions.isNotEmpty()

    /** Distinct fps options, highest first (RF-03 / RN-01). */
    val fpsOptions: List<Int> get() = intervals.map { fpsOf(it) }.filter { it > 0 }.distinct().sortedDescending()

    fun intervalFor(fps: Int): Int = intervals.minBy { abs(fpsOf(it) - fps) }

    val label get() = "${width}×$height"

    /** Long: two device-supplied u16 sides can overflow an Int (SEC-04). */
    val pixels get() = width.toLong() * height
}

fun fpsOf(interval100ns: Int): Int = if (interval100ns <= 0) 0 else (10_000_000.0 / interval100ns).roundToInt()

data class Settings(
    val width: Int = 0,
    val height: Int = 0,
    val fps: Int = 0,
    val scale: ScaleMode = ScaleMode.FIT,
    val audioOn: Boolean = true,
    val volume: Float = 1f,
    /** I-12: playback-only audio delay. */
    val audioDelayMs: Int = 0,
    val orientation: Orientation = Orientation(),
    val guides: Guides = Guides.NONE,
    /** RN-13: off by default (keeps the encoder running). */
    val replayOn: Boolean = false,
    val replaySeconds: Int = 30,
    /** RN-17: recording and replay, since they share the encoder (ADR-007). */
    val quality: RecordQuality = RecordQuality.STANDARD,
    val hevc: Boolean = false,
    /** RN-19 mix volumes (the narration switch itself is never remembered). */
    val cardMixVolume: Float = 1f,
    val micVolume: Float = 1f,
)

/** I-20 "Sobre a placa". [name] arrives sanitized (SEC-03); [uvcVersion] is BCD (0x0100 = 1.00). */
data class CardInfo(val name: String, val vendorId: Int, val productId: Int, val uvcVersion: Int, val audio: CardAudio?)

/** The card's audio as the app sees it; [supported] = the app can play it (48 kHz stereo 16-bit after quirks). */
data class CardAudio(val rateHz: Int, val channels: Int, val bits: Int, val supported: Boolean)

/** I-01: fixes the source itself (a camera mounted upside down), so it also goes into the recording. */
data class Orientation(val rotate180: Boolean = false, val mirrorH: Boolean = false, val mirrorV: Boolean = false) {
    /** Canvas scale factors around the image center: 180° = both mirrors at once, so equal flags cancel out. */
    val scaleX get() = if (rotate180 != mirrorH) -1f else 1f
    val scaleY get() = if (rotate180 != mirrorV) -1f else 1f
}

/** I-04 framing guides; drawn on screen only, never recorded. */
enum class Guides { NONE, THIRDS, GRID, SAFE_AREA }

/**
 * I-02 screen-only zoom: the image is scaled by [scale] around the view center, then moved by [panX]/[panY] px.
 * The image is assumed centered in the view, which [scaleBounds] guarantees.
 */
data class Zoom(val scale: Float = 1f, val panX: Float = 0f, val panY: Float = 0f) {
    /** Where an image x/y at [edge] lands on screen, for a view whose center on that axis is [center]. */
    fun x(edge: Float, center: Float) = center + (edge - center) * scale + panX
    fun y(edge: Float, center: Float) = center + (edge - center) * scale + panY

    /** One pinch/drag step: zoom by [factor] keeping the point under the centroid ([cx], [cy]) still, then drag by ([dx], [dy]). */
    fun pinched(factor: Float, cx: Float, cy: Float, dx: Float, dy: Float, viewW: Int, viewH: Int, image: Bounds, max: Float): Zoom {
        val next = (scale * factor).coerceAtMost(max)
        val ratio = next / scale
        val (mx, my) = viewW / 2f to viewH / 2f
        return Zoom(next, cx - mx - (cx - mx - panX) * ratio + dx, cy - my - (cy - my - panY) * ratio + dy).clamped(viewW, viewH, image, max)
    }

    /** ≤ 1× is plain 1× (no drag at 1×); above it the pan stops where an image edge would come inside the view. */
    fun clamped(viewW: Int, viewH: Int, image: Bounds, max: Float): Zoom {
        if (scale <= 1f) return Zoom()
        val s = scale.coerceAtMost(max)
        fun limit(size: Float, view: Int) = ((size * s - view) / 2).coerceAtLeast(0f)
        val lx = limit(image.right - image.left, viewW)
        val ly = limit(image.bottom - image.top, viewH)
        return Zoom(s, panX.coerceIn(-lx, lx), panY.coerceIn(-ly, ly))
    }
}

/**
 * I-08 vertical swipe: the level ([floor]..1) after a drag of [dyPx] (negative = up = more) from [start], where
 * [fullSwipe] of [heightPx] covers the whole 0..1 range.
 */
fun swipeLevel(start: Float, dyPx: Float, heightPx: Float, fullSwipe: Float, floor: Float = 0f): Float {
    if (heightPx <= 0f || fullSwipe <= 0f) return start.coerceIn(floor, 1f)
    return (start - dyPx / (heightPx * fullSwipe)).coerceIn(floor, 1f)
}

/** I-08 double tap: Ajustar → Preencher; anything else back to Ajustar. */
fun ScaleMode.doubleTapped() = if (this == ScaleMode.FIT) ScaleMode.FILL else ScaleMode.FIT

/**
 * I-09: picture-in-picture aspect ratio for a [width]×[height] image as (numerator, denominator), clamped to the
 * 2.39:1 … 1:2.39 range Android accepts (it throws outside it). 16:9 when the size is unknown.
 */
fun pipAspect(width: Int, height: Int): Pair<Int, Int> = when {
    width <= 0 || height <= 0 -> PIP_DEFAULT
    width * PIP_LIMIT_DEN > height * PIP_LIMIT_NUM -> PIP_LIMIT_NUM.toInt() to PIP_LIMIT_DEN.toInt()
    height * PIP_LIMIT_DEN > width * PIP_LIMIT_NUM -> PIP_LIMIT_DEN.toInt() to PIP_LIMIT_NUM.toInt()
    else -> width to height
}

private const val PIP_LIMIT_NUM = 239L // 2.39:1
private const val PIP_LIMIT_DEN = 100L
private val PIP_DEFAULT = 16 to 9

/** RN-03: saved mode if the device still offers it, else largest MJPEG (YUY2 only if no MJPEG) at its highest fps. */
fun pickMode(modes: List<VideoMode>, saved: Settings): Pair<VideoMode, Int>? {
    // ponytail: Settings has no format, so a saved size offered in both formats reopens as MJPEG.
    val usable = modes.filter { it.supported }.sortedBy { it.format }
    usable.firstOrNull { it.width == saved.width && it.height == saved.height && saved.fps in it.fpsOptions }
        ?.let { return it to saved.fps }
    val best = usable.filter { it.format == VideoFormat.MJPEG }.ifEmpty { usable }.maxWithOrNull(compareBy<VideoMode> { it.pixels }.thenBy { it.fpsOptions.first() })
        ?: return null
    return best to best.fpsOptions.first()
}

/** Effective bytes per iso packet from a raw wMaxPacketSize (high-bandwidth multiplier in bits 11-12). */
fun packetBytes(wMaxPacketSize: Int): Int = (wMaxPacketSize and 0x7FF) * (((wMaxPacketSize shr 11) and 3) + 1)

data class AltSetting(val alt: Int, val packetBytes: Int)

/** Smallest bandwidth alt setting that fits the negotiated payload; largest one as fallback. */
fun pickAltSetting(alts: List<AltSetting>, neededBytes: Int): AltSetting? {
    val candidates = alts.filter { it.packetBytes > 0 }
    return candidates.filter { it.packetBytes >= neededBytes }.minByOrNull { it.packetBytes }
        ?: candidates.maxByOrNull { it.packetBytes }
}

data class Bounds(val left: Float, val top: Float, val right: Float, val bottom: Float)

/** RF-04: where the source frame lands on the destination surface. */
fun scaleBounds(mode: ScaleMode, srcW: Int, srcH: Int, dstW: Int, dstH: Int): Bounds {
    val (w, h) = when (mode) {
        ScaleMode.STRETCH -> dstW.toFloat() to dstH.toFloat()
        ScaleMode.ORIGINAL -> srcW.toFloat() to srcH.toFloat()
        ScaleMode.FIT, ScaleMode.FILL -> {
            val sx = dstW.toFloat() / srcW
            val sy = dstH.toFloat() / srcH
            val s = if (mode == ScaleMode.FIT) min(sx, sy) else maxOf(sx, sy)
            srcW * s to srcH * s
        }
    }
    val left = (dstW - w) / 2
    val top = (dstH - h) / 2
    return Bounds(left, top, left + w, top + h)
}

/** A blocking source of 48 kHz stereo 16-bit PCM. read(): >0 bytes · 0 nothing yet · <0 ended. */
interface PcmSource {
    val name: String
    fun read(buf: ByteArray): Int
    fun close()
}

/** §4.1 signal health: real fps ÷ fps the device applied. Bars lit out of 4. */
enum class SignalHealth(val bars: Int) { GOOD(4), UNSTABLE(3), POOR(2) }

/** Null while there is nothing to compare yet (no measurement or unknown target). */
fun signalHealth(measuredFps: Int, targetFps: Int): SignalHealth? = when {
    measuredFps <= 0 || targetFps <= 0 -> null
    measuredFps * 100 >= targetFps * 93 -> SignalHealth.GOOD
    measuredFps * 100 >= targetFps * 80 -> SignalHealth.UNSTABLE
    else -> SignalHealth.POOR
}

/** H.264 bitrate the recorder asks for (bits/s): ~0.1 bit per pixel per frame, clamped. */
fun videoBitrate(width: Int, height: Int, fps: Int): Int =
    (width.toLong() * height * fps / 10).coerceIn(2_000_000, MAX_VIDEO_BITRATE.toLong()).toInt()

const val AUDIO_BITRATE = 128_000

/** RN-17 choices over [videoBitrate], in display order. */
enum class RecordQuality(val percent: Int) { ECONOMY(50), STANDARD(100), HIGH(150) }

enum class VideoCodec { H264, HEVC }

/** Why H.264 is used although the user asked for H.265. */
enum class HevcFallback { NO_ENCODER, MODE_UNSUPPORTED, ENCODER_FAILED }

/** One HEVC encoder on the device; [fits] = it can encode the current size and fps. */
data class HevcEncoder(val name: String, val hardware: Boolean, val fits: Boolean)

/** [encoder] = codec name to open (null = the platform's default H.264 encoder). */
data class CodecChoice(val codec: VideoCodec, val encoder: String? = null, val fallback: HevcFallback? = null)

/**
 * RN-17: H.265 only on a hardware encoder that fits the mode (a software one can't keep up with 1080p live, PO);
 * else H.264 with the reason. [failed] = the HEVC encoder already failed to configure/start in this mode.
 */
fun chooseCodec(wantHevc: Boolean, encoders: List<HevcEncoder>, failed: Boolean = false): CodecChoice {
    if (!wantHevc) return CodecChoice(VideoCodec.H264)
    val hardware = encoders.filter { it.hardware }
    if (hardware.isEmpty()) return CodecChoice(VideoCodec.H264, fallback = HevcFallback.NO_ENCODER)
    if (failed) return CodecChoice(VideoCodec.H264, fallback = HevcFallback.ENCODER_FAILED)
    val pick = hardware.firstOrNull { it.fits } ?: return CodecChoice(VideoCodec.H264, fallback = HevcFallback.MODE_UNSUPPORTED)
    return CodecChoice(VideoCodec.HEVC, pick.name)
}

const val MAX_VIDEO_BITRATE = 40_000_000

/**
 * RN-17: H.265 gets this share of the H.264 bitrate (~40 % fewer bits for the same image: "Arquivos menores").
 * ponytail: one fixed ratio; per-resolution ratios if field tests show 4K needs more.
 */
const val HEVC_PERCENT = 60

/** RN-17: bitrate the encoder asks for (bits/s): [videoBitrate] × quality (× [HEVC_PERCENT] for H.265), at most 40 Mb/s. */
fun effectiveBitrate(width: Int, height: Int, fps: Int, quality: RecordQuality, codec: VideoCodec): Int {
    val hevc = if (codec == VideoCodec.HEVC) HEVC_PERCENT else 100
    return (videoBitrate(width, height, fps).toLong() * quality.percent * hevc / 10_000).coerceAtMost(MAX_VIDEO_BITRATE.toLong()).toInt()
}

/** RN-16 timer choices in minutes, 0 = off. */
val TIMER_MINUTES = listOf(0, 15, 30, 60, 120)

/** RN-16: ms until the timer stops a recording started at [sinceMs] (same clock as [nowMs]); 0 = due, null = off. */
fun timerLeftMs(sinceMs: Long, nowMs: Long, minutes: Int): Long? =
    if (minutes <= 0) null else (sinceMs + minutes * 60_000L - nowMs).coerceAtLeast(0)

/** Seconds of recording that fit in [freeBytes] at the target bitrates (estimate: the encoder is VBR). */
fun recordingSecondsLeft(freeBytes: Long, bitsPerSecond: Int): Long =
    if (freeBytes <= 0 || bitsPerSecond <= 0) 0 else freeBytes * 8 / bitsPerSecond

/** RN-13 memory ceiling of the replay buffer. */
const val REPLAY_MAX_BYTES = 128L * 1024 * 1024

/** RN-13 choices, shortest first. */
val REPLAY_SECONDS = listOf(30, 60, 120)

/**
 * Bytes the replay ring needs for [seconds] at video [bitrateBps] + AAC: one extra GOP (1 s, the ring trims by whole
 * GOPs) and 20 % headroom for the VBR encoder overshooting its target.
 */
fun replayBytes(bitrateBps: Int, seconds: Int): Long = (seconds + 1L) * (bitrateBps + AUDIO_BITRATE) / 8 * 6 / 5

/** RN-13: the durations whose ring fits in [REPLAY_MAX_BYTES] at this bitrate (may be empty, e.g. 4K60). */
fun replayDurations(bitrateBps: Int): List<Int> = REPLAY_SECONDS.filter { replayBytes(bitrateBps, it) <= REPLAY_MAX_BYTES }

/** The wanted duration if it fits, else the longest one that does; null when none fits. */
fun replaySecondsFor(durations: List<Int>, wanted: Int): Int? = durations.lastOrNull { it <= wanted } ?: durations.firstOrNull()

/** §4.6 quality presets, in display order. */
enum class Preset { LOW_LATENCY, BALANCED, BEST_QUALITY }

data class PresetMode(val preset: Preset, val mode: VideoMode, val fps: Int)

/** Below 720p the image is too soft to offer as a preset, even if it is the fastest mode. */
private const val LOW_LATENCY_MIN_HEIGHT = 720
private const val BALANCED_MIN_FPS = 30

/**
 * §4.6: the best mode the device announces for each preset —
 * Menor atraso = highest fps (smallest ≥ 720p at that fps, else the largest); Equilibrado = largest size with
 * ≥ 30 fps, at its lowest fps ≥ 30 (hidden without one); Melhor qualidade = largest size at its highest fps.
 * Two presets landing on the same mode show once: Melhor qualidade, then Menor atraso, win over Equilibrado,
 * since a "balanced" choice equal to an extreme is not a middle ground.
 */
fun presets(modes: List<VideoMode>): List<PresetMode> {
    // MJPEG first (RN-02): minBy/maxBy/minWith keep the first extreme, so MJPEG wins every tie below.
    val options = modes.filter { it.supported }.sortedBy { it.format }.flatMap { m -> m.fpsOptions.map { m to it } }
    if (options.isEmpty()) return emptyList()
    val pixels = { o: Pair<VideoMode, Int> -> o.first.pixels }
    val topFps = options.maxOf { it.second }
    val fastest = options.filter { it.second == topFps }
    val low = fastest.filter { it.first.height >= LOW_LATENCY_MIN_HEIGHT }.minByOrNull(pixels) ?: fastest.maxBy(pixels)
    val balanced = options.filter { it.second >= BALANCED_MIN_FPS }.minWithOrNull(compareByDescending(pixels).thenBy { it.second })
    val best = options.minWith(compareByDescending(pixels).thenByDescending { it.second })
    return listOfNotNull(best.let { Preset.BEST_QUALITY to it }, Preset.LOW_LATENCY to low, balanced?.let { Preset.BALANCED to it })
        .distinctBy { it.second }
        .map { (preset, o) -> PresetMode(preset, o.first, o.second) }
        .sortedBy { it.preset }
}

/** RN-18: one of the app's videos in Movies/ScreenMirror ([id] = MediaStore row; [name] = DISPLAY_NAME). */
data class SavedVideo(val id: Long, val name: String, val addedMs: Long, val durationMs: Long, val sizeBytes: Long) {
    /** What the gallery shows and edits: the name without ".mp4" (§14.3). */
    val title get() = if (name.endsWith(VIDEO_EXTENSION, ignoreCase = true)) name.dropLast(VIDEO_EXTENSION.length) else name
    val replay get() = name.startsWith(REPLAY_PREFIX)
}

const val REPLAY_PREFIX = "Replay_"
const val VIDEO_EXTENSION = ".mp4"
const val VIDEO_NAME_MAX = 80
private const val FORBIDDEN_NAME_CHARS = "/\\:*?\"<>|"

/** §14.3 rename errors, in the order they are checked. */
enum class RenameError { EMPTY, INVALID, TOO_LONG, EXISTS }

/**
 * §14.3: [input] is the new name without ".mp4" (trimmed here); [others] = the other videos' titles. Control
 * characters count as invalid too: they can't be typed, but a paste can carry them.
 */
fun renameError(input: String, others: List<String>): RenameError? {
    val name = input.trim()
    return when {
        name.isEmpty() -> RenameError.EMPTY
        name.startsWith('.') || name.any { it in FORBIDDEN_NAME_CHARS || it.isISOControl() } -> RenameError.INVALID
        name.length > VIDEO_NAME_MAX -> RenameError.TOO_LONG
        others.any { it.equals(name, ignoreCase = true) } -> RenameError.EXISTS
        else -> null
    }
}

/** The DISPLAY_NAME a valid [input] becomes: trimmed, always ".mp4". */
fun videoFileName(input: String) = input.trim() + VIDEO_EXTENSION
