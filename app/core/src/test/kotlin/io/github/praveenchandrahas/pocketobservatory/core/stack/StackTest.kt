package io.github.praveenchandrahas.pocketobservatory.core.stack

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Live stacking on fake star fields (see [FakeSky]) and, when the recorded dark frames are on
 * this machine, on real 12R noise. Nothing here has seen a real star.
 */
class StackTest {
  /** Where a mosaic position lands on the half-size planes: each 2x2 cell becomes one pixel. */
  private fun half(v: Double) = (v - 0.5) / 2

  /** Position of a fake star in a frame taken with [FakeSky.frame] ([dx], [dy], [rotDeg]), on the half-size planes. */
  private fun moved(sky: FakeSky, st: FakeSky.FakeStar, dx: Double, dy: Double, rotDeg: Double): Pair<Double, Double> {
    val c = cos(Math.toRadians(rotDeg)); val s = sin(Math.toRadians(rotDeg))
    val cx = sky.width / 2.0; val cy = sky.height / 2.0
    val x = c * (st.x - cx) - s * (st.y - cy) + cx + dx
    val y = s * (st.x - cx) + c * (st.y - cy) + cy + dy
    return half(x) to half(y)
  }

  @Test fun similarityFitAndInverse() {
    val t = Similarity(cos(0.01) * 1.001, sin(0.01) * 1.001, 12.5, -3.25)
    val sx = doubleArrayOf(0.0, 100.0, 50.0, 300.0); val sy = doubleArrayOf(0.0, 20.0, 400.0, 250.0)
    val dx = DoubleArray(4) { t.x(sx[it], sy[it]) }; val dy = DoubleArray(4) { t.y(sx[it], sy[it]) }
    val f = Similarity.fit(sx, sy, dx, dy)!!
    assertEquals(t.ax, f.ax, 1e-9); assertEquals(t.ay, f.ay, 1e-9); assertEquals(t.bx, f.bx, 1e-6); assertEquals(t.by, f.by, 1e-6)
    val inv = t.inverse()
    assertEquals(sx[3], inv.x(dx[3], dy[3]), 1e-9); assertEquals(sy[3], inv.y(dx[3], dy[3]), 1e-9)
  }

  @Test fun hotPixelsAreFixedAndNotTakenForStars() {
    val sky = FakeSky(starCount = 0, hotPixels = 300)
    val p = sky.frame().toPlanes(fixHotPixels = true)
    assertTrue("fixed ${p.hotPixelsFixed} of 300", p.hotPixelsFixed >= 270)
    val det = StarFinder.detect(p.luminance(), p.width, p.height)
    assertTrue("found ${det.stars.size} stars on a starless frame", det.stars.size <= 2)
    // Without the fix the same frame is full of false stars.
    val raw = sky.frame().toPlanes(fixHotPixels = false)
    val unfixed = StarFinder.detect(raw.luminance(), raw.width, raw.height).stars.size
    assertTrue("only $unfixed false stars without the fix", unfixed > 20)
  }

