package io.screenmirror.media

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Paint
import android.graphics.RectF
import android.os.SystemClock
import android.view.Surface
import io.screenmirror.domain.ScaleMode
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
            dst.set(b.left, b.top, b.right, b.bottom)
            canvas.drawBitmap(frame, null, dst, paint)
        } finally {
            s.unlockCanvasAndPost(canvas)
        }
    } }
}

/**
 * Pulls MJPEG frames from the native stream, decodes them into a reused Bitmap
 * (system libjpeg-turbo) and fans them out to the preview and the recorder.
 */
class VideoPipeline(
    private val renderer: FrameRenderer,
    private val onFps: (Int) -> Unit,
    private val onSignalLost: () -> Unit,
) {
    @Volatile var recorder: Recorder? = null
    @Volatile private var running = false
    private var thread: Thread? = null

    /**
     * Caller must call [stop] BEFORE starting the native stream: stop() also stops the native side,
     * so calling it here would kill the stream that was just started ("sinal perdido" on every connect).
     */
    fun start(maxFrameBytes: Int) {
        check(thread == null) { "VideoPipeline already running" }
        running = true
        thread = Thread({ loop(maxFrameBytes) }, "video-decode").apply { start() }
    }

    /** Stops the native stream too; `running` is cleared first so the loop doesn't report signal loss. */
    fun stop() {
        running = false
        UvcNative.stop()
        thread?.join()
        thread = null
    }

    private fun loop(maxFrameBytes: Int) {
        val buf = ByteArray(maxFrameBytes)
        val opts = BitmapFactory.Options().apply { inMutable = true; inPreferredConfig = Bitmap.Config.ARGB_8888 }
        var frames = 0
        var windowStart = SystemClock.elapsedRealtime()
        while (running) {
            val n = UvcNative.nextFrame(buf, 500)
            if (n == -1) {
                if (running) onSignalLost()
                break
            }
            if (n <= 0) continue
            val bitmap = decode(buf, n, opts) ?: continue // corrupt JPEG: skip frame
            opts.inBitmap = bitmap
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
}
