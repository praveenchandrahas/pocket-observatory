package io.github.praveenchandrahas.pocketobservatory.core

import kotlin.math.abs
import kotlin.math.cos
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Test

/** Checks the sky maths against positions made by astropy (tools/make_sky_reference.py). */
class SkyTest {
  private val ref = JSONObject(javaClass.getResource("/sky_reference.json")!!.readText())

  /** Separation between two alt/az positions, arcseconds. */
  private fun sep(a: AltAz, altDeg: Double, azDeg: Double) = a.separationDeg(AltAz(altDeg, azDeg)) * 3600

  private fun forEachCase(block: (JSONObject, SkyTime, Site) -> Unit) {
    val cases = ref.getJSONArray("cases")
    for (i in 0 until cases.length()) {
      val c = cases.getJSONObject(i)
      block(c, SkyTime(c.getLong("unix_ms")), Site(c.getDouble("lat"), c.getDouble("lon"), c.getDouble("height")))
    }
  }

  @Test fun starsMatchAstropy() {
    var worst = 0.0
    forEachCase { c, time, site ->
      val stars = c.getJSONObject("stars")
      for (name in stars.keys()) {
        val s = stars.getJSONObject(name)
        val mine = Sky.toAltAz(RaDec(s.getDouble("ra"), s.getDouble("dec")), time, site, refraction = false)
        val e = sep(mine, s.getDouble("alt"), s.getDouble("az"))
        worst = maxOf(worst, e)
        assertTrue("$name ${c.getString("time")} ${c.getString("site")}: off by ${"%.2f".format(e)} arcsec", e < 2.0)
      }
    }
    println("stars: worst error %.2f arcsec".format(worst))
  }

  @Test fun inverseRoundTrips() {
    forEachCase { c, time, site ->
      val stars = c.getJSONObject("stars")
      for (name in stars.keys()) {
        val s = stars.getJSONObject(name)
        val p = RaDec(s.getDouble("ra"), s.getDouble("dec"))
        for (refr in listOf(false, true)) {
          val h = Sky.toAltAz(p, time, site, refr)
          if (h.altDeg < 5) continue
          val back = Sky.toRaDec(h, time, site, refr)
          val e = Vec3.fromSpherical(back.raDeg, back.decDeg).angleTo(Vec3.fromSpherical(p.raDeg, p.decDeg)) * 3600
          assertTrue("$name round trip off by $e arcsec (refraction $refr)", e < 1.0)
        }
      }
    }
  }

  @Test fun refractionMatchesAstropy() {
    var worst = 0.0
    forEachCase { _, _, _ -> }
    forEachCase { c, _, _ ->
      val stars = c.getJSONObject("stars")
      for (name in stars.keys()) {
        val s = stars.getJSONObject(name)
        val alt = s.getDouble("alt")
        if (alt < 15) continue
        val theirs = (s.getDouble("alt_refr") - alt) * 3600
        val mine = Sky.refractionFromTrue(alt) * 3600
        worst = maxOf(worst, abs(theirs - mine))
        assertTrue("$name at $alt deg: refraction $mine vs $theirs arcsec", abs(theirs - mine) < 10)
      }
    }
    println("refraction above 15 deg: worst difference %.1f arcsec".format(worst))
  }

  @Test fun bodiesMatchAstropy() {
    // Allowed error, arcseconds. The planets use mean orbits (Standish, JPL), whose published
    // errors for 1800-2050 are up to about 10 arcminutes for Jupiter and Saturn.
    val allowed = mapOf("sun" to 30.0, "moon" to 30.0, "mercury" to 60.0, "venus" to 60.0, "mars" to 90.0,
      "jupiter" to 600.0, "saturn" to 900.0, "uranus" to 120.0, "neptune" to 60.0)
    val worst = HashMap<String, Double>()
    forEachCase { c, time, site ->
      val bodies = c.getJSONObject("bodies")
      for (b in Bodies.Body.values()) {
        val key = b.name.lowercase()
        val r = bodies.getJSONObject(key)
        val e = sep(Bodies.altAz(b, time, site, refraction = false), r.getDouble("alt"), r.getDouble("az"))
        worst[key] = maxOf(worst[key] ?: 0.0, e)
        assertTrue("$key ${c.getString("time")} ${c.getString("site")}: off by ${"%.1f".format(e)} arcsec", e < allowed.getValue(key))
      }
    }
    println("bodies, worst error in arcsec: " + worst.entries.sortedBy { it.key }.joinToString { "${it.key} %.1f".format(it.value) })
  }

  @Test fun moonPhaseIsSane() {
    // Full moon 2027-01-22 about 12:17 UTC, new moon 2027-01-07 about 20:24 UTC (USNO).
    val full = Bodies.moonIllumination(SkyTime(1800620220000L))
    val new = Bodies.moonIllumination(SkyTime(1799353440000L))
    assertTrue("full moon illumination $full", full > 0.99)
    assertTrue("new moon illumination $new", new < 0.01)
  }

  @Test fun anglesWrap() {
    assertTrue(abs(wrap360(-10.0) - 350.0) < 1e-12)
    assertTrue(abs(wrap180(350.0) + 10.0) < 1e-12)
    assertTrue(abs(cos(0.0) - 1) < 1e-12)
  }
}
