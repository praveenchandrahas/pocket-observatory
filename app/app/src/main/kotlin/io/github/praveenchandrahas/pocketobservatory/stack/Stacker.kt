package io.github.praveenchandrahas.pocketobservatory.stack

import android.graphics.Bitmap
import io.github.praveenchandrahas.pocketobservatory.camera.RawFrame
import io.github.praveenchandrahas.pocketobservatory.core.stack.AddResult
import io.github.praveenchandrahas.pocketobservatory.core.stack.LiveStack
import io.github.praveenchandrahas.pocketobservatory.core.stack.RawMosaic
import java.io.ByteArrayOutputStream
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import org.json.JSONObject

/**
 * Runs the live stack on its own thread. Frames arrive from the camera or from a replay; if the
 * previous frame is still being stacked the new one is dropped (and counted), so a slow phone
 * never builds up a queue of 25 MB frames. After each accepted frame the stack is rendered and
 * handed to [publish] with its status.
 *
 * UNTESTED on the phone and on real stars: the stacking itself is tested on the computer with
 * fake star fields and real dark frames (core StackTest).
 */
class Stacker(
  private val onEvent: (String) -> Unit,
  /** Called with the status and a JPEG of the stack after every accepted frame. */
  private val publish: (JSONObject, ByteArray) -> Unit,
  /** Called with the status alone when a frame is turned away. */
  private val publishStatus: (JSONObject) -> Unit,
) {
  private val exec = Executors.newSingleThreadExecutor()
  private val busy = AtomicBoolean(false)
  private val stack = LiveStack()

  @Volatile var enabled = false; private set
  @Volatile var dropped = 0; private set
  @Volatile var lastJpeg: ByteArray? = null; private set
  @Volatile private var status = JSONObject().put("enabled", false).put("frames", 0)
  @Volatile private var gains = floatArrayOf(2.0f, 1f, 1.6f)
  private var stackKey = ""
  private var exposureNs = 0L

  fun setEnabled(on: Boolean) {
    enabled = on
    exec.execute { status = describe(stack.lastResult) }
    onEvent(if (on) "stacking on" else "stacking paused")
  }

  /** Empties the stack; the next frame with enough stars becomes the new reference. */
  fun reset() = exec.execute {
    stack.reset(); dropped = 0; lastJpeg = null; stackKey = ""
    status = describe(null)
    publishStatus(status)
    onEvent("stack cleared")
  }

  fun offer(f: RawFrame) {
    if (!enabled) return
    if (!busy.compareAndSet(false, true)) { dropped++; return }
    exec.execute {
      try { process(f) } catch (e: Throwable) { onEvent("stacking failed: $e") } finally { busy.set(false) }
    }
  }

  private fun process(f: RawFrame) {
    val m = f.meta
    // A mean across different exposures or gains means nothing, so a change starts the stack again.
    // Exposure to the millisecond, in case the reported value wobbles (it doesn't in the recorded sessions).
    val key = "${f.width}x${f.height} ${(m.optLong("exposure_ns") + 500_000) / 1_000_000} ms ISO ${m.optInt("iso")}"
    if (stack.started && key != stackKey) {
      stack.reset(); lastJpeg = null
      onEvent("camera settings changed ($key): stack started again")
    }
    stackKey = key
    exposureNs = m.optLong("exposure_ns")
    val black = m.optJSONArray("black_level")?.let { a -> (0 until a.length()).map { a.optDouble(it, 64.0) }.average().toFloat() } ?: 64f
    val mosaic = RawMosaic(f.width, f.height, f.data, m.optInt("cfa", 3), black, m.optInt("white_level", 1023))
    // The phone reports gains of 1 with white balance off; use rough daylight gains then, as the preview does.
    m.optJSONArray("wb_gains")?.let { g ->
      val r = g.optDouble(0, 1.0).toFloat(); val b = g.optDouble(3, 1.0).toFloat()
      gains = if (r <= 1.01f && b <= 1.01f) floatArrayOf(2.0f, 1f, 1.6f) else floatArrayOf(r, 1f, b)
    }
    val r = stack.add(mosaic)
    if (!r.accepted) {
      status = describe(r)
      publishStatus(status)
      return
    }
    val t0 = System.nanoTime()
    val jpeg = encode(2, 85)
    val st = describe(r).put("render_ms", (System.nanoTime() - t0) / 1_000_000)
    status = st
    if (jpeg == null) { publishStatus(st); return }
    lastJpeg = jpeg
    publish(st, jpeg)
  }

  private fun encode(shrink: Int, quality: Int): ByteArray? {
    val img = stack.render(shrink, gains) ?: return null
    val bmp = Bitmap.createBitmap(img.pixels, img.width, img.height, Bitmap.Config.ARGB_8888)
    val out = ByteArrayOutputStream(img.width * img.height / 3)
    bmp.compress(Bitmap.CompressFormat.JPEG, quality, out)
    bmp.recycle()
    return out.toByteArray()
  }

  /** The stack at full stacking resolution (2048 x 1536 from the 12R), rendered now. */
  fun fullJpeg(): ByteArray? = try {
    exec.submit<ByteArray?> { encode(1, 92) }.get(20, TimeUnit.SECONDS)
  } catch (e: Exception) { null }

  fun status(): JSONObject = JSONObject(status.toString()).put("enabled", enabled).put("dropped", dropped)

  private fun describe(r: AddResult?): JSONObject {
    val o = JSONObject()
      .put("enabled", enabled)
      .put("frames", stack.frames)
      .put("rejected", stack.rejectedFrames)
      .put("dropped", dropped)
      .put("width", stack.width).put("height", stack.height)
      .put("settings", stackKey)
      .put("total_exposure_s", stack.frames * exposureNs / 1e9)
    if (stack.started) {
      val samples = stack.frames.toDouble() * stack.width * stack.height
      o.put("rejected_sample_fraction", if (samples > 0) stack.rejectedSamples / samples else 0.0)
    }
    if (r != null) {
      o.put("last", JSONObject()
        .put("accepted", r.accepted).put("reason", r.reason)
        .put("stars", r.stars).put("matched", r.matched).put("rms_px", r.rmsPx)
        .put("shift_x_px", r.toReference.bx).put("shift_y_px", r.toReference.by).put("rotation_deg", r.toReference.rotationDeg)
        .put("hot_pixels_fixed", r.hotPixelsFixed).put("noise", r.noise.toDouble())
        .put("ms", JSONObject().put("prepare", r.msPrepare).put("detect", r.msDetect).put("align", r.msAlign).put("stack", r.msStack)))
    }
    return o
  }

  fun shutdown() { enabled = false; exec.shutdownNow() }
}
