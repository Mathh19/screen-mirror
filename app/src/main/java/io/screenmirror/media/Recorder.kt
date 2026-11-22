package io.screenmirror.media

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Rect
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.os.SharedMemory
import android.os.StatFs
import android.provider.MediaStore
import android.view.Surface
import io.screenmirror.domain.AUDIO_BITRATE
import io.screenmirror.domain.CodecChoice
import io.screenmirror.domain.HevcEncoder
import io.screenmirror.domain.Orientation
import io.screenmirror.domain.REPLAY_PREFIX
import io.screenmirror.domain.VIDEO_EXTENSION
import io.screenmirror.domain.VideoCodec
import java.io.IOException
import java.nio.ByteBuffer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** BUG-01: what writeAudio does when the PCM byte clock strays from the wall clock. */
internal enum class AudioSync { KEEP, REANCHOR, DROP }

/** Past this the byte clock no longer matches the video: the sound dropped and came back, or the USB clock drifted. */
internal const val MAX_AUDIO_DRIFT_US = 100_000L

/**
 * [ptsUs] = pts the next PCM chunk would get, [nowUs] = when it arrived. Late (a gap, or a slow USB clock) → restart
 * the byte clock at now; early (a fast USB clock) → drop the chunk, since pts can't go back. Bounds A/V drift to
 * [MAX_AUDIO_DRIFT_US] either way.
 */
internal fun audioSync(ptsUs: Long, nowUs: Long): AudioSync = when {
    nowUs - ptsUs > MAX_AUDIO_DRIFT_US -> AudioSync.REANCHOR
    ptsUs - nowUs > MAX_AUDIO_DRIFT_US -> AudioSync.DROP
    else -> AudioSync.KEEP
}

/**
 * ADR-007 encoder session: H.264 or H.265 (RN-17; frames drawn on the encoder's input surface) + AAC (PCM tee), feeding a recording
 * (MP4 from the next keyframe, RN-05) and, when replay is on, the [replay] ring (RN-13). Files go to
 * Movies/ScreenMirror via MediaStore (S-08).
 * Thread model: drawFrame() from the decode thread, writeAudio() from the audio thread, everything else from the worker.
 */
