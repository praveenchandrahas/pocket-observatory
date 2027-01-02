package io.github.praveenchandrahas.pocketobservatory.core.stack

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Settings for [LiveStack]. Defaults suit 2 to 5 s frames from the 12R on a tripod. */
data class StackSettings(
  val fixHotPixels: Boolean = true,
  /** Star detection threshold, in units of the background noise. */
  val detectSigma: Float = 5f,
  /** Fewest matched stars for a frame to be accepted. */
  val minMatches: Int = 6,
  /** Largest alignment error accepted, in pixels of the half-size planes. */
  val maxRmsPx: Double = 1.0,
  /** Largest shift between frames, after the prediction from the previous one, in half-size pixels. */
  val maxShiftPx: Double = 60.0,
  /** Samples further than this many standard deviations from a pixel's running mean are rejected... */
  val rejectSigma: Float = 3.5f,
  /** ...once the pixel has at least this many samples. */
  val rejectAfter: Int = 5,
)

/** What happened to one frame. */
class AddResult(
  val accepted: Boolean,
  /** Why it was not accepted, or "reference" for the frame that started the stack. */
  val reason: String,
  val stars: Int,
  val matched: Int,
  val rmsPx: Double,
  /** Transform from this frame to the reference, in half-size pixels. */
  val toReference: Similarity,
  val hotPixelsFixed: Int,
  val noise: Float,
  val msPrepare: Long,
  val msDetect: Long,
  val msAlign: Long,
  val msStack: Long,
)

/**
 * A live stack: each new frame is calibrated, its stars found and matched to the first frame's,
 * and it is warped onto the first frame's grid and averaged in. Pixels that disagree strongly with
 * their running mean (satellites, aircraft, hot pixels that got through) are left out.
 *
 * Works on half-size planes, one RGB sample per 2x2 Bayer cell: 2048 x 1536 from the 12R. Not
 * thread-safe: call it from one thread.
 */
class LiveStack(val settings: StackSettings = StackSettings()) {
  var width = 0; private set
  var height = 0; private set
  /** Frames averaged in, including the reference. */
  var frames = 0; private set
  /** Frames seen but not used. */
  var rejectedFrames = 0; private set
  /** Samples left out by the outlier test, over all frames. */
  var rejectedSamples = 0L; private set
  var lastResult: AddResult? = null; private set

  private var reference: List<Star> = emptyList()
  private var refBackground = FloatArray(3)
  private var last = Similarity.IDENTITY
  private var noise = 1f

  // Running mean of each channel, running sum of squared deviations of luminance, and sample count.
  private var mr = FloatArray(0); private var mg = FloatArray(0); private var mb = FloatArray(0)
  private var m2 = FloatArray(0); private var n = FloatArray(0)

  val started get() = frames > 0

  fun reset() {
    width = 0; height = 0; frames = 0; rejectedFrames = 0; rejectedSamples = 0; lastResult = null
    reference = emptyList(); last = Similarity.IDENTITY
    mr = FloatArray(0); mg = FloatArray(0); mb = FloatArray(0); m2 = FloatArray(0); n = FloatArray(0)
  }

  fun add(mosaic: RawMosaic): AddResult {
    val t0 = System.nanoTime()
    val planes = mosaic.toPlanes(settings.fixHotPixels)
    return add(planes, t0)
  }

