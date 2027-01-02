package io.github.praveenchandrahas.pocketobservatory.core.stack

import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * A similarity transform of the plane: rotation, uniform scale and shift, written as the complex
 * map p' = a p + b with a = ax + i ay and b = bx + i by.
 */
data class Similarity(val ax: Double = 1.0, val ay: Double = 0.0, val bx: Double = 0.0, val by: Double = 0.0) {
  fun x(px: Double, py: Double) = ax * px - ay * py + bx
  fun y(px: Double, py: Double) = ay * px + ax * py + by
  val scale get() = hypot(ax, ay)
  val rotationDeg get() = Math.toDegrees(atan2(ay, ax))

  fun inverse(): Similarity {
    val d = ax * ax + ay * ay
    val iax = ax / d; val iay = -ay / d
    return Similarity(iax, iay, -(iax * bx - iay * by), -(iay * bx + iax * by))
  }

  /** This transform followed by a shift of (dx, dy). */
  fun shifted(dx: Double, dy: Double) = copy(bx = bx + dx, by = by + dy)

  companion object {
    val IDENTITY = Similarity()

    /** Least-squares fit taking each (sx, sy) to (dx, dy). Needs at least two distinct points. */
    fun fit(sx: DoubleArray, sy: DoubleArray, dx: DoubleArray, dy: DoubleArray, n: Int = sx.size): Similarity? {
      if (n < 2) return null
      var msx = 0.0; var msy = 0.0; var mdx = 0.0; var mdy = 0.0
      for (i in 0 until n) { msx += sx[i]; msy += sy[i]; mdx += dx[i]; mdy += dy[i] }
      msx /= n; msy /= n; mdx /= n; mdy /= n
      var re = 0.0; var im = 0.0; var ss = 0.0
      for (i in 0 until n) {
        val ux = sx[i] - msx; val uy = sy[i] - msy; val vx = dx[i] - mdx; val vy = dy[i] - mdy
        re += ux * vx + uy * vy; im += ux * vy - uy * vx; ss += ux * ux + uy * uy
      }
      if (ss < 1e-9) return null
      val ax = re / ss; val ay = im / ss
      return Similarity(ax, ay, mdx - (ax * msx - ay * msy), mdy - (ay * msx + ax * msy))
    }
  }
}

/** How one frame's stars were matched to the reference's. */
class Alignment(
  /** Takes the new frame's pixel coordinates to the reference's. */
  val toReference: Similarity,
  val matched: Int,
  val rmsPx: Double,
)

/**
 * Matches a frame's stars to the reference frame's and fits the transform between them.
 *
 * Between frames on a tripod the sky moves by a few pixels at most, and the last transform is a
 * good prediction, so no pattern matching is needed: the shift left over after the prediction is
 * found by a vote over star-to-star offsets, then stars are paired by nearest neighbour and the
 * transform is refitted, dropping pairs that do not agree.
 */
object Aligner {
  fun align(
    stars: List<Star>, reference: List<Star>, predict: Similarity = Similarity.IDENTITY,
    maxShift: Double = 60.0, minMatches: Int = 6, maxRms: Double = 1.0,
  ): Alignment? {
    if (stars.size < minMatches || reference.size < minMatches) return null
    val vote = voteShift(stars, reference, predict, maxShift) ?: return null
    var t = predict.shifted(vote.first, vote.second)
    var last: Alignment? = null
    for (radius in doubleArrayOf(3.0, 1.5, 1.0)) {
      val pairs = pair(stars, reference, t, radius)
      if (pairs.size < minMatches) return last
      val n = pairs.size
      val sx = DoubleArray(n) { stars[pairs[it].first].x }; val sy = DoubleArray(n) { stars[pairs[it].first].y }
      val dx = DoubleArray(n) { reference[pairs[it].second].x }; val dy = DoubleArray(n) { reference[pairs[it].second].y }
      var fit = Similarity.fit(sx, sy, dx, dy) ?: return last
      // Drop pairs far worse than the rest and fit again.
      val res = DoubleArray(n) { hypot(fit.x(sx[it], sy[it]) - dx[it], fit.y(sx[it], sy[it]) - dy[it]) }
      val cut = maxOf(0.3, 3.0 * res.sorted()[n / 2])
      val keep = (0 until n).filter { res[it] <= cut }
      if (keep.size >= minMatches && keep.size < n) {
        fit = Similarity.fit(
          DoubleArray(keep.size) { sx[keep[it]] }, DoubleArray(keep.size) { sy[keep[it]] },
          DoubleArray(keep.size) { dx[keep[it]] }, DoubleArray(keep.size) { dy[keep[it]] },
        ) ?: fit
      }
      var s2 = 0.0
      for (i in keep) { val ex = fit.x(sx[i], sy[i]) - dx[i]; val ey = fit.y(sx[i], sy[i]) - dy[i]; s2 += ex * ex + ey * ey }
      t = fit
      last = Alignment(fit, keep.size, sqrt(s2 / keep.size.coerceAtLeast(1)))
    }
    val a = last ?: return null
    if (a.rmsPx > maxRms || a.toReference.scale !in 0.97..1.03) return null
    return a
  }