  /**
   * The hot-pixel test must not eat sharp stars, and faint sharp stars are the hard case: their
   * touching pixels are only a few noise levels up, so noise can make them look unraised. Light
   * is measured with the sky taken off, over faint stars (flux 800 to 1500) away from the edges.
   * Measured: at PSF sigma 0.5 mosaic px 100 of 101 found and the worst tenth keep 99 % of their
   * light; at 0.4 (sharper than a phone lens is likely to give) 84 of 89, worst tenth 86 %.
   */
  @Test fun faintSharpStarsSurviveHotPixelFixing() {
    for (psf in listOf(0.4, 0.5, 0.6, 0.8)) {
      val sky = FakeSky(psfSigma = psf, hotPixels = 0, starCount = 300, seed = 3)
      val m = sky.frame()
      val p = m.toPlanes(); val p0 = m.toPlanes(fixHotPixels = false)
      val l = p.luminance(); val l0 = p0.luminance()
      val det = StarFinder.detect(l, p.width, p.height, maxStars = 1000)
      val det0 = StarFinder.detect(l0, p0.width, p0.height, maxStars = 1000)
      val faint = sky.stars.filter { it.flux < 1500 && it.x > 30 && it.y > 30 && it.x < sky.width - 30 && it.y < sky.height - 30 }
      fun found(d: Detection) = faint.count { st -> d.stars.any { hypot(it.x - half(st.x), it.y - half(st.y)) < 1.0 } }
      val kept = faint.map { st ->
        val cx = half(st.x).toInt(); val cy = half(st.y).toInt()
        var a = 0.0; var b = 0.0
        for (dy in -2..2) for (dx in -2..2) { val i = (cy + dy) * p.width + cx + dx; a += l[i] - sky.sky; b += l0[i] - sky.sky }
        a / b
      }.sorted()
      val tenth = kept[kept.size / 10]
      println("PSF sigma $psf: ${p.hotPixelsFixed} pixels replaced; faint stars found ${found(det)} of ${found(det0)} found without fixing; worst tenth keep ${"%.3f".format(tenth)} of their light")
      if (psf >= 0.5) {
        assertTrue("PSF $psf: ${found(det)} of ${found(det0)} found", found(det) >= found(det0) - 1)
        assertTrue("PSF $psf: worst tenth keep $tenth", tenth > 0.95)
      } else {
        assertTrue("PSF $psf: ${found(det)} of ${found(det0)} found", found(det) >= 0.9 * found(det0))
      }
    }
  }

  @Test fun starsAreFoundWhereTheyAre() {
    val sky = FakeSky(seed = 3)
    val p = sky.frame().toPlanes()
    val det = StarFinder.detect(p.luminance(), p.width, p.height)
    val bright = sky.stars.filter { it.flux >= 3000 }
    var found = 0; var err = 0.0
    for (st in bright) {
      val x = half(st.x); val y = half(st.y)
      val d = det.stars.minOfOrNull { hypot(it.x - x, it.y - y) } ?: 99.0
      if (d < 1.0) { found++; err += d }
    }
    assertTrue("found $found of ${bright.size} bright stars", found >= bright.size * 0.9)
    assertTrue("mean centroid error ${err / found} px", err / found < 0.2)
    // Hot pixels (present in this frame) must not show up as extra stars.
    val spurious = det.stars.count { s -> sky.stars.none { hypot(half(it.x) - s.x, half(it.y) - s.y) < 2.0 } }
    assertTrue("$spurious detections away from any star", spurious <= 3)
  }

  @Test fun alignsToTheStarsNotTheHotPixels() {
    val sky = FakeSky(seed = 5, hotPixels = 600)
    val stack = LiveStack()
    assertEquals("reference", stack.add(sky.frame(noiseSeed = 1)).reason)
    val dx = 7.3; val dy = -4.6; val rot = 0.4
    val r = stack.add(sky.frame(dx, dy, rot, noiseSeed = 2))
    assertTrue(r.reason, r.accepted)
    var worst = 0.0
    for (st in sky.stars) {
      val (bx, by) = moved(sky, st, dx, dy, rot)
      val ax = half(st.x); val ay = half(st.y)
      worst = maxOf(worst, hypot(r.toReference.x(bx, by) - ax, r.toReference.y(bx, by) - ay))
    }
    assertTrue("worst mapping error $worst px", worst < 0.15)
    assertEquals(-rot, r.toReference.rotationDeg, 0.01)
  }

  private fun stackLuminance(stack: LiveStack): Pair<FloatArray, FloatArray> {
    val ch = stack.channels()
    return FloatArray(ch[0].size) { (ch[0][it] + ch[1][it] + ch[2][it]) / 3f } to ch[3]
  }

  /** Background noise of the central part of a plane. */
  private fun centralNoise(v: FloatArray, w: Int, h: Int): Float {
    val cw = w / 2; val ch = h / 2
    val c = FloatArray(cw * ch) { v[(h / 4 + it / cw) * w + w / 4 + it % cw] }
    return StarFinder.noiseOf(StarFinder.subtractBackground(c, cw, ch, 32).first)
  }

