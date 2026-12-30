package io.github.praveenchandrahas.pocketobservatory.core

import kotlin.math.max
import kotlin.math.min

/** Something to look at: a deep-sky object from the catalogue, or a Solar System body. */
class Target(
  val id: String,
  val name: String,
  val type: String,
  val raDec: RaDec? = null,
  val body: Bodies.Body? = null,
  val catalogueMag: Double = 99.0,
  /** Largest dimension, arcminutes; 0 if unknown or point-like. */
  val sizeArcmin: Double = 0.0,
) {
  val label: String get() = if (name.isBlank() || name == id) id else "$id $name"

  fun altAz(time: SkyTime, site: Site): AltAz =
    if (body != null) Bodies.altAz(body, time, site) else Sky.toAltAz(raDec!!, time, site)

  fun magnitude(time: SkyTime): Double = if (body != null) Bodies.magnitude(body, time) else catalogueMag

  fun sizeArcminAt(time: SkyTime): Double = if (body != null) Bodies.diameterArcsec(body, time) / 60 else sizeArcmin

  companion object {
    /** The planets and the Moon. The Sun is deliberately not a target. */
    val bodies: List<Target> = Bodies.Body.values().filter { it != Bodies.Body.Sun }.map {
      Target(it.label, it.label, if (it == Bodies.Body.Moon) "moon" else "planet", body = it)
    }

    /** Deep-sky targets from targets.csv (derived from OpenNGC, CC-BY-SA-4.0). */
    val catalogue: List<Target> by lazy {
      val text = Target::class.java.getResource("/targets.csv")?.readText() ?: return@lazy emptyList()
      text.lineSequence().drop(1).filter { it.isNotBlank() }.map { line ->
        val f = line.split(',')
        Target(f[0], f[1], f[2], RaDec(f[3].toDouble(), f[4].toDouble()), catalogueMag = f[5].toDouble(), sizeArcmin = f[6].toDouble())
      }.toList()
    }

    val all: List<Target> by lazy { bodies + catalogue }

    fun find(id: String): Target? = all.firstOrNull { it.id.equals(id, ignoreCase = true) || it.name.equals(id, ignoreCase = true) }
  }
}

/** What the camera sees through: decides which targets are worth showing. */
data class Optic(
  val id: String,
  val label: String,
  /** Width of the usable field, degrees (the round field of a monocular: its diameter). */
  val fieldDeg: Double,
  /** Image scale on the 12.5 MP RAW frame, arcseconds per pixel. */
  val arcsecPerPixel: Double,
  /** Faintest catalogue magnitude worth listing from a city sky, a rough estimate. */
  val faintestCity: Double,
  /** The same from a dark site, a rough estimate. */
  val faintestDark: Double,
) {
  companion object {
    // Figures from docs/device-12r.md and the handover; the magnitude limits are estimates.
    val BARE = Optic("bare", "Phone alone", 57.6, 73.8, 3.0, 6.0)
    val MONOCULAR = Optic("monocular", "12x50 monocular", 5.0, 6.2, 7.0, 9.5)
    val TELESCOPE = Optic("telescope", "70 mm telescope", 2.5, 3.7, 8.0, 10.5)
    val all = listOf(BARE, MONOCULAR, TELESCOPE)
    fun find(id: String) = all.firstOrNull { it.id == id }
  }
}

/** The night's plan: what is up, what is worth looking at, and when. */
object Tonight {
  /** Never point at anything this close to the Sun. */
  const val SUN_KEEP_OUT_DEG = 20.0

  class Darkness(
    val sunAltDeg: Double,
    val moonAltDeg: Double,
    val moonIllumination: Double,
    /** Start and end of astronomical darkness (Sun below -18 degrees) within the next 24 h, Unix ms; null if none. */
    val darkStartMs: Long?,
    val darkEndMs: Long?,
  ) {
    val state: String get() = when {
      sunAltDeg > 0 -> "day"
      sunAltDeg > -6 -> "civil twilight"
      sunAltDeg > -12 -> "nautical twilight"
      sunAltDeg > -18 -> "astronomical twilight"
      else -> "dark"
    }
  }

  class Entry(
    val target: Target,
    val now: AltAz,
    val magnitude: Double,
    val sizeArcmin: Double,
    val sunSeparationDeg: Double,
    /** Highest altitude in the coming night window and when it happens. */
    val bestAltDeg: Double,
    val bestTimeMs: Long,
    /** When it next rises above and sets below the minimum altitude, Unix ms; null if it does not within the window. */
    val upFromMs: Long?,
    val upUntilMs: Long?,
    val score: Double,
    val notes: List<String>,
  ) {
    val tooCloseToSun get() = sunSeparationDeg < SUN_KEEP_OUT_DEG
  }

