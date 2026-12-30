package io.github.praveenchandrahas.pocketobservatory.core

import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/** A moment, from the phone's clock. UT1 is taken to equal UTC (an error under 0.9 s, or 14 arcsec of sky). */
class SkyTime(val unixMs: Long) {
  val jdUtc: Double get() = unixMs / 86_400_000.0 + 2440587.5
  /** Julian centuries of Terrestrial Time since J2000. TT - UTC is 69.184 s until the next leap second. */
  val t: Double get() = (jdUtc + 69.184 / 86400.0 - 2451545.0) / 36525.0
}

/** Where the observer is. Longitude is positive east. */
data class Site(val latDeg: Double, val lonDeg: Double, val heightM: Double = 0.0)

/** Altitude above the horizon and azimuth from north through east, in degrees. */
data class AltAz(val altDeg: Double, val azDeg: Double) {
  fun toVec() = Vec3.fromSpherical(90.0 - azDeg, altDeg) // x east, y north, z up
  fun separationDeg(o: AltAz) = toVec().angleTo(o.toVec())
}

/** Right ascension and declination in the fixed (ICRS, "J2000") frame, in degrees. */
data class RaDec(val raDeg: Double, val decDeg: Double)

/**
 * Turns catalogue positions into where to look from the ground, and back.
 *
 * Included: precession, nutation (21 largest terms), annual and daily aberration, Earth
 * rotation, and refraction. Left out because they are far below a pixel here: polar motion,
 * UT1-UTC, light bending by the Sun, and stellar parallax.
 */
object Sky {
  // ---- Earth orientation ----

  internal class Nutation(val dpsi: Double, val deps: Double)

  // Multiples of D, M, M', F, Omega, then longitude and obliquity coefficients in 0.0001 arcsec
  // with their rates per century (IAU 1980 series, largest terms).
  private val NUT = arrayOf(
    doubleArrayOf(0.0, 0.0, 0.0, 0.0, 1.0, -171996.0, -174.2, 92025.0, 8.9),
    doubleArrayOf(-2.0, 0.0, 0.0, 2.0, 2.0, -13187.0, -1.6, 5736.0, -3.1),
    doubleArrayOf(0.0, 0.0, 0.0, 2.0, 2.0, -2274.0, -0.2, 977.0, -0.5),
    doubleArrayOf(0.0, 0.0, 0.0, 0.0, 2.0, 2062.0, 0.2, -895.0, 0.5),
    doubleArrayOf(0.0, 1.0, 0.0, 0.0, 0.0, 1426.0, -3.4, 54.0, -0.1),
    doubleArrayOf(0.0, 0.0, 1.0, 0.0, 0.0, 712.0, 0.1, -7.0, 0.0),
    doubleArrayOf(-2.0, 1.0, 0.0, 2.0, 2.0, -517.0, 1.2, 224.0, -0.6),
    doubleArrayOf(0.0, 0.0, 0.0, 2.0, 1.0, -386.0, -0.4, 200.0, 0.0),
    doubleArrayOf(0.0, 0.0, 1.0, 2.0, 2.0, -301.0, 0.0, 129.0, -0.1),
    doubleArrayOf(-2.0, -1.0, 0.0, 2.0, 2.0, 217.0, -0.5, -95.0, 0.3),
    doubleArrayOf(-2.0, 0.0, 1.0, 0.0, 0.0, -158.0, 0.0, 0.0, 0.0),
    doubleArrayOf(-2.0, 0.0, 0.0, 2.0, 1.0, 129.0, 0.1, -70.0, 0.0),
    doubleArrayOf(0.0, 0.0, -1.0, 2.0, 2.0, 123.0, 0.0, -53.0, 0.0),
    doubleArrayOf(2.0, 0.0, 0.0, 0.0, 0.0, 63.0, 0.0, 0.0, 0.0),
    doubleArrayOf(0.0, 0.0, 1.0, 0.0, 1.0, 63.0, 0.1, -33.0, 0.0),
    doubleArrayOf(2.0, 0.0, -1.0, 2.0, 2.0, -59.0, 0.0, 26.0, 0.0),
    doubleArrayOf(0.0, 0.0, -1.0, 0.0, 1.0, -58.0, -0.1, 32.0, 0.0),
    doubleArrayOf(0.0, 0.0, 1.0, 2.0, 1.0, -51.0, 0.0, 27.0, 0.0),
    doubleArrayOf(-2.0, 0.0, 2.0, 0.0, 0.0, 48.0, 0.0, 0.0, 0.0),
    doubleArrayOf(0.0, 0.0, -2.0, 2.0, 1.0, 46.0, 0.0, -24.0, 0.0),
    doubleArrayOf(2.0, 0.0, 0.0, 2.0, 2.0, -38.0, 0.0, 16.0, 0.0),
  )

