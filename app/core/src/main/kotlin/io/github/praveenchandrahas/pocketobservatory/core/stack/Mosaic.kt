package io.github.praveenchandrahas.pocketobservatory.core.stack

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * One RAW frame as the sensor delivers it: a Bayer mosaic of unsigned 16-bit samples, row-major,
 * no padding. Plain data so the stacker does not depend on Android.
 *
 * [cfa] follows Camera2's SENSOR_INFO_COLOR_FILTER_ARRANGEMENT: 0 RGGB, 1 GRBG, 2 GBRG, 3 BGGR
 * (the 12R's main camera is 3).
 */
class RawMosaic(
  val width: Int,
  val height: Int,
  val data: ShortArray,
  val cfa: Int = 3,
  val blackLevel: Float = 64f,
  val whiteLevel: Int = 1023,
) {
  init {
    require(width % 2 == 0 && height % 2 == 0) { "mosaic size must be even" }
    require(data.size >= width * height)
  }

  /** Position of red inside the 2x2 cell (x + 2*y); blue is diagonally opposite. */
  private val rPos = when (cfa) { 0 -> 0; 1 -> 1; 2 -> 2; else -> 3 }

  /**
   * Read noise of the mosaic in DN, estimated from differences between same-colour pixels two
   * apart on a sparse grid. Stars and hot pixels barely move the median.
   */
  fun noiseDn(): Float {
    val diffs = FloatArray(4096)
    var n = 0
    val rows = max(1, height / 64)
    outer@ for (yi in 0 until 64) {
      val y = 2 + yi * rows
      if (y >= height - 2) break
      val cols = max(1, (width - 4) / 64)
      for (xi in 0 until 64) {
        val x = xi * cols
        if (x + 2 >= width) break
        diffs[n++] = abs(px(x, y) - px(x + 2, y)).toFloat()
        if (n == diffs.size) break@outer
      }
    }
    if (n == 0) return 1f
    val d = diffs.copyOf(n); d.sort()
    // MAD of a difference of two samples: sigma = 1.4826 * median / sqrt(2).
    return max(0.5f, (1.4826f * d[n / 2] / sqrt(2f)))
  }

  private fun px(x: Int, y: Int): Int = data[y * width + x].toInt() and 0xFFFF

  /** Middle two of four, averaged: a median that ignores one outlier on each side. */
  private fun mid4(a: Int, b: Int, c: Int, d: Int): Float {
    val lo = min(min(a, b), min(c, d)); val hi = max(max(a, b), max(c, d))
    return (a + b + c + d - lo - hi) / 2f
  }

  /** How far a pixel stands above its four same-colour neighbours two pixels away. */
  private fun excess(x: Int, y: Int): Float =
    px(x, y) - mid4(px(x - 2, y), px(x + 2, y), px(x, y - 2), px(x, y + 2))

  /**
   * True if (x, y) is a hot pixel: far above its same-colour neighbours while the two pixels
   * touching it on one axis (left and right, or above and below) are not raised. A star, even a
   * sharp one, spreads light into all four touching pixels; a hot pixel does not, and neither does
   * a short row or column of them, which the 12R has. [noise] is the read noise, so that noise in
   * the neighbours doesn't hide a hot pixel. Needs 3 pixels of margin.
   */
  private fun isHot(x: Int, y: Int, threshold: Float, noise: Float): Boolean {
    val e = excess(x, y)
    if (e <= threshold) return false
    val limit = max(HOT_NEIGHBOUR_FRACTION * e, HOT_NEIGHBOUR_SIGMA * noise)
    return (excess(x - 1, y) < limit && excess(x + 1, y) < limit) || (excess(x, y - 1) < limit && excess(x, y + 1) < limit)
  }

  /**
   * Converts to one RGB sample per 2x2 cell (no interpolation, half the size each way), with the
   * black level removed. Green is the mean of the two greens. With [fixHotPixels], hot pixels are
   * replaced by the median of their same-colour neighbours first; [hotSigma] is the threshold in
   * units of the read noise.
   */
  fun toPlanes(fixHotPixels: Boolean = true, hotSigma: Float = 6f): Planes {
    val w2 = width / 2; val h2 = height / 2
    val r = FloatArray(w2 * h2); val g = FloatArray(w2 * h2); val b = FloatArray(w2 * h2)
    val noise = noiseDn()
    val threshold = hotSigma * noise
    val quick = threshold * 0.8f
    var fixed = 0
    val bPos = 3 - rPos
    for (cy in 0 until h2) {
      for (cx in 0 until w2) {
        var red = 0f; var blue = 0f; var green = 0f
        for (k in 0 until 4) {
          val x = 2 * cx + (k and 1); val y = 2 * cy + (k shr 1)
          var v = px(x, y).toFloat()
          if (fixHotPixels && x >= 3 && y >= 3 && x < width - 3 && y < height - 3) {
            // Cheap test first: only pixels well above the lower of their left and right same-colour
            // neighbours (the lower, so that two hot pixels side by side don't hide each other).
            if (v - min(px(x - 2, y), px(x + 2, y)) > quick && isHot(x, y, threshold, noise)) {
              v = mid4(px(x - 2, y), px(x + 2, y), px(x, y - 2), px(x, y + 2))
              fixed++
            }
          }
          when (k) { rPos -> red = v; bPos -> blue = v; else -> green += v }
        }
        val o = cy * w2 + cx
        r[o] = red - blackLevel; g[o] = green / 2f - blackLevel; b[o] = blue - blackLevel
      }
    }
    return Planes(w2, h2, r, g, b, hotPixelsFixed = fixed)
  }

  companion object {
    // These two trade faint sharp stars against warm pixels. Lower values keep more faint stars
    // and let more warm pixels through; they are set to keep stars, with a hot-pixel map from
    // dark frames (not built yet) meant to catch the rest. See StackTest.
    /** A touching pixel raised by less than this fraction of the centre's excess counts as not raised. */
    const val HOT_NEIGHBOUR_FRACTION = 0.1f
    /** ...or by less than this many times the read noise, whichever is larger. */
    const val HOT_NEIGHBOUR_SIGMA = 1.5f
  }
}

/** Three colour planes of the same size, black level already removed. */
class Planes(
  val width: Int,
  val height: Int,
  val r: FloatArray,
  val g: FloatArray,
  val b: FloatArray,
  val hotPixelsFixed: Int = 0,
) {
  /** Luminance as the plain mean of the three channels. */
  fun luminance(): FloatArray = FloatArray(width * height) { (r[it] + g[it] + b[it]) / 3f }
}
