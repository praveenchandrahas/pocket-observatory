package io.github.praveenchandrahas.pocketobservatory.core.stack

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** A detected star: centroid in pixels of the plane it was found in, flux above background, peak. */
class Star(val x: Double, val y: Double, val flux: Double, val peak: Float)

/** Result of looking for stars in one plane. */
class Detection(
  val stars: List<Star>,
  /** Background-subtracted noise of the plane, same units as the plane. */
  val noise: Float,
  /** Median background level. */
  val background: Float,
)

/**
 * Finds stars in a luminance plane: removes a smooth background measured on a grid of tiles,
 * measures the noise, and keeps local peaks well above it, with their centroids.
 */
object StarFinder {
  /**
   * [sigma] is the detection threshold in units of the noise; [maxStars] keeps the brightest.
   * Peaks closer than [minSeparation] pixels to a brighter one are dropped.
   */
  fun detect(
    lum: FloatArray, width: Int, height: Int,
    sigma: Float = 5f, maxStars: Int = 200, tile: Int = 64, minSeparation: Double = 3.0,
  ): Detection {
    val (sub, bgMedian) = subtractBackground(lum, width, height, tile)
    val noise = noiseOf(sub)
    val threshold = sigma * noise
    val found = ArrayList<Star>()
    val r = 3
    for (y in r until height - r) {
      val row = y * width
      for (x in r until width - r) {
        val v = sub[row + x]
        if (v <= threshold) continue
        // Local maximum over the 3x3 neighbourhood; ties go to the first pixel in scan order.
        if (v < sub[row + x + 1] || v < sub[row + x + width] || v < sub[row + x + width - 1] || v < sub[row + x + width + 1]) continue
        if (v <= sub[row + x - 1] || v <= sub[row + x - width] || v <= sub[row + x - width - 1] || v <= sub[row + x - width + 1]) continue
        // A real star has some light in its neighbours; a lone bright pixel is noise or a cosmic ray.
        // Kept loose (1 sigma), because a sharp star on half-size planes lights its neighbours only weakly.
        var lit = 0
        for (dy in -1..1) for (dx in -1..1) if ((dx != 0 || dy != 0) && sub[row + dy * width + x + dx] > noise) lit++
        if (lit < 2) continue
        var sx = 0.0; var sy = 0.0; var s = 0.0
        for (dy in -r..r) for (dx in -r..r) {
          val q = sub[(y + dy) * width + x + dx]
          if (q > 0f) { sx += q * dx; sy += q * dy; s += q }
        }
        if (s <= 0.0) continue
        found += Star(x + sx / s, y + sy / s, s, v)
      }
    }
    found.sortByDescending { it.flux }
    val kept = ArrayList<Star>()
    val sep2 = minSeparation * minSeparation
    for (st in found) {
      if (kept.size >= maxStars) break
      if (kept.none { (it.x - st.x) * (it.x - st.x) + (it.y - st.y) * (it.y - st.y) < sep2 }) kept += st
    }
    return Detection(kept, noise, bgMedian)
  }

  /**
   * Subtracts a smooth background: the median of each [tile] x [tile] block, interpolated
   * bilinearly between block centres. Returns the result and the overall median background.
   */
  fun subtractBackground(v: FloatArray, width: Int, height: Int, tile: Int = 64): Pair<FloatArray, Float> {
    val tx = max(1, (width + tile - 1) / tile); val ty = max(1, (height + tile - 1) / tile)
    val med = FloatArray(tx * ty)
    val buf = FloatArray(tile * tile)
    for (j in 0 until ty) for (i in 0 until tx) {
      var n = 0
      val x1 = min(width, (i + 1) * tile); val y1 = min(height, (j + 1) * tile)
      var y = j * tile
      while (y < y1) { var x = i * tile; while (x < x1) { buf[n++] = v[y * width + x]; x += 2 }; y += 2 }
      med[j * tx + i] = median(buf, n)
    }
    val out = FloatArray(width * height)
    for (y in 0 until height) {
      val fy = ((y + 0.5) / tile - 0.5).coerceIn(0.0, (ty - 1).toDouble())
      val j0 = fy.toInt(); val j1 = min(ty - 1, j0 + 1); val wy = (fy - j0).toFloat()
      for (x in 0 until width) {
        val fx = ((x + 0.5) / tile - 0.5).coerceIn(0.0, (tx - 1).toDouble())
        val i0 = fx.toInt(); val i1 = min(tx - 1, i0 + 1); val wx = (fx - i0).toFloat()
        val top = med[j0 * tx + i0] * (1 - wx) + med[j0 * tx + i1] * wx
        val bot = med[j1 * tx + i0] * (1 - wx) + med[j1 * tx + i1] * wx
        out[y * width + x] = v[y * width + x] - (top * (1 - wy) + bot * wy)
      }
    }
    return out to median(med.copyOf(), med.size)
  }

  /** Robust noise of a background-subtracted plane: 1.4826 x the median absolute deviation, sampled. */
  fun noiseOf(sub: FloatArray): Float {
    val step = max(1, sub.size / 20000)
    val n = (sub.size + step - 1) / step
    val a = FloatArray(n)
    var k = 0; var i = 0
    while (i < sub.size && k < n) { a[k++] = sub[i]; i += step }
    val m = median(a.copyOf(k), k)
    for (j in 0 until k) a[j] = abs(a[j] - m)
    return max(1e-3f, 1.4826f * median(a, k))
  }

  /** Median of the first [n] values; reorders the array. */
  fun median(a: FloatArray, n: Int): Float {
    if (n <= 0) return 0f
    java.util.Arrays.sort(a, 0, n)
    return if (n % 2 == 1) a[n / 2] else (a[n / 2 - 1] + a[n / 2]) / 2f
  }
}