  @Test fun stackingSixteenFramesCutsTheNoiseAboutFourTimes() {
    val sky = FakeSky(seed = 9)
    val stack = LiveStack()
    var single = 0f
    for (i in 0 until 16) {
      val f = sky.frame(i * 1.5, i * 0.7, i * 0.02, noiseSeed = 100L + i)
      if (i == 0) { val p = f.toPlanes(); single = centralNoise(p.luminance(), p.width, p.height) }
      val r = stack.add(f)
      assertTrue("frame $i: ${r.reason}", r.accepted)
    }
    assertEquals(16, stack.frames)
    val (lum, _) = stackLuminance(stack)
    val stacked = centralNoise(lum, stack.width, stack.height)
    val ratio = stacked / single
    println("noise single $single, stacked $stacked, ratio $ratio (ideal 0.25)")
    assertTrue("noise ratio $ratio", ratio < 0.25 * 1.35)
    // Stars stay sharp: the brightest star's peak keeps most of its height.
    val p0 = sky.frame(noiseSeed = 100).toPlanes()
    val st = sky.stars.maxByOrNull { if (it.flux < 20000) it.flux else 0.0 }!!
    val x = half(st.x).toInt(); val y = half(st.y).toInt()
    fun peak(v: FloatArray, w: Int) = (-2..2).maxOf { dy -> (-2..2).maxOf { dx -> v[(y + dy) * w + x + dx] } }
    val single0 = peak(p0.luminance(), p0.width); val stackedPeak = peak(lum, stack.width)
    assertTrue("peak single $single0, stacked $stackedPeak", stackedPeak > 0.8f * single0)
  }

  @Test fun aSatelliteTrailIsLeftOut() {
    fun run(rejectSigma: Float): Float {
      val sky = FakeSky(seed = 11)
      val stack = LiveStack(StackSettings(rejectSigma = rejectSigma))
      for (i in 0 until 12) assertTrue(stack.add(sky.frame(i * 0.8, i * 0.4, 0.0, noiseSeed = 200L + i, streak = i == 8)).accepted)
      val (lum, _) = stackLuminance(stack)
      val w = stack.width
      // Brightness along the streak's path (in reference coordinates, close enough for a 4 px drift) against the background.
      val bg = StarFinder.median(lum.copyOf(), lum.size)
      val along = (40 until w - 40 step 4).map { hx ->
        val mx = hx * 2.0; val my = sky.height * 0.3 + mx * 0.25
        val hy = half(my).toInt()
        (-1..1).maxOf { dy -> lum[(hy + dy) * w + hx] } - bg
      }.sorted()
      return along[along.size / 2]
    }
    val with = run(3.5f); val without = run(1e9f)
    println("streak excess with rejection $with, without $without")
    assertTrue("without rejection the streak should show ($without)", without > 15f)
    assertTrue("with rejection the streak should be gone ($with)", with < without * 0.3f)
  }

  @Test fun framesWithoutStarsAreRefused() {
    val sky = FakeSky(seed = 13)
    val stack = LiveStack()
    assertFalse(stack.add(FakeSky(starCount = 0, seed = 13).frame()).accepted)
    assertFalse(stack.started)
    assertTrue(stack.add(sky.frame()).accepted)
    val r = stack.add(FakeSky(starCount = 0, seed = 13).frame(noiseSeed = 3))
    assertFalse(r.accepted)
    assertEquals(1, stack.frames); assertEquals(2, stack.rejectedFrames)
  }

