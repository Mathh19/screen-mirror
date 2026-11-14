package io.screenmirror.media

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Rect
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.os.StatFs
import android.provider.MediaStore
import android.view.Surface
import io.screenmirror.domain.AUDIO_BITRATE
import io.screenmirror.domain.Orientation
import io.screenmirror.domain.videoBitrate
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Records the source signal (RN-05) to MP4 in Movies/ScreenMirror via MediaStore (S-08).
 * Video: frames drawn on the H.264 encoder's input surface. Audio: PCM tee → AAC.
 * Thread model: drawFrame() from the decode thread, writeAudio() from the audio thread, stop() from anywhere.
 */
class Recorder private constructor(
    private val context: Context,
    private val uri: Uri,
    private val pfd: ParcelFileDescriptor,
    private val width: Int,
    private val height: Int,
    fps: Int,
    withAudio: Boolean,
    /** Fixed for the whole file: the UI locks rotate/mirror while recording (§12.1). */
    private val orientation: Orientation,
) {
    private val muxer = MediaMuxer(pfd.fileDescriptor, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
    private val video = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
    private val audio = if (withAudio) MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC) else null
    private val inputSurface: Surface
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val frameRect = Rect(0, 0, width, height)

    private val videoLock = Any()
    private val audioLock = Any()
    private val muxerLock = Any()
    private var videoTrack = -1
    private var audioTrack = -1
    private var muxerStarted = false
    @Volatile private var stopped = false
    private var audioBytes = 0L
    private var audioStartUs = -1L

    init {
        val bitrate = videoBitrate(width, height, fps)
        video.configure(
            MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            },
            null, null, MediaCodec.CONFIGURE_FLAG_ENCODE,
        )
        inputSurface = video.createInputSurface()
        audio?.configure(
            MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, AudioMonitor.SAMPLE_RATE, AudioMonitor.CHANNELS).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, AUDIO_BITRATE)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16_384)
            },
            null, null, MediaCodec.CONFIGURE_FLAG_ENCODE,
        )
        video.start()
        audio?.start()
    }

    fun drawFrame(frame: Bitmap) { synchronized(videoLock) {
        if (stopped) return
        val canvas = inputSurface.lockHardwareCanvas()
        try {
            canvas.scale(orientation.scaleX, orientation.scaleY, width / 2f, height / 2f) // I-01, same as the preview
            canvas.drawBitmap(frame, null, frameRect, paint)
        } finally {
            inputSurface.unlockCanvasAndPost(canvas)
        }
        drain(video, isVideo = true, endOfStream = false)
    } }

    fun writeAudio(pcm: ByteArray, len: Int) { synchronized(audioLock) {
        val codec = audio ?: return
        if (stopped) return
        if (audioStartUs < 0) audioStartUs = System.nanoTime() / 1_000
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
        drain(codec, isVideo = false, endOfStream = false)
    } }

    /** Finalizes the file (RN-07). Returns its Uri, or null if nothing was written. */
    fun stop(): Uri? {
        stopped = true
        synchronized(videoLock) {
            runCatching { video.signalEndOfInputStream(); drain(video, isVideo = true, endOfStream = true) }
            runCatching { video.stop() }
            video.release()
            inputSurface.release()
        }
        synchronized(audioLock) {
            audio?.let { codec ->
                runCatching {
                    val index = codec.dequeueInputBuffer(10_000)
                    if (index >= 0) codec.queueInputBuffer(index, 0, 0, audioPtsUs(), MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                    drain(codec, isVideo = false, endOfStream = true)
                }
                runCatching { codec.stop() }
                codec.release()
            }
        }
        val saved = synchronized(muxerLock) {
            val ok = muxerStarted && runCatching { muxer.stop() }.isSuccess
            muxer.release()
            ok
        }
        pfd.close()
        val resolver = context.contentResolver
        return if (saved) {
            resolver.update(uri, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null)
            uri
        } else {
            resolver.delete(uri, null, null)
            null
        }
    }

    private fun audioPtsUs() = audioStartUs + audioBytes * 1_000_000 / (AudioMonitor.SAMPLE_RATE * AudioMonitor.CHANNELS * 2)

    private fun drain(codec: MediaCodec, isVideo: Boolean, endOfStream: Boolean) {
        val info = MediaCodec.BufferInfo()
        var idleTries = 0
        while (true) {
            val index = codec.dequeueOutputBuffer(info, if (endOfStream) 10_000 else 0)
            when {
                index == MediaCodec.INFO_TRY_AGAIN_LATER -> if (!endOfStream || ++idleTries > 100) return
                index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> addTrack(isVideo, codec.outputFormat)
                index >= 0 -> {
                    val out = codec.getOutputBuffer(index)
                    val isConfig = info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
                    if (out != null && info.size > 0 && !isConfig) {
                        synchronized(muxerLock) {
                            if (muxerStarted) muxer.writeSampleData(if (isVideo) videoTrack else audioTrack, out, info)
                        }
                    }
                    codec.releaseOutputBuffer(index, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                }
            }
        }
    }

    private fun addTrack(isVideo: Boolean, format: MediaFormat) { synchronized(muxerLock) {
        if (muxerStarted) return
        if (isVideo) videoTrack = muxer.addTrack(format) else audioTrack = muxer.addTrack(format)
        if (videoTrack >= 0 && (audio == null || audioTrack >= 0)) {
            muxer.start()
            muxerStarted = true
            // Frames before start() were dropped: force a keyframe so the file starts clean.
            video.setParameters(Bundle().apply { putInt(MediaCodec.PARAMETER_KEY_REQUEST_SYNC_FRAME, 0) })
        }
    } }

    companion object {
        /** RN-08 threshold. */
        const val MIN_FREE_BYTES = 500L * 1024 * 1024

        @Suppress("DEPRECATION") // StatFs only needs the shared storage path
        fun freeBytes(): Long = StatFs(Environment.getExternalStorageDirectory().path).availableBytes

        /** Throws IOException (storage) or IllegalStateException / MediaCodec errors (encoder can't do this size). */
        fun start(context: Context, width: Int, height: Int, fps: Int, withAudio: Boolean, orientation: Orientation): Recorder {
            val resolver = context.contentResolver
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, "ScreenMirror_$stamp.mp4")
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/ScreenMirror")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values)
                ?: throw IOException("MediaStore insert failed")
            val pfd = try {
                resolver.openFileDescriptor(uri, "rw") ?: throw IOException("open failed")
            } catch (e: Exception) {
                resolver.delete(uri, null, null); throw e
            }
            return try {
                Recorder(context, uri, pfd, width, height, fps, withAudio, orientation)
            } catch (e: Exception) {
                pfd.close(); resolver.delete(uri, null, null); throw e
            }
        }
    }
}