class Recorder(
    private val context: Context,
    private val width: Int,
    private val height: Int,
    fps: Int,
    /** RN-17: video bits/s and codec, fixed for the session (changing them opens a new one). */
    bitrate: Int,
    codec: CodecChoice,
    val withAudio: Boolean,
    /** I-01. Read per frame; the UI locks it while recording (§12.1), the replay just follows it. */
    @Volatile var orientation: Orientation,
    /** Ring size in bytes, 0 = no replay. */
    replayBytes: Int,
    replaySeconds: Int,
) {
    private val video: MediaCodec
    private val audio: MediaCodec?
    private val inputSurface: Surface
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val frameRect = Rect(0, 0, width, height)
    private val videoInfo = MediaCodec.BufferInfo()
    private val audioInfo = MediaCodec.BufferInfo()

    /** Ashmem, so up to 128 MB stays off the Java heap limit and is freed in [close], not by the GC. */
    private val replayMemory: SharedMemory?
    private val replayMap: ByteBuffer?
    val replay: ReplayRing?

    private val videoLock = Any()
    private val audioLock = Any()
    /** Guards [videoFormat], [audioFormat] and [file]. */
    private val muxerLock = Any()
    private var videoFormat: MediaFormat? = null
    private var audioFormat: MediaFormat? = null
    /** The recording in progress, if any. */
    private var file: Mp4File? = null
    @Volatile private var stopped = false
    private var audioBytes = 0L
    private var audioStartUs = -1L

    init {
        // SEC-14: whatever was acquired before a failure is freed here, or each retry would leak up to 128 MB of ashmem.
        var videoCodec: MediaCodec? = null
        var audioCodec: MediaCodec? = null
        var surface: Surface? = null
        var memory: SharedMemory? = null
        var map: ByteBuffer? = null
        try {
            val mime = if (codec.codec == VideoCodec.HEVC) MediaFormat.MIMETYPE_VIDEO_HEVC else MediaFormat.MIMETYPE_VIDEO_AVC
            videoCodec = codec.encoder?.let(MediaCodec::createByCodecName) ?: MediaCodec.createEncoderByType(mime)
            videoCodec.configure(
                MediaFormat.createVideoFormat(mime, width, height).apply {
                    setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                    setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
                    setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                    setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1) // ADR-007: replay cuts on 1 s GOPs
                },
                null, null, MediaCodec.CONFIGURE_FLAG_ENCODE,
            )
            surface = videoCodec.createInputSurface()
            audioCodec = if (withAudio) MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC) else null
            audioCodec?.configure(
                MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, AudioMonitor.SAMPLE_RATE, AudioMonitor.CHANNELS).apply {
                    setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                    setInteger(MediaFormat.KEY_BIT_RATE, AUDIO_BITRATE)
                    setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16_384)
                },
                null, null, MediaCodec.CONFIGURE_FLAG_ENCODE,
            )
            memory = if (replayBytes > 0) SharedMemory.create("replay", replayBytes) else null
            map = memory?.mapReadWrite()
            videoCodec.start()
            audioCodec?.start()
            video = videoCodec
            audio = audioCodec
            inputSurface = surface
            replayMemory = memory
            replayMap = map
            replay = map?.let { ReplayRing(it, replaySeconds * 1_000_000L) }
        } catch (e: Exception) {
            map?.let(SharedMemory::unmap)
            memory?.close()
            surface?.release()
            videoCodec?.release()
            audioCodec?.release()
            throw e
        }
    }

    fun drawFrame(frame: Bitmap) { synchronized(videoLock) {
        if (stopped) return
        val canvas = inputSurface.lockHardwareCanvas()
        try {
            val o = orientation
            canvas.scale(o.scaleX, o.scaleY, width / 2f, height / 2f) // I-01, same as the preview
            canvas.drawBitmap(frame, null, frameRect, paint)
        } finally {
            inputSurface.unlockCanvasAndPost(canvas)
        }
        drain(video, videoInfo, isVideo = true, endOfStream = false)
    } }

    fun writeAudio(pcm: ByteArray, len: Int) { synchronized(audioLock) {
        val codec = audio ?: return
        if (stopped) return
        val now = System.nanoTime() / 1_000
        if (audioStartUs < 0) audioStartUs = now
        when (audioSync(audioPtsUs(), now)) {
            AudioSync.KEEP -> {}
            AudioSync.REANCHOR -> { audioStartUs = now; audioBytes = 0 }
            AudioSync.DROP -> return
        }
        var offset = 0
        while (offset < len) {
            val index = codec.dequeueInputBuffer(5_000)
            // Encoder saturated: drop the rest rather than block playback, but keep the clock moving (BUG-05).
            val input = if (index >= 0) codec.getInputBuffer(index) else null
            if (input == null) { audioBytes += len - offset; break }
            input.clear()
            val n = minOf(input.remaining(), len - offset)
            input.put(pcm, offset, n)
            codec.queueInputBuffer(index, 0, n, audioPtsUs(), 0)
            audioBytes += n
            offset += n
        }
        drain(codec, audioInfo, isVideo = false, endOfStream = false)
    } }

    /** Opens a new MP4; samples go in from the next keyframe. Throws IOException (storage) or MediaMuxer errors. */
    fun startRecording() {
        val f = Mp4File.create(context, "ScreenMirror_")
        synchronized(muxerLock) {
            file?.let { f.finish(context, keep = false); error("already recording") }
            file = f
            startIfReady(f)
        }
    }

    /** Finalizes the recording (RN-07); the session keeps encoding for the replay. Returns null if nothing was written. */
    fun stopRecording(): Uri? = synchronized(muxerLock) { file.also { file = null } }?.finish(context, keep = true)

    /**
     * RN-13: writes the replay ring to a new MP4. The ring keeps its content (BUG-02) and goes on from the next
     * keyframe, which is asked for right away. Throws when there is nothing buffered or the file can't be written.
     */
    fun saveReplay(): Uri {
        val ring = checkNotNull(replay) { "replay off" }
        val snap = ring.snapshot() ?: throw IOException("replay vazio")
        try {
            val (v, a) = synchronized(muxerLock) { videoFormat to audioFormat }
            val f = Mp4File.create(context, REPLAY_PREFIX)
            val written = runCatching { f.write(snap, checkNotNull(v), a) }
            val uri = f.finish(context, keep = written.isSuccess)
            written.getOrThrow()
            return uri ?: throw IOException("replay vazio")
        } finally {
            ring.resume()
            runCatching { requestKeyframe() }
        }
    }

    /** Flushes both encoders, finalizes any recording (RN-07) and frees everything. Returns the recording's Uri. */
    fun close(): Uri? {
        stopped = true
        synchronized(videoLock) {
            runCatching { video.signalEndOfInputStream(); drain(video, videoInfo, isVideo = true, endOfStream = true) }
            runCatching { video.stop() }
            video.release()
            inputSurface.release()
        }
        synchronized(audioLock) {
            audio?.let { codec ->
                runCatching {
                    val index = codec.dequeueInputBuffer(10_000)
                    if (index >= 0) codec.queueInputBuffer(index, 0, 0, audioPtsUs(), MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                    drain(codec, audioInfo, isVideo = false, endOfStream = true)
                }
                runCatching { codec.stop() }
                codec.release()
            }
        }
        val uri = stopRecording()
        // Safe: both locks were taken after `stopped`, so no thread pushes into the ring anymore.
        replayMap?.let(SharedMemory::unmap)
        replayMemory?.close()
        return uri
    }

    private fun audioPtsUs() = audioStartUs + audioBytes * 1_000_000 / (AudioMonitor.SAMPLE_RATE * AudioMonitor.CHANNELS * 2)

    private fun drain(codec: MediaCodec, info: MediaCodec.BufferInfo, isVideo: Boolean, endOfStream: Boolean) {
        var idleTries = 0
        while (true) {
            val index = codec.dequeueOutputBuffer(info, if (endOfStream) 10_000 else 0)
            when {
                index == MediaCodec.INFO_TRY_AGAIN_LATER -> if (!endOfStream || ++idleTries > 100) return
                index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> synchronized(muxerLock) {
                    if (isVideo) videoFormat = codec.outputFormat else audioFormat = codec.outputFormat
                    file?.let(::startIfReady)
                }
                index >= 0 -> {
                    val out = codec.getOutputBuffer(index)
                    val isConfig = info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
                    if (out != null && info.size > 0 && !isConfig) {
                        val key = isVideo && info.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME != 0
                        synchronized(muxerLock) { file?.writeLive(out, info, isVideo, key) }
                        // getOutputBuffer() sets position/limit to the sample, and the muxer doesn't move them.
                        replay?.push(out, info.presentationTimeUs, isVideo, key)
                    }
                    codec.releaseOutputBuffer(index, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                }
            }
        }
    }

    /** Under [muxerLock]: starts the recording's muxer once every track has its format. */
    private fun startIfReady(f: Mp4File) {
        if (f.started) return
        val v = videoFormat ?: return
        val a = audioFormat
        if (withAudio && a == null) return
        f.start(v, a)
        requestKeyframe() // the file waits for a keyframe; ask for one now instead of up to a GOP later
    }

    private fun requestKeyframe() = video.setParameters(Bundle().apply { putInt(MediaCodec.PARAMETER_KEY_REQUEST_SYNC_FRAME, 0) })

    /** One MP4 in MediaStore, pending until [finish]. */
    private class Mp4File(private val uri: Uri, private val pfd: ParcelFileDescriptor) {
        private val muxer = MediaMuxer(pfd.fileDescriptor, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        private var videoTrack = -1
        private var audioTrack = -1
        var started = false
            private set
        /** pts of the first written keyframe; -1 until then. Audio before it is dropped so both tracks start together. */
        private var firstVideoPtsUs = -1L

        fun start(videoFormat: MediaFormat, audioFormat: MediaFormat?) {
            videoTrack = muxer.addTrack(videoFormat)
            if (audioFormat != null) audioTrack = muxer.addTrack(audioFormat)
            muxer.start()
            started = true
        }

        fun writeLive(data: ByteBuffer, info: MediaCodec.BufferInfo, isVideo: Boolean, key: Boolean) {
            if (!started) return
            if (isVideo) {
                if (firstVideoPtsUs < 0) { if (!key) return; firstVideoPtsUs = info.presentationTimeUs }
                muxer.writeSampleData(videoTrack, data, info)
            } else if (audioTrack >= 0 && firstVideoPtsUs >= 0 && info.presentationTimeUs >= firstVideoPtsUs) {
                muxer.writeSampleData(audioTrack, data, info)
            }
        }

        /** The ring already starts at a keyframe with audio aligned to it. */
        fun write(snap: ReplayRing.Snapshot, videoFormat: MediaFormat, audioFormat: MediaFormat?) {
            start(videoFormat, audioFormat?.takeIf { snap.samples.any { !it.video } })
            val info = MediaCodec.BufferInfo()
            for (s in snap.samples) {
                val track = if (s.video) videoTrack else audioTrack
                if (track < 0) continue
                info.set(s.offset, s.size, s.ptsUs, if (s.key) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
                muxer.writeSampleData(track, snap.data, info) // the muxer reads info.offset..size, not position/limit
            }
        }

        /** Publishes the file ([keep] and something muxed) or deletes it. Returns its Uri when published. */
        fun finish(context: Context, keep: Boolean): Uri? {
            val ok = keep && started && runCatching { muxer.stop() }.isSuccess
            muxer.release()
            pfd.close()
            val resolver = context.contentResolver
            return if (ok) {
                resolver.update(uri, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null)
                uri
            } else {
                resolver.delete(uri, null, null)
                null
            }
        }

        companion object {
            /** [prefix] + timestamp, pending in Movies/ScreenMirror. Throws IOException when MediaStore refuses. */
            fun create(context: Context, prefix: String): Mp4File {
                val resolver = context.contentResolver
                val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                val values = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, "$prefix$stamp$VIDEO_EXTENSION")
                    put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                    put(MediaStore.Video.Media.RELATIVE_PATH, VIDEO_DIR)
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
                val uri = resolver.insert(videoCollection(), values)
                    ?: throw IOException("MediaStore insert failed")
                return try {
                    val pfd = resolver.openFileDescriptor(uri, "rw") ?: throw IOException("open failed")
                    try { Mp4File(uri, pfd) } catch (e: Exception) { pfd.close(); throw e }
                } catch (e: Exception) {
                    resolver.delete(uri, null, null); throw e
                }
            }
        }
    }

    companion object {
        /** RN-08 threshold. */
        const val MIN_FREE_BYTES = 500L * 1024 * 1024

        /**
         * RN-17: the device's HEVC encoders that take surface input; [HevcEncoder.fits] = can do [width]×[height]@[fps]
         * (false for 0×0). MediaCodecList caches the codec infos after the first call, so this is cheap.
         */
        fun hevcEncoders(width: Int, height: Int, fps: Int): List<HevcEncoder> =
            MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.filter { info ->
                info.isEncoder && !info.isAlias && info.supportedTypes.any { it.equals(MediaFormat.MIMETYPE_VIDEO_HEVC, ignoreCase = true) }
            }.mapNotNull { info ->
                val caps = runCatching { info.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_HEVC) }.getOrNull() ?: return@mapNotNull null
                if (MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface !in caps.colorFormats) return@mapNotNull null
                val fits = width > 0 && caps.videoCapabilities?.areSizeAndRateSupported(width, height, fps.toDouble()) == true
                HevcEncoder(info.name, info.isHardwareAccelerated, fits)
            }

        @Suppress("DEPRECATION") // StatFs only needs the shared storage path
        fun freeBytes(): Long = StatFs(Environment.getExternalStorageDirectory().path).availableBytes
    }
}