  /** Adds a frame that is already calibrated and converted to planes. */
  fun add(planes: Planes, startNs: Long = System.nanoTime()): AddResult {
    val t1 = System.nanoTime()
    val det = StarFinder.detect(planes.luminance(), planes.width, planes.height, settings.detectSigma)
    val t2 = System.nanoTime()
    val ms = { a: Long, b: Long -> (b - a) / 1_000_000 }

    fun reject(why: String, matched: Int = 0, rms: Double = 0.0): AddResult {
      rejectedFrames++
      return AddResult(false, why, det.stars.size, matched, rms, last, planes.hotPixelsFixed, det.noise,
        ms(startNs, t1), ms(t1, t2), ms(t2, System.nanoTime()), 0).also { lastResult = it }
    }

    fun begin(why: String): AddResult {
      width = planes.width; height = planes.height
      val size = width * height
      mr = FloatArray(size); mg = FloatArray(size); mb = FloatArray(size); m2 = FloatArray(size); n = FloatArray(size)
      reference = det.stars
      refBackground = backgrounds(planes)
      noise = det.noise
      last = Similarity.IDENTITY
      val t3 = System.nanoTime()
      accumulate(planes, Similarity.IDENTITY, FloatArray(3))
      frames = 1
      return AddResult(true, why, det.stars.size, det.stars.size, 0.0, Similarity.IDENTITY, planes.hotPixelsFixed,
        det.noise, ms(startNs, t1), ms(t1, t2), ms(t2, t3), ms(t3, System.nanoTime())).also { lastResult = it }
    }

    if (!started) {
      if (det.stars.size < settings.minMatches) return reject("too few stars to start (${det.stars.size})")
      return begin("reference")
    }
    // A stack of the reference alone is cheap to throw away. If the next frame doesn't fit it, the
    // reference was probably not stars at all (warm pixels with the lens capped, a cloud, the
    // camera still moving), so start again from the new frame rather than refusing everything.
    val loneReference = frames == 1

    if (planes.width != width || planes.height != height) {
      return if (loneReference && det.stars.size >= settings.minMatches) begin("reference (frame size changed)")
      else reject("frame size changed: reset the stack")
    }
    if (det.stars.size < settings.minMatches) return reject("too few stars (${det.stars.size})")
    val a = Aligner.align(det.stars, reference, last, settings.maxShiftPx, settings.minMatches, settings.maxRmsPx)
      ?: return if (loneReference) begin("reference (the previous one matched nothing)") else reject("could not match stars to the reference")
    last = a.toReference
    val t3 = System.nanoTime()
    // Bring this frame's background to the reference's, so a brightening sky does not look like an outlier.
    val bg = backgrounds(planes)
    val offset = FloatArray(3) { refBackground[it] - bg[it] }
    accumulate(planes, a.toReference, offset)
    frames++
    return AddResult(true, "ok", det.stars.size, a.matched, a.rmsPx, a.toReference, planes.hotPixelsFixed, det.noise,
      ms(startNs, t1), ms(t1, t2), ms(t2, t3), ms(t3, System.nanoTime())).also { lastResult = it }
  }

  /** For tests: folds in [planes] with a given transform, skipping star detection and matching. */
  internal fun addAligned(planes: Planes, toRef: Similarity, frameNoise: Float) {
    if (!started) {
      width = planes.width; height = planes.height
      val size = width * height
      mr = FloatArray(size); mg = FloatArray(size); mb = FloatArray(size); m2 = FloatArray(size); n = FloatArray(size)
      refBackground = backgrounds(planes); noise = frameNoise
    }
    val bg = backgrounds(planes)
    accumulate(planes, toRef, FloatArray(3) { refBackground[it] - bg[it] })
    frames++
  }

  /** Median of each channel, sampled. */
  private fun backgrounds(p: Planes): FloatArray {
    val step = max(1, p.r.size / 20000)
    val k = (p.r.size + step - 1) / step
    return FloatArray(3) { c ->
      val src = when (c) { 0 -> p.r; 1 -> p.g; else -> p.b }
      val a = FloatArray(k); var i = 0; var j = 0
      while (i < src.size && j < k) { a[j++] = src[i]; i += step }
      StarFinder.median(a, j)
    }
  }