  fun darkness(time: SkyTime, site: Site): Darkness {
    val sunAlt = { ms: Long -> Bodies.altAz(Bodies.Body.Sun, SkyTime(ms), site, refraction = false).altDeg }
    var start: Long? = null; var end: Long? = null
    val step = 5 * 60_000L
    var prev = sunAlt(time.unixMs) < -18
    if (prev) start = time.unixMs
    var t = time.unixMs + step
    while (t <= time.unixMs + 24 * 3_600_000L && end == null) {
      val dark = sunAlt(t) < -18
      if (dark && !prev && start == null) start = t
      if (!dark && prev && start != null) end = t
      prev = dark; t += step
    }
    return Darkness(sunAlt(time.unixMs), Bodies.altAz(Bodies.Body.Moon, time, site).altDeg, Bodies.moonIllumination(time), start, end)
  }

  /**
   * Ranks the targets. The window searched is from [time] to the end of the coming night (the next
   * time the Sun rises above -6 degrees after having been below it), sampled every 10 minutes.
   */
  fun plan(time: SkyTime, site: Site, optic: Optic, minAltDeg: Double = 20.0, darkSite: Boolean = false, targets: List<Target> = Target.all): List<Entry> {
    val step = 10 * 60_000L
    val samples = ArrayList<Long>()
    var t = time.unixMs
    var sawNight = false
    while (t <= time.unixMs + 24 * 3_600_000L) {
      samples += t
      val sun = Bodies.altAz(Bodies.Body.Sun, SkyTime(t), site, refraction = false).altDeg
      if (sun < -6) sawNight = true else if (sawNight) break
      t += step
    }
    val sunNow = Bodies.altAz(Bodies.Body.Sun, time, site, refraction = false)
    val night = samples.filter { Bodies.altAz(Bodies.Body.Sun, SkyTime(it), site, refraction = false).altDeg < -6 }.toSet()
    val faintest = if (darkSite) optic.faintestDark else optic.faintestCity

    return targets.mapNotNull { target ->
      val now = target.altAz(time, site)
      val mag = target.magnitude(time)
      val size = target.sizeArcminAt(time)
      val sunSep = now.separationDeg(sunNow)
      var best = -90.0; var bestT = time.unixMs; var from: Long? = null; var until: Long? = null; var prevUp = now.altDeg >= minAltDeg
      if (prevUp) from = time.unixMs
      for (s in samples) {
        val a = if (s == time.unixMs) now.altDeg else target.altAz(SkyTime(s), site).altDeg
        // Planets and the Moon can be worth a look in twilight; deep-sky objects only at night.
        val counts = target.body != null || s in night
        if (counts && a > best) { best = a; bestT = s }
        val up = a >= minAltDeg
        if (up && !prevUp && from == null) from = s
        if (!up && prevUp && until == null && from != null) until = s
        prevUp = up
      }
      if (best < minAltDeg) return@mapNotNull null
      val notes = ArrayList<String>()
      if (sunSep < SUN_KEEP_OUT_DEG) notes += "too close to the Sun: blocked"
      if (mag > faintest) notes += "probably too faint for this optic here"
      val pixels = size * 60 / optic.arcsecPerPixel
      if (size > 0 && pixels < 8) notes += "a dot at this scale"
      if (size > optic.fieldDeg * 60) notes += "larger than the field"
      // Score: brightness relative to what the optic can reach, size on the picture, and altitude.
      val brightness = (faintest - mag).coerceIn(-3.0, 10.0)
      val sizeScore = if (target.body == Bodies.Body.Moon) 3.0 else if (size <= 0) 0.0 else min(3.0, kotlin.math.ln(1 + pixels / 8))
      val altScore = (best - minAltDeg) / 30
      var score = brightness + sizeScore + altScore
      if (sunSep < SUN_KEEP_OUT_DEG) score -= 100
      Entry(target, now, mag, size, sunSep, best, bestT, from, until, score, notes)
    }.sortedByDescending { it.score }
  }

  /** True if pointing at [h] now would bring the Sun within the keep-out circle. */
  fun forbidden(h: AltAz, time: SkyTime, site: Site): Boolean =
    h.separationDeg(Bodies.altAz(Bodies.Body.Sun, time, site)) < SUN_KEEP_OUT_DEG

  @Suppress("unused") private fun clamp(v: Double, lo: Double, hi: Double) = max(lo, min(hi, v))
}