  /** A reference that nothing matches (here a different star field) gives way to the next frame. */
  @Test fun aLoneReferenceThatNothingMatchesIsReplaced() {
    val wrong = FakeSky(seed = 31); val right = FakeSky(seed = 32)
    val stack = LiveStack()
    assertEquals("reference", stack.add(wrong.frame(noiseSeed = 1)).reason)
    assertEquals("reference (the previous one matched nothing)", stack.add(right.frame(noiseSeed = 2)).reason)
    assertEquals("ok", stack.add(right.frame(3.0, -2.0, noiseSeed = 3)).reason)
    // Once two frames are stacked, a frame that doesn't fit is refused instead.
    val r = stack.add(wrong.frame(noiseSeed = 4))
    assertFalse(r.accepted)
    assertEquals(2, stack.frames)
  }

  @Test fun renderPutsTheSkyNearTheChosenBrightness() {
    val sky = FakeSky(seed = 17)
    val stack = LiveStack()
    for (i in 0 until 4) stack.add(sky.frame(i.toDouble(), 0.0, 0.0, noiseSeed = 300L + i))
    val img = stack.render(shrink = 2, backgroundLevel = 0.2f)
    assertNotNull(img)
    assertEquals(stack.width / 2, img!!.width)
    val greens = img.pixels.map { (it shr 8) and 0xFF }.sorted()
    val med = greens[greens.size / 2]
    assertTrue("median green $med, wanted about 51", med in 35..70)
    assertTrue("brightest stars reach near white", greens.last() > 200)
    // The sky comes out grey, on average as well as at the median: white balance makes red and
    // blue noisier than green, which the brightening curve would otherwise turn into a cast.
    val skyPx = img.pixels.filter { ((it shr 8) and 0xFF) < med + 30 }
    val mean = (0 until 3).map { c -> skyPx.map { (it shr (16 - 8 * c)) and 0xFF }.average() }
    println("sky mean R, G, B: ${mean.joinToString { "%.1f".format(it) }}")
    assertTrue("sky mean R, G, B $mean", mean.max() - mean.min() < 4)
  }

  // ---- real 12R dark frames, only where the recorded session exists on this machine ----

  private val darkSession = File("../../data/sessions/20261230-140413")

  private fun readRecorded(raw: File): Pair<RawMosaic, JSONObject> {
    val meta = JSONObject(File(raw.path.removeSuffix(".raw") + ".json").readText())
    val w = meta.getInt("width"); val h = meta.getInt("height")
    val data = ShortArray(w * h)
    RandomAccessFile(raw, "r").use { f -> f.channel.map(FileChannel.MapMode.READ_ONLY, 0, raw.length()).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(data) }
    val black = meta.optJSONArray("black_level")?.let { a -> (0 until a.length()).map { a.getDouble(it) }.average().toFloat() } ?: 64f
    return RawMosaic(w, h, data, meta.optInt("cfa", 3), black, meta.optInt("white_level", 1023)) to meta
  }

  private fun darkFrame(name: String): RawMosaic? =
    File(darkSession, name).takeIf { it.exists() }?.let { readRecorded(it).first }