  /**
   * Resamples [p] onto the reference grid (bilinear) through the inverse of [toRef] and folds it
   * into the running means, leaving out samples that are outliers for their pixel.
   */
  private fun accumulate(p: Planes, toRef: Similarity, offset: FloatArray) {
    val inv = toRef.inverse()
    val w = width; val h = height
    val kappa = settings.rejectSigma; val minN = settings.rejectAfter
    // Pixel noise can't be estimated from a handful of samples; don't let it drop below the frame noise.
    val floor = noise * 0.7f
    var rejected = 0L
    for (y in 0 until h) {
      // Source position of (0, y) and its step per pixel along the row.
      var sx = inv.x(0.0, y.toDouble()); var sy = inv.y(0.0, y.toDouble())
      val stepX = inv.ax; val stepY = inv.ay
      for (x in 0 until w) {
        if (sx >= 0.0 && sy >= 0.0 && sx < w - 1 && sy < h - 1) {
          val ix = sx.toInt(); val iy = sy.toInt()
          val fx = (sx - ix).toFloat(); val fy = (sy - iy).toFloat()
          val i00 = iy * w + ix
          val w00 = (1 - fx) * (1 - fy); val w10 = fx * (1 - fy); val w01 = (1 - fx) * fy; val w11 = fx * fy
          val r = p.r[i00] * w00 + p.r[i00 + 1] * w10 + p.r[i00 + w] * w01 + p.r[i00 + w + 1] * w11 + offset[0]
          val g = p.g[i00] * w00 + p.g[i00 + 1] * w10 + p.g[i00 + w] * w01 + p.g[i00 + w + 1] * w11 + offset[1]
          val b = p.b[i00] * w00 + p.b[i00 + 1] * w10 + p.b[i00 + w] * w01 + p.b[i00 + w + 1] * w11 + offset[2]
          val o = y * w + x
          val cnt = n[o]
          val lum = (r + g + b) / 3f
          val mean = (mr[o] + mg[o] + mb[o]) / 3f
          val outlier = cnt >= minN && abs(lum - mean) > kappa * max(floor, sqrt(m2[o] / (cnt - 1)))
          if (outlier) rejected++
          else {
            val c = cnt + 1f
            n[o] = c
            mr[o] += (r - mr[o]) / c; mg[o] += (g - mg[o]) / c; mb[o] += (b - mb[o]) / c
            val newMean = (mr[o] + mg[o] + mb[o]) / 3f
            m2[o] += (lum - mean) * (lum - newMean)
          }
        }
        sx += stepX; sy += stepY
      }
    }
    rejectedSamples += rejected
  }

  /** Copies of the stacked channels (means) and the sample count per pixel. */
  fun channels(): Array<FloatArray> = arrayOf(mr.copyOf(), mg.copyOf(), mb.copyOf(), n.copyOf())

  /**
   * The stack as display pixels (0xAARRGGBB), shrunk by [shrink] in each direction. Each channel
   * is multiplied by its colour [gains], then stretched so the sky background sits at
   * [backgroundLevel] of full brightness and faint detail shows. Pixels no frame covered are black.
   */
  fun render(shrink: Int = 1, gains: FloatArray = floatArrayOf(2.0f, 1f, 1.6f), backgroundLevel: Float = 0.2f): Rendered? {
    if (!started) return null
    val ow = width / shrink; val oh = height / shrink
    val out = arrayOf(FloatArray(ow * oh), FloatArray(ow * oh), FloatArray(ow * oh))
    val cov = BooleanArray(ow * oh)
    val src = arrayOf(mr, mg, mb)
    for (oy in 0 until oh) for (ox in 0 until ow) {
      var sr = 0f; var sg = 0f; var sb = 0f; var k = 0
      for (dy in 0 until shrink) for (dx in 0 until shrink) {
        val i = (oy * shrink + dy) * width + ox * shrink + dx
        if (n[i] > 0f) { sr += src[0][i]; sg += src[1][i]; sb += src[2][i]; k++ }
      }
      val o = oy * ow + ox
      if (k > 0) { out[0][o] = sr / k * gains[0]; out[1][o] = sg / k * gains[1]; out[2][o] = sb / k * gains[2]; cov[o] = true }
    }
    smoothColour(out, cov, ow, oh)
    // Black point a little below the background, so noise is not clipped. The same distance below
    // each channel's own background makes the sky come out neutral grey.
    val black = FloatArray(3); val med = FloatArray(3); val mad = FloatArray(3)
    for (c in 0 until 3) {
      val s = sampleCovered(out[c], cov)
      med[c] = StarFinder.median(s.copyOf(), s.size)
      for (i in s.indices) s[i] = abs(s[i] - med[c])
      mad[c] = 1.4826f * StarFinder.median(s, s.size)
    }
    val below = 2.8f * mad.average().toFloat()
    for (c in 0 until 3) black[c] = med[c] - below
    // White point: the brightest stars, taken from the luminance above the black points.
    val lumS = sampleCovered(FloatArray(ow * oh) { ((out[0][it] - black[0]) + (out[1][it] - black[1]) + (out[2][it] - black[2])) / 3f }, cov)
    lumS.sort()
    val white = max(1e-3f, lumS[min(lumS.size - 1, (lumS.size * 0.9995).toInt())])
    val xb = ((0 until 3).sumOf { ((med[it] - black[it]) / white).toDouble() } / 3).toFloat().coerceIn(1e-4f, 0.9f)
    val mid = midtonesFor(xb, backgroundLevel)
    val lut = IntArray(4097) { (mtf(mid, it / 4096f) * 255f + 0.5f).toInt().coerceIn(0, 255) }
    val px = IntArray(ow * oh)
    for (i in px.indices) {
      if (!cov[i]) { px[i] = 0xFF000000.toInt(); continue }
      val rr = lut[(((out[0][i] - black[0]) / white).coerceIn(0f, 1f) * 4096).toInt()]
      val gg = lut[(((out[1][i] - black[1]) / white).coerceIn(0f, 1f) * 4096).toInt()]
      val bb = lut[(((out[2][i] - black[2]) / white).coerceIn(0f, 1f) * 4096).toInt()]
      px[i] = (0xFF shl 24) or (rr shl 16) or (gg shl 8) or bb
    }
    return Rendered(ow, oh, px)
  }

