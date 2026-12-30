package io.github.praveenchandrahas.pocketobservatory.camera

import android.graphics.Bitmap
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import org.json.JSONObject

/** Turns a RAW Bayer frame into a small, stretched JPEG for the remote screen. */
object Preview {
  /** Simple measurements made while rendering, reported alongside the picture. */
  class Stats(val meanRaw: Double, val maxRaw: Int, val saturatedFraction: Double)

  /**
   * [bin] is the number of 2x2 Bayer cells averaged per output pixel along each side
   * (2 gives 1024x768 from a 4096x3072 frame). The stretch maps the 5th percentile to
   * black and the 99.9th to white, so a dark sky still shows its stars.
   */
  fun render(f: RawFrame, bin: Int = 2, quality: Int = 80): Pair<ByteArray, Stats> {
    val cfa = f.meta.optInt("cfa", 3)
    val white = f.meta.optInt("white_level", 1023)
    val blackArr = f.meta.optJSONArray("black_level")
    val black = blackArr?.optDouble(0, 64.0)?.toFloat() ?: 64f
    val gains = f.meta.optJSONArray("wb_gains")
    // With white balance switched off the phone reports gains of 1, which would leave the
    // picture green. Fall back to rough daylight gains for this sensor in that case.
    var gr = gains?.optDouble(0, 1.0)?.toFloat() ?: 1f
    var gb = gains?.optDouble(3, 1.0)?.toFloat() ?: 1f
    if (gr <= 1.01f && gb <= 1.01f) { gr = 2.0f; gb = 1.6f }

    // Position of red and blue inside the 2x2 cell (x + 2*y). Values follow Camera2:
    // 0 RGGB, 1 GRBG, 2 GBRG, 3 BGGR.
    val rPos = when (cfa) { 0 -> 0; 1 -> 1; 2 -> 2; else -> 3 }
    val bPos = 3 - rPos

    val step = bin * 2
    val ow = f.width / step; val oh = f.height / step
    val r = FloatArray(ow * oh); val g = FloatArray(ow * oh); val b = FloatArray(ow * oh)
    val d = f.data; val w = f.width
    var sum = 0.0; var maxRaw = 0; var saturated = 0L
    val nCells = (bin * bin).toFloat()

    for (oy in 0 until oh) {
      for (ox in 0 until ow) {
        var sr = 0f; var sg = 0f; var sb = 0f
        for (cy in 0 until bin) {
          val row = (oy * step + cy * 2) * w
          for (cx in 0 until bin) {
            val i = row + ox * step + cx * 2
            val p0 = d[i].toInt() and 0xFFFF; val p1 = d[i + 1].toInt() and 0xFFFF
            val p2 = d[i + w].toInt() and 0xFFFF; val p3 = d[i + w + 1].toInt() and 0xFFFF
            val m = max(max(p0, p1), max(p2, p3))
            if (m > maxRaw) maxRaw = m
            if (m >= white) saturated++
            sum += p0 + p1 + p2 + p3
            val red = when (rPos) { 0 -> p0; 1 -> p1; 2 -> p2; else -> p3 }
            val blue = when (bPos) { 0 -> p0; 1 -> p1; 2 -> p2; else -> p3 }
            sr += red; sb += blue; sg += (p0 + p1 + p2 + p3 - red - blue) * 0.5f
          }
        }
        val o = oy * ow + ox
        r[o] = (sr / nCells - black) * gr
        g[o] = sg / nCells - black
        b[o] = (sb / nCells - black) * gb
      }
    }

    val lo = FloatArray(3); var hi = 1f
    for ((c, ch) in arrayOf(r, g, b).withIndex()) {
      val (p5, p999) = percentiles(ch, white * 2.5f)
      lo[c] = p5; hi = max(hi, p999 - p5)
    }
    val lut = IntArray(1025) { ((it / 1024.0).pow(1 / 2.2) * 255).toInt().coerceIn(0, 255) }
    val px = IntArray(ow * oh)
    for (i in px.indices) {
      val rr = lut[(min(max((r[i] - lo[0]) / hi, 0f), 1f) * 1024).toInt()]
      val gg = lut[(min(max((g[i] - lo[1]) / hi, 0f), 1f) * 1024).toInt()]
      val bb = lut[(min(max((b[i] - lo[2]) / hi, 0f), 1f) * 1024).toInt()]
      px[i] = (0xFF shl 24) or (rr shl 16) or (gg shl 8) or bb
    }
    val bmp = Bitmap.createBitmap(px, ow, oh, Bitmap.Config.ARGB_8888)
    val out = ByteArrayOutputStream(ow * oh / 4)
    bmp.compress(Bitmap.CompressFormat.JPEG, quality, out)
    bmp.recycle()
    val cells = ow.toLong() * oh * bin * bin
    return out.toByteArray() to Stats(sum / (cells * 4), maxRaw, saturated.toDouble() / cells)
  }

  /** 5th and 99.9th percentiles from a coarse histogram. */
  private fun percentiles(v: FloatArray, top: Float): Pair<Float, Float> {
    val bins = 4096
    val hist = IntArray(bins)
    val scale = bins / (top + 64f)
    for (x in v) hist[((x + 64f) * scale).toInt().coerceIn(0, bins - 1)]++
    val lowTarget = (v.size * 0.05).toInt(); val highTarget = (v.size * 0.999).toInt()
    var acc = 0; var p5 = 0f; var p999 = top; var gotLow = false
    for (i in 0 until bins) {
      acc += hist[i]
      if (!gotLow && acc >= lowTarget) { p5 = i / scale - 64f; gotLow = true }
      if (acc >= highTarget) { p999 = (i + 1) / scale - 64f; break }
    }
    return p5 to p999
  }

  fun statsJson(s: Stats): JSONObject =
    JSONObject().put("mean_raw", s.meanRaw).put("max_raw", s.maxRaw).put("saturated_fraction", s.saturatedFraction)
}