  /**
   * The shift (after [predict]) that the most star pairs agree on, or null if no shift gets at
   * least four votes. Offsets are binned at 2 px and summed over neighbouring bins.
   */
  fun voteShift(stars: List<Star>, reference: List<Star>, predict: Similarity, maxShift: Double): Pair<Double, Double>? {
    val a = stars.take(60); val b = reference.take(60)
    val bin = 2.0
    val nb = (2 * maxShift / bin).roundToInt() + 1
    val grid = IntArray(nb * nb)
    val ox = ArrayList<Double>(); val oy = ArrayList<Double>()
    for (s in a) {
      val px = predict.x(s.x, s.y); val py = predict.y(s.x, s.y)
      for (r in b) {
        val dx = r.x - px; val dy = r.y - py
        if (dx < -maxShift || dx > maxShift || dy < -maxShift || dy > maxShift) continue
        val i = ((dx + maxShift) / bin).toInt().coerceIn(0, nb - 1); val j = ((dy + maxShift) / bin).toInt().coerceIn(0, nb - 1)
        grid[j * nb + i]++
        ox += dx; oy += dy
      }
    }
    var best = 0; var bi = 0; var bj = 0
    for (j in 0 until nb - 1) for (i in 0 until nb - 1) {
      val v = grid[j * nb + i] + grid[j * nb + i + 1] + grid[(j + 1) * nb + i] + grid[(j + 1) * nb + i + 1]
      if (v > best) { best = v; bi = i; bj = j }
    }
    if (best < 4) return null
    // Average the offsets that fell in the winning 2x2 block of bins.
    val x0 = bi * bin - maxShift; val y0 = bj * bin - maxShift
    var sx = 0.0; var sy = 0.0; var n = 0
    for (k in ox.indices) {
      if (ox[k] >= x0 && ox[k] < x0 + 2 * bin && oy[k] >= y0 && oy[k] < y0 + 2 * bin) { sx += ox[k]; sy += oy[k]; n++ }
    }
    return if (n == 0) null else (sx / n) to (sy / n)
  }

  /** Mutual nearest neighbours within [radius] after mapping [stars] through [t]. Pairs of indices. */
  fun pair(stars: List<Star>, reference: List<Star>, t: Similarity, radius: Double): List<Pair<Int, Int>> {
    val r2 = radius * radius
    val mx = DoubleArray(stars.size) { t.x(stars[it].x, stars[it].y) }
    val my = DoubleArray(stars.size) { t.y(stars[it].x, stars[it].y) }
    fun nearestRef(i: Int): Int {
      var best = -1; var bd = r2
      for (j in reference.indices) {
        val dx = reference[j].x - mx[i]; val dy = reference[j].y - my[i]
        val d = dx * dx + dy * dy
        if (d < bd) { bd = d; best = j }
      }
      return best
    }
    fun nearestStar(j: Int): Int {
      var best = -1; var bd = r2
      for (i in stars.indices) {
        val dx = reference[j].x - mx[i]; val dy = reference[j].y - my[i]
        val d = dx * dx + dy * dy
        if (d < bd) { bd = d; best = i }
      }
      return best
    }
    val out = ArrayList<Pair<Int, Int>>()
    for (i in stars.indices) {
      val j = nearestRef(i)
      if (j >= 0 && nearestStar(j) == i) out += i to j
    }
    return out
  }
}