  /**
   * Smooths colour but not brightness, in the sky only: each sky pixel becomes the luminance plus
   * a 5x5 average of the sky's difference from the luminance around it. White balance makes red
   * and blue noisier than green (the 12R's gains of about 2 and 1.6, and two green pixels per
   * cell), and the brightening curve turns that into a colour cast and coloured speckle; with this
   * the sky's noise is grey. Stars (pixels well above the sky) keep their own colour and are left
   * out of the averages, so their colour doesn't bleed into the sky around them.
   */
  private fun smoothColour(out: Array<FloatArray>, cov: BooleanArray, w: Int, h: Int) {
    val lum = FloatArray(w * h) { (out[0][it] + out[1][it] + out[2][it]) / 3f }
    val s = sampleCovered(lum, cov)
    val med = StarFinder.median(s.copyOf(), s.size)
    for (i in s.indices) s[i] = abs(s[i] - med)
    val limit = med + 3f * 1.4826f * StarFinder.median(s, s.size)
    val sky = FloatArray(w * h) { if (cov[it] && lum[it] < limit) 1f else 0f }
    val tmp = FloatArray(w * h)
    val weight = sky.copyOf(); boxBlur(weight, tmp, w, h, 2)
    for (c in 0 until 3) {
      val d = FloatArray(w * h) { if (sky[it] > 0f) out[c][it] - lum[it] else 0f }
      boxBlur(d, tmp, w, h, 2)
      for (i in d.indices) if (sky[i] > 0f) out[c][i] = lum[i] + d[i] / weight[i]
    }
  }

  /** In-place box blur of radius [r], rows then columns; edges use the pixels that exist. */
  private fun boxBlur(a: FloatArray, tmp: FloatArray, w: Int, h: Int, r: Int) {
    for (y in 0 until h) {
      val o = y * w; var sum = 0f; var cnt = 0
      for (x in 0..min(r, w - 1)) { sum += a[o + x]; cnt++ }
      for (x in 0 until w) {
        tmp[o + x] = sum / cnt
        val add = x + r + 1; val drop = x - r
        if (add < w) { sum += a[o + add]; cnt++ }
        if (drop >= 0) { sum -= a[o + drop]; cnt-- }
      }
    }
    for (x in 0 until w) {
      var sum = 0f; var cnt = 0
      for (y in 0..min(r, h - 1)) { sum += tmp[y * w + x]; cnt++ }
      for (y in 0 until h) {
        a[y * w + x] = sum / cnt
        val add = y + r + 1; val drop = y - r
        if (add < h) { sum += tmp[add * w + x]; cnt++ }
        if (drop >= 0) { sum -= tmp[drop * w + x]; cnt-- }
      }
    }
  }

  private fun sampleCovered(v: FloatArray, cov: BooleanArray): FloatArray {
    val step = max(1, v.size / 40000)
    val tmp = FloatArray((v.size + step - 1) / step)
    var k = 0; var i = 0
    while (i < v.size) { if (cov[i]) tmp[k++] = v[i]; i += step }
    return if (k == 0) floatArrayOf(0f) else tmp.copyOf(k)
  }

  companion object {
    /** Midtones transfer function: maps [x] in 0..1 so that [m] goes to 0.5. */
    fun mtf(m: Float, x: Float): Float = when {
      x <= 0f -> 0f
      x >= 1f -> 1f
      else -> (m - 1) * x / ((2 * m - 1) * x - m)
    }

    /** The midtones balance that takes a background at [x] to [target]. */
    fun midtonesFor(x: Float, target: Float): Float = (x * (1 - target) / (x + target - 2 * target * x)).coerceIn(1e-4f, 0.9999f)
  }
}

/** Display pixels, 0xAARRGGBB, row-major. */
class Rendered(val width: Int, val height: Int, val pixels: IntArray)