  @Test fun hotPixelFixingRemovesMostFalseStarsInRealDarks() {
    assumeTrue("dark session not on this machine", darkSession.isDirectory)
    val raws = darkSession.listFiles { f -> f.name.endsWith(".raw") }!!.sortedBy { it.name }
    var checked = 0
    for (raw in raws) {
      val meta = JSONObject(File(raw.path.removeSuffix(".raw") + ".json").readText())
      val exp = meta.optLong("exposure_ns") / 1e9; val iso = meta.optInt("iso")
      if (exp < 1.5 || exp > 6) continue // the 2 and 5 s frames the stacker is meant for
      val m = readRecorded(raw).first
      val t0 = System.nanoTime()
      val p = m.toPlanes()
      val t1 = System.nanoTime()
      val with = StarFinder.detect(p.luminance(), p.width, p.height, maxStars = 100_000)
      val t2 = System.nanoTime()
      val p0 = m.toPlanes(fixHotPixels = false)
      val without = StarFinder.detect(p0.luminance(), p0.width, p0.height, maxStars = 100_000).stars.size
      println("%s ISO %d %.0f s: %d hot pixels fixed, false stars %d (%d unfixed), brightest false flux %.0f, noise %.2f; planes %d ms, detect %d ms (JVM, not the phone)"
        .format(raw.name, iso, exp, p.hotPixelsFixed, with.stars.size, without, with.stars.firstOrNull()?.flux ?: 0f, with.noise, (t1 - t0) / 1_000_000, (t2 - t1) / 1_000_000))
      // What is left are faint warm pixels, alone or in clusters, that the per-frame test can't
      // tell from a faint sharp star: it is tuned to keep stars (see
      // faintSharpStarsSurviveHotPixelFixing), so some get through. They only show because a dark
      // frame's noise is far below any sky's; alignsSyntheticStarsOnRealDarkFrames and
      // smallShiftsWithFewStarsOnRealDarkFrames check they don't pull the alignment. A hot-pixel
      // map made from dark frames would remove them; not built yet.
      // Measured on the 30 Dec darks: 78-92 % removed at ISO 800, 67-76 % at ISO 3200.
      assertTrue("${raw.name}: ${with.stars.size} false stars left of $without", with.stars.size * 2 <= without)
      if (iso <= 800) assertTrue("${raw.name}: ${with.stars.size} false stars at ISO $iso", with.stars.size <= 40)
      checked++
    }
    assertTrue(checked > 0)
  }

  /**
   * The worst real frames recorded (ISO 3200, 5 s, warm pixels everywhere, fixed on the sensor)
   * with fake stars drawn on and moved between the two frames. Fixed-pattern specks vote for "no
   * movement"; the aligner has to follow the stars instead.
   */
  @Test fun alignsSyntheticStarsOnRealDarkFrames() {
    val base1 = darkFrame("f000028.raw"); val base2 = darkFrame("f000029.raw")
    assumeTrue("dark session not on this machine", base1 != null && base2 != null)
    val sky = FakeSky(width = base1!!.width, height = base1.height, starCount = 60, seed = 11, hotPixels = 0)
    val dx = 9.4; val dy = -6.2; val rot = 0.3
    val stack = LiveStack()
    // Half the fixture's flux: the faintest stars are then about as bright as the warm-pixel specks.
    assertEquals("reference", stack.add(sky.onto(base1, fluxScale = 0.5, noiseSeed = 1)).reason)
    val r = stack.add(sky.onto(base2!!, dx, dy, rot, fluxScale = 0.5, noiseSeed = 2))
    assertTrue(r.reason, r.accepted)
    var worst = 0.0
    for (st in sky.stars) {
      val (bx, by) = moved(sky, st, dx, dy, rot)
      worst = maxOf(worst, hypot(r.toReference.x(bx, by) - half(st.x), r.toReference.y(bx, by) - half(st.y)))
    }
    println("synthetic stars on real darks: ${r.stars} found, ${r.matched} matched, rms ${"%.3f".format(r.rmsPx)}, worst mapping error ${"%.3f".format(worst)} px")
    println("full 12R frame on this computer's JVM (not the phone): prepare ${r.msPrepare} ms, detect ${r.msDetect} ms, align ${r.msAlign} ms, stack ${r.msStack} ms")
    assertTrue("worst mapping error $worst px", worst < 0.2)
  }

  /**
   * The hard case for fixed-pattern specks: on a tripod the sky moves a pixel or two between
   * frames, inside the pairing radius, and with few stars the specks are a large share of the
   * detections.
   */
  @Test fun smallShiftsWithFewStarsOnRealDarkFrames() {
    val base1 = darkFrame("f000028.raw"); val base2 = darkFrame("f000029.raw")
    assumeTrue("dark session not on this machine", base1 != null && base2 != null)
    for ((dx, dy) in listOf(1.6 to -0.9, 3.1 to 2.2)) {
      val sky = FakeSky(width = base1!!.width, height = base1.height, starCount = 15, seed = 21, hotPixels = 0)
      val stack = LiveStack()
      assertEquals("reference", stack.add(sky.onto(base1, fluxScale = 0.5, noiseSeed = 1)).reason)
      val r = stack.add(sky.onto(base2!!, dx, dy, 0.05, fluxScale = 0.5, noiseSeed = 2))
      var worst = 0.0
      if (r.accepted) for (st in sky.stars) {
        val (bx, by) = moved(sky, st, dx, dy, 0.05)
        worst = maxOf(worst, hypot(r.toReference.x(bx, by) - half(st.x), r.toReference.y(bx, by) - half(st.y)))
      }
      println("15 stars moved ($dx, $dy) on real darks: ${r.reason}, ${r.stars} found, ${r.matched} matched, worst mapping error ${"%.3f".format(worst)} px")
      assertTrue(r.reason, r.accepted)
      assertTrue("worst mapping error $worst px", worst < 0.2)
    }
  }

