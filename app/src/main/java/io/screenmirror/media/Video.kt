package io.screenmirror.media

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Paint
import android.graphics.RectF
import android.os.SystemClock
import android.util.Log
import android.view.Surface
import io.screenmirror.domain.Orientation
import io.screenmirror.domain.ScaleMode
import io.screenmirror.domain.VideoFormat
import io.screenmirror.domain.VideoMode
import io.screenmirror.domain.Zoom
import io.screenmirror.domain.scaleBounds
import io.screenmirror.usb.UvcNative

/** Draws frames on the preview surface with GPU scaling (ADR-003, RF-04). */
class FrameRenderer(private val background: Int) {
    private val lock = Any()
    private var surface: Surface? = null
    private var width = 0
    private var height = 0
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val dst = RectF()

    @Volatile var scale = ScaleMode.FIT
    @Volatile var orientation = Orientation()
    /** I-02: screen only, the recorder never sees it. */
    @Volatile var zoom = Zoom()

    fun attach(surface: Surface, width: Int, height: Int) = synchronized(lock) {
        this.surface = surface; this.width = width; this.height = height
    }

    /** Must be called from surfaceDestroyed: blocks until any in-progress draw finishes. */
    fun detach() = synchronized(lock) { surface = null }

    fun draw(frame: Bitmap) { synchronized(lock) {
        val s = surface?.takeIf { it.isValid } ?: return
        val canvas = try { s.lockHardwareCanvas() } catch (e: IllegalStateException) { return }
        try {
            canvas.drawColor(background)
            val b = scaleBounds(scale, frame.width, frame.height, width, height)
            val z = zoom
            val cx = width / 2f
            val cy = height / 2f
            dst.set(z.x(b.left, cx), z.y(b.top, cy), z.x(b.right, cx), z.y(b.bottom, cy))
            val o = orientation
            canvas.scale(o.scaleX, o.scaleY, dst.centerX(), dst.centerY()) // a fresh canvas each frame: no restore needed
            canvas.drawBitmap(frame, null, dst, paint)
        } finally {
            s.unlockCanvasAndPost(canvas)
        }
    } }
}

/**
 * Pulls frames from the native stream into a reused Bitmap — MJPEG via the system libjpeg-turbo,
 * YUY2 via [yuy2ToArgb] (RN-02) — and fans them out to the preview and the recorder.
 */
class VideoPipeline(
    private val renderer: FrameRenderer,
    private val onFps: (Int) -> Unit,
    /** Called on the video thread; the argument is the reason when the loop crashed, null on a plain stream end. */
    private val onSignalLost: (String?) -> Unit,
) {
    /** ADR-007 encoder session (recording and/or replay), null when neither is on. */
    @Volatile var recorder: Recorder? = null
    @Volatile private var running = false
    private var thread: Thread? = null

    /**
     * Caller must call [stop] BEFORE starting the native stream: stop() also stops the native side,
     * so calling it here would kill the stream that was just started ("sinal perdido" on every connect).
     */
    fun start(mode: VideoMode, maxFrameBytes: Int) {
        check(thread == null) { "VideoPipeline already running" }
        if (mode.format == VideoFormat.YUY2) {
            // Hostile descriptor sizes must fail here, not as an OOM or as silently dropped frames (S-02).
            require(mode.width % 2 == 0 && mode.width.toLong() * mode.height * 2 in 1..maxFrameBytes) {
                "YUY2 ${mode.label} does not fit $maxFrameBytes bytes"
            }
        }
        running = true
        thread = Thread({ guardedLoop(mode, maxFrameBytes) }, "video-decode").apply { start() }
    }

    /** Stops the native stream too; `running` is cleared first so the loop doesn't report signal loss. */
    fun stop() {
        running = false
        UvcNative.stop()
        thread?.join()
        thread = null
    }

    /** An uncaught exception here would kill the process; treat it as signal loss instead. */
    private fun guardedLoop(mode: VideoMode, maxFrameBytes: Int) {
        try {
            loop(mode, maxFrameBytes)
        } catch (e: Exception) {
            Log.w(TAG, "video loop failed", e)
            if (running) onSignalLost(e.message ?: e.javaClass.simpleName)
        }
    }

    private fun loop(mode: VideoMode, maxFrameBytes: Int) {
        val buf = ByteArray(maxFrameBytes)
        val opts = BitmapFactory.Options().apply { inMutable = true; inPreferredConfig = Bitmap.Config.ARGB_8888 }
        val yuy2 = mode.format == VideoFormat.YUY2
        val (w, h) = mode.width to mode.height
        val pixels = if (yuy2) IntArray(w * h) else null
        val rgb = if (yuy2) Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888) else null
        var frames = 0
        var windowStart = SystemClock.elapsedRealtime()
        while (running) {
            val n = UvcNative.nextFrame(buf, 500)
            if (n == -1) {
                if (running) onSignalLost(null)
                break
            }
            if (n <= 0) continue
            val bitmap = if (pixels != null && rgb != null) {
                if (!yuy2ToArgb(buf, n, w, h, pixels)) continue // short frame: skip
                rgb.apply { setPixels(pixels, 0, w, 0, 0, w, h) }
            } else {
                decode(buf, n, opts)?.also { opts.inBitmap = it } ?: continue // corrupt JPEG: skip frame
            }
            renderer.draw(bitmap)
            recorder?.drawFrame(bitmap)
            frames++
            val now = SystemClock.elapsedRealtime()
            if (now - windowStart >= 1_000) {
                onFps(frames)
                frames = 0
                windowStart = now
            }
        }
    }

    private fun decode(buf: ByteArray, len: Int, opts: BitmapFactory.Options): Bitmap? = try {
        BitmapFactory.decodeByteArray(buf, 0, len, opts)
    } catch (e: IllegalArgumentException) {
        opts.inBitmap = null // resolution changed: reused bitmap no longer fits
        BitmapFactory.decodeByteArray(buf, 0, len, opts)
    }

    private companion object { const val TAG = "VideoPipeline" }
}
