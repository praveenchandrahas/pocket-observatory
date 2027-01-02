package io.github.praveenchandrahas.pocketobservatory.core.stack

import java.util.Random
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * A test fixture, not a simulator: draws star fields onto a BGGR mosaic like the 12R's, with a
 * black level of 64, sky glow, photon and read noise, fixed hot pixels, and optionally a
 * satellite streak. Star positions are in full-resolution mosaic pixels.
 */
class FakeSky(
  val width: Int = 1024,
  val height: Int = 768,
  starCount: Int = 90,
  seed: Long = 1,
  val sky: Double = 150.0,
  val readNoise: Double = 3.0,
  /** Gaussian PSF sigma in mosaic pixels. */
  val psfSigma: Double = 1.3,
  hotPixels: Int = 300,
) {
  class FakeStar(val x: Double, val y: Double, val flux: Double)

  private val rnd = Random(seed)
  val stars: List<FakeStar> = List(starCount) {
    // A few bright stars and many faint ones.
    val u = rnd.nextDouble()
    FakeStar(20 + rnd.nextDouble() * (width - 40), 20 + rnd.nextDouble() * (height - 40), 800.0 + 40000.0 * u * u * u * u)
  }
  /** Fixed on the sensor: (index into the mosaic, extra DN). */
  val hot: List<Pair<Int, Int>> = List(hotPixels) {
    val x = 4 + rnd.nextInt(width - 8); val y = 4 + rnd.nextInt(height - 8)
    (y * width + x) to (150 + rnd.nextInt(800))
  }

  /**
   * One frame. The sky is turned by [rotDeg] about the mosaic centre and then shifted by
   * ([dx], [dy]) mosaic pixels. [streak] draws a bright line across the frame.
   */
  fun frame(dx: Double = 0.0, dy: Double = 0.0, rotDeg: Double = 0.0, noiseSeed: Long = 7, streak: Boolean = false, withHot: Boolean = true): RawMosaic {
    val img = DoubleArray(width * height) { sky }
    drawStars(img, dx, dy, rotDeg, 1.0)
    if (streak) {
      // A satellite: a thin bright line from the left edge to the right, at a slant.
      for (xx in 0 until width) {
        val yc = height * 0.3 + xx * 0.25
        for (yy in (yc.toInt() - 2)..(yc.toInt() + 2)) if (yy in 0 until height) img[yy * width + xx] += 400.0 * exp(-(yy - yc) * (yy - yc) / 1.5)
      }
    }
    val n = Random(noiseSeed)
    val data = ShortArray(width * height)
    for (i in img.indices) {
      val v = img[i] + n.nextGaussian() * sqrt(img[i] + readNoise * readNoise) + 64.0
      data[i] = max(0.0, minOf(1023.0, v)).toInt().toShort()
    }
    if (withHot) for ((i, extra) in hot) data[i] = minOf(1023, (data[i].toInt() and 0xFFFF) + extra).toShort()
    return RawMosaic(width, height, data, cfa = 3, blackLevel = 64f, whiteLevel = 1023)
  }

  /**
   * This fixture's stars, with their photon noise, added to a real recorded frame [base] (a dark
   * frame, so its hot pixels, warm pixels and noise are the sensor's own). Fluxes are multiplied
   * by [fluxScale]. [base] must be this fixture's size.
   */
  fun onto(base: RawMosaic, dx: Double = 0.0, dy: Double = 0.0, rotDeg: Double = 0.0, fluxScale: Double = 1.0, noiseSeed: Long = 7): RawMosaic {
    require(base.width == width && base.height == height)
    val img = DoubleArray(width * height)
    drawStars(img, dx, dy, rotDeg, fluxScale)
    val n = Random(noiseSeed)
    val data = ShortArray(width * height)
    for (i in img.indices) {
      val old = base.data[i].toInt() and 0xFFFF
      val v = if (img[i] > 0.01) old + img[i] + n.nextGaussian() * sqrt(img[i]) else old.toDouble()
      data[i] = max(0.0, minOf(1023.0, v)).toInt().toShort()
    }
    return RawMosaic(width, height, data, base.cfa, base.blackLevel, base.whiteLevel)
  }

  private fun drawStars(img: DoubleArray, dx: Double, dy: Double, rotDeg: Double, fluxScale: Double) {
    val c = cos(Math.toRadians(rotDeg)); val s = sin(Math.toRadians(rotDeg))
    val cx = width / 2.0; val cy = height / 2.0
    val r = (psfSigma * 4).toInt() + 1
    for (st in stars) {
      val x = c * (st.x - cx) - s * (st.y - cy) + cx + dx
      val y = s * (st.x - cx) + c * (st.y - cy) + cy + dy
      // The Gaussian integrated over each pixel (pixel centres at integer coordinates), so that
      // sharp stars get the peak a real sensor would give them.
      val sx = DoubleArray(2 * r + 1) { i -> cell(x.toInt() - r + i - x) }
      val sy = DoubleArray(2 * r + 1) { i -> cell(y.toInt() - r + i - y) }
      for (j in 0..2 * r) for (i in 0..2 * r) {
        val xx = x.toInt() - r + i; val yy = y.toInt() - r + j
        if (xx < 0 || yy < 0 || xx >= width || yy >= height) continue
        img[yy * width + xx] += fluxScale * st.flux * sx[i] * sy[j]
      }
    }
  }

  /** Fraction of a 1-D Gaussian of width [psfSigma] falling in the pixel centred [d] from its middle. */
  private fun cell(d: Double): Double {
    val k = 1 / (psfSigma * sqrt(2.0))
    return 0.5 * (erf((d + 0.5) * k) - erf((d - 0.5) * k))
  }

  private fun erf(x: Double): Double {
    // Abramowitz and Stegun 7.1.26, error under 1.5e-7.
    val t = 1 / (1 + 0.3275911 * kotlin.math.abs(x))
    val y = 1 - (((((1.061405429 * t - 1.453152027) * t) + 1.421413741) * t - 0.284496736) * t + 0.254829592) * t * exp(-x * x)
    return if (x >= 0) y else -y
  }
}