  /** Dark frames alone, no stars: the warm-pixel pattern must not pass for a star field. */
  @Test fun bareDarkFramesAreNotStacked() {
    for ((a, b) in listOf("f000028.raw" to "f000029.raw", "f000009.raw" to "f000010.raw")) {
      val m1 = darkFrame(a); val m2 = darkFrame(b)
      assumeTrue("dark session not on this machine", m1 != null && m2 != null)
      val stack = LiveStack()
      val r1 = stack.add(m1!!); val r2 = stack.add(m2!!)
      println("bare darks $a, $b: ${r1.reason} (${r1.stars} specks); ${r2.reason} (${r2.stars} specks, ${r2.matched} matched)")
      // The second is taken as a new reference (see stackRecoversFromAReferenceWithoutStars), never matched.
      assertTrue("$b matched $a: ${r2.matched} specks", r2.reason != "ok")
      assertEquals(1, stack.frames)
    }
  }

  /** Stacking started with the lens capped: the specks become the reference, then real stars replace them. */
  @Test fun stackRecoversFromAReferenceWithoutStars() {
    val dark = darkFrame("f000028.raw"); val dark2 = darkFrame("f000029.raw")
    assumeTrue("dark session not on this machine", dark != null && dark2 != null)
    val sky = FakeSky(width = dark!!.width, height = dark.height, starCount = 60, seed = 11, hotPixels = 0)
    val stack = LiveStack()
    assertEquals("reference", stack.add(dark).reason)
    val r = stack.add(sky.onto(dark2!!, fluxScale = 0.5, noiseSeed = 1))
    assertEquals("reference (the previous one matched nothing)", r.reason)
    val r2 = stack.add(sky.onto(dark, 2.0, 1.0, fluxScale = 0.5, noiseSeed = 2))
    assertEquals("ok", r2.reason)
    assertEquals(2, stack.frames)
  }

  @Test fun realDarkFramesAverageDown() {
    assumeTrue("dark session not on this machine", darkSession.isDirectory)
    val group = darkSession.listFiles { f -> f.name.endsWith(".raw") }!!.sortedBy { it.name }.filter { raw ->
      val meta = JSONObject(File(raw.path.removeSuffix(".raw") + ".json").readText())
      meta.optInt("iso") in 3000..3400 && abs(meta.optLong("exposure_ns") / 1e9 - 2.0) < 0.1
    }
    assumeTrue("need at least 3 frames at ISO 3200, 2 s", group.size >= 3)
    val stack = LiveStack()
    var single = 0f
    for ((i, raw) in group.withIndex()) {
      val p = readRecorded(raw).first.toPlanes()
      val nz = centralNoise(p.luminance(), p.width, p.height)
      if (i == 0) single = nz
      stack.addAligned(p, Similarity.IDENTITY, nz)
    }
    val (lum, _) = stackLuminance(stack)
    val stacked = centralNoise(lum, stack.width, stack.height)
    println("real darks, ${group.size} frames: single-frame noise $single, stacked $stacked, ideal ${single / sqrt(group.size.toFloat())}")
    // Fixed-pattern noise doesn't average away, so only require a clear drop.
    assertTrue(stacked < single * 0.85f)
  }
}