  internal fun nutation(t: Double): Nutation {
    val d = (297.85036 + 445267.111480 * t - 0.0019142 * t * t) * DEG
    val m = (357.52772 + 35999.050340 * t - 0.0001603 * t * t) * DEG
    val mp = (134.96298 + 477198.867398 * t + 0.0086972 * t * t) * DEG
    val f = (93.27191 + 483202.017538 * t - 0.0036825 * t * t) * DEG
    val om = (125.04452 - 1934.136261 * t + 0.0020708 * t * t) * DEG
    var dpsi = 0.0; var deps = 0.0
    for (r in NUT) {
      val arg = r[0] * d + r[1] * m + r[2] * mp + r[3] * f + r[4] * om
      dpsi += (r[5] + r[6] * t) * sin(arg)
      deps += (r[7] + r[8] * t) * cos(arg)
    }
    return Nutation(dpsi * 1e-4 * ARCSEC, deps * 1e-4 * ARCSEC)
  }

  /** Mean obliquity of the ecliptic (IAU 2006), radians. */
  internal fun meanObliquity(t: Double) =
    (84381.406 + (-46.836769 + (-0.0001831 + (0.00200340 + (-0.000000576 - 0.0000000434 * t) * t) * t) * t) * t) * ARCSEC

  /** Rotation from the fixed frame to the true equator and equinox of the date (IAU 2006 precession). */
  internal fun fixedToOfDate(t: Double): Mat3 {
    val n = nutation(t)
    val gamb = (-0.052928 + (10.556378 + (0.4932044 + (-0.00031238 + (-0.000002788 + 0.0000000260 * t) * t) * t) * t) * t) * ARCSEC
    val phib = (84381.412819 + (-46.811016 + (0.0511268 + (0.00053289 + (-0.000000440 - 0.0000000176 * t) * t) * t) * t) * t) * ARCSEC
    val psib = (-0.041775 + (5038.481484 + (1.5584175 + (-0.00018522 + (-0.000026452 - 0.0000000148 * t) * t) * t) * t) * t) * ARCSEC
    val epsa = meanObliquity(t)
    return Mat3.rotX(-(epsa + n.deps)) * Mat3.rotZ(-(psib + n.dpsi)) * Mat3.rotX(phib) * Mat3.rotZ(gamb)
  }

  /** Greenwich apparent sidereal time, radians. */
  internal fun gast(time: SkyTime): Double {
    val t = time.t
    val du = time.jdUtc - 2451545.0
    val era = 2 * PI * ((0.7790572732640 + 1.00273781191135448 * du) % 1.0)
    val gmstMinusEra = (0.014506 + (4612.156534 + (1.3915817 + (-0.00000044 + (-0.000029956 - 0.0000000368 * t) * t) * t) * t) * t) * ARCSEC
    return era + gmstMinusEra + nutation(t).dpsi * cos(meanObliquity(t))
  }

  /** Earth's velocity as a fraction of the speed of light, in the equator-of-date frame. */
  private fun earthVelocity(t: Double): Vec3 {
    val l0 = 280.46646 + 36000.76983 * t
    val m = (357.52911 + 35999.05029 * t) * DEG
    val e = 0.016708634 - 0.000042037 * t
    val c = (1.914602 - 0.004817 * t) * sin(m) + 0.019993 * sin(2 * m) + 0.000289 * sin(3 * m)
    val sun = (l0 + c) * DEG
    val peri = (102.93735 + 1.71946 * t) * DEG
    val k = 20.49552 * ARCSEC
    val vx = k * (sin(sun) - e * sin(peri))
    val vy = k * (-cos(sun) + e * cos(peri))
    val eps = meanObliquity(t)
    return Vec3(vx, vy * cos(eps), vy * sin(eps))
  }

  // ---- refraction ----

  /** How much refraction lifts an object whose true altitude is [altDeg], in degrees (sea level, 10 C). */
  internal fun refractionFromTrue(altDeg: Double): Double {
    if (altDeg < -1.5) return 0.0
    return 1.02 / tan((altDeg + 10.3 / (altDeg + 5.11)) * DEG) / 60.0
  }

  /**
   * The same, starting from the apparent altitude. Solved as the exact inverse of
   * [refractionFromTrue] so that converting there and back returns the same position.
   */
  internal fun refractionFromApparent(altDeg: Double): Double {
    if (altDeg < -1.0) return 0.0
    var r = 1.0 / tan((altDeg + 7.31 / (altDeg + 4.4)) * DEG) / 60.0 // Saemundsson, as a first guess
    repeat(4) { r = refractionFromTrue(altDeg - r) }
    return r
  }

  // ---- the two halves of the chain ----

  /** Fixed-frame direction to apparent direction on the equator of the date. */
  internal fun toOfDate(v: Vec3, t: Double): Vec3 = addAberration(toOfDateNoAberration(v, t), t)

  internal fun toOfDateNoAberration(v: Vec3, t: Double): Vec3 = fixedToOfDate(t) * v.unit()

  /** Shifts a direction on the equator of the date by annual aberration; keeps its length. */
  internal fun addAberration(v: Vec3, t: Double): Vec3 = (v.unit() + earthVelocity(t)).unit() * v.norm()

  /** Direction on the equator of the date to east/north/up at the site. */
  internal fun ofDateToLocal(v: Vec3, time: SkyTime, site: Site): Vec3 {
    val h = Mat3.rotZ(gast(time) + site.lonDeg * DEG) * v // x to the meridian, y east, z to the pole
    val sp = sin(site.latDeg * DEG); val cp = cos(site.latDeg * DEG)
    // The observer is carried east by the Earth's spin, which shifts everything slightly (0.3 arcsec).
    val east = h.y + 1.5507e-6 * cp
    return Vec3(east, -h.x * sp + h.z * cp, h.x * cp + h.z * sp).unit()
  }

  private fun localToAltAz(v: Vec3, refraction: Boolean): AltAz {
    var alt = asin(v.z.coerceIn(-1.0, 1.0)) / DEG
    if (refraction) alt += refractionFromTrue(alt)
    return AltAz(alt, wrap360(atan2(v.x, v.y) / DEG))
  }

  // ---- public ----

  /** Where a fixed-frame direction (a star, a nebula, or a planet's computed direction) appears. */
  fun toAltAz(v: Vec3, time: SkyTime, site: Site, refraction: Boolean = true): AltAz =
    localToAltAz(ofDateToLocal(toOfDate(v, time.t), time, site), refraction)

  fun toAltAz(p: RaDec, time: SkyTime, site: Site, refraction: Boolean = true): AltAz =
    toAltAz(Vec3.fromSpherical(p.raDeg, p.decDeg), time, site, refraction)

  /** The catalogue position that appears at a given altitude and azimuth. */
  fun toRaDec(h: AltAz, time: SkyTime, site: Site, refraction: Boolean = true): RaDec {
    val alt = if (refraction) h.altDeg - refractionFromApparent(h.altDeg) else h.altDeg
    val l = AltAz(alt, h.azDeg).toVec()
    val sp = sin(site.latDeg * DEG); val cp = cos(site.latDeg * DEG)
    val hv = Vec3(-l.y * sp + l.z * cp, l.x - 1.5507e-6 * cp, l.y * cp + l.z * sp)
    val ofDate = Mat3.rotZ(gast(time) + site.lonDeg * DEG).transpose() * hv
    val v = fixedToOfDate(time.t).transpose() * (ofDate.unit() - earthVelocity(time.t)).unit()
    return RaDec(wrap360(atan2(v.y, v.x) / DEG), asin(v.z.coerceIn(-1.0, 1.0)) / DEG)
  }

  /** The observer's position from the Earth's centre in km, on the equator of the date. */
  internal fun observerKm(time: SkyTime, site: Site): Vec3 {
    val a = 6378.14; val phi = site.latDeg * DEG
    val u = atan(0.99664719 * tan(phi))
    val h = site.heightM / 1000.0 / a
    val rhoSin = 0.99664719 * sin(u) + h * sin(phi)
    val rhoCos = cos(u) + h * cos(phi)
    val last = gast(time) + site.lonDeg * DEG
    return Vec3(a * rhoCos * cos(last), a * rhoCos * sin(last), a * rhoSin)
  }

  /** Altitude and azimuth of a body given by its position on the equator of the date, in km from the Earth's centre. */
  internal fun nearbyToAltAz(ofDateKm: Vec3, time: SkyTime, site: Site, refraction: Boolean): AltAz =
    localToAltAz(ofDateToLocal((ofDateKm - observerKm(time, site)).unit(), time, site), refraction)

  @Suppress("unused")
  private fun hypot3(v: Vec3) = sqrt(v.dot(v))
}
