package io.github.praveenchandrahas.pocketobservatory.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Positions of the Sun, Moon and planets from short published series, so the app needs no
 * data files. Accuracy against astropy is measured in SkyTest; see the numbers there. It is
 * far better than the phone's compass, and the star solver corrects the rest.
 */
object Bodies {
  enum class Body(val label: String) { Sun("Sun"), Moon("Moon"), Mercury("Mercury"), Venus("Venus"), Mars("Mars"), Jupiter("Jupiter"), Saturn("Saturn"), Uranus("Uranus"), Neptune("Neptune") }

  const val AU_KM = 149_597_870.7
  private const val LIGHT_DAYS_PER_AU = 0.0057755183

  // Keplerian elements and their rates per century, valid 1800 to 2050 (Standish, JPL):
  // a (au), e, I, L, longitude of perihelion, longitude of node (degrees).
  private val ELEMENTS = mapOf(
    Body.Mercury to doubleArrayOf(0.38709927, 0.00000037, 0.20563593, 0.00001906, 7.00497902, -0.00594749, 252.25032350, 149472.67411175, 77.45779628, 0.16047689, 48.33076593, -0.12534081),
    Body.Venus to doubleArrayOf(0.72333566, 0.00000390, 0.00677672, -0.00004107, 3.39467605, -0.00078890, 181.97909950, 58517.81538729, 131.60246718, 0.00268329, 76.67984255, -0.27769418),
    Body.Sun to doubleArrayOf(1.00000261, 0.00000562, 0.01671123, -0.00004392, -0.00001531, -0.01294668, 100.46457166, 35999.37244981, 102.93768193, 0.32327364, 0.0, 0.0), // Earth-Moon barycentre
    Body.Mars to doubleArrayOf(1.52371034, 0.00001847, 0.09339410, 0.00007882, 1.84969142, -0.00813131, -4.55343205, 19140.30268499, -23.94362959, 0.44441088, 49.55953891, -0.29257343),
    Body.Jupiter to doubleArrayOf(5.20288700, -0.00011607, 0.04838624, -0.00013253, 1.30439695, -0.00183714, 34.39644051, 3034.74612775, 14.72847983, 0.21252668, 100.47390909, 0.20469106),
    Body.Saturn to doubleArrayOf(9.53667594, -0.00125060, 0.05386179, -0.00050991, 2.48599187, 0.00193609, 49.95424423, 1222.49362201, 92.59887831, -0.41897216, 113.66242448, -0.28867794),
    Body.Uranus to doubleArrayOf(19.18916464, -0.00196176, 0.04725744, -0.00004397, 0.77263783, -0.00242939, 313.23810451, 428.48202785, 170.95427630, 0.40805281, 74.01692503, 0.04240589),
    Body.Neptune to doubleArrayOf(30.06992276, 0.00026291, 0.00859048, 0.00005105, 1.77004347, 0.00035372, -55.12002969, 218.45945325, 44.96476227, -0.32241464, 131.78422574, -0.00508664),
  )

  /** Heliocentric position on the J2000 ecliptic, au. Body.Sun means the Earth-Moon barycentre. */
  private fun heliocentric(b: Body, t: Double): Vec3 {
    val e0 = ELEMENTS.getValue(b)
    val a = e0[0] + e0[1] * t
    val e = e0[2] + e0[3] * t
    val i = (e0[4] + e0[5] * t) * DEG
    val l = e0[6] + e0[7] * t
    val peri = e0[8] + e0[9] * t
    val node = (e0[10] + e0[11] * t) * DEG
    val w = peri * DEG - node
    val m = wrap180(l - peri) * DEG
    var ea = m + e * sin(m)
    repeat(8) { ea -= (ea - e * sin(ea) - m) / (1 - e * cos(ea)) }
    val xp = a * (cos(ea) - e); val yp = a * sqrt(1 - e * e) * sin(ea)
    val cw = cos(w); val sw = sin(w); val cn = cos(node); val sn = sin(node); val ci = cos(i); val si = sin(i)
    return Vec3(
      (cw * cn - sw * sn * ci) * xp + (-sw * cn - cw * sn * ci) * yp,
      (cw * sn + sw * cn * ci) * xp + (-sw * sn + cw * cn * ci) * yp,
      (sw * si) * xp + (cw * si) * yp,
    )
  }

  private val EPS_J2000 = 23.4392911 * DEG
  private fun eclipticToEquatorial(v: Vec3) = Vec3(v.x, v.y * cos(EPS_J2000) - v.z * sin(EPS_J2000), v.y * sin(EPS_J2000) + v.z * cos(EPS_J2000))

  /** Geocentric direction in the fixed frame and distance in au, light time allowed for. */
  private fun planet(b: Body, t: Double): Pair<Vec3, Double> {
    // The Earth sits off the Earth-Moon barycentre by 1/82.3 of the Moon's distance.
    val earth = heliocentric(Body.Sun, t) - moonGeocentricEcliptic(t) * (1.0 / 82.30057 / AU_KM)
    if (b == Body.Sun) { val v = earth * -1.0; return eclipticToEquatorial(v).unit() to v.norm() }
    var tau = 0.0; var v = Vec3(0.0, 0.0, 0.0)
    repeat(3) {
      v = heliocentric(b, t - tau / 36525.0) - earth
      tau = v.norm() * LIGHT_DAYS_PER_AU
    }
    return eclipticToEquatorial(v).unit() to v.norm()
  }

  // ---- the Moon: ELP-2000/82 truncated (Meeus, Astronomical Algorithms, chapter 47) ----

  // D, M, M', F multiples; longitude coefficient (1e-6 deg); distance coefficient (1e-3 km).
  private val MOON_LR = arrayOf(
    intArrayOf(0, 0, 1, 0, 6288774, -20905355), intArrayOf(2, 0, -1, 0, 1274027, -3699111), intArrayOf(2, 0, 0, 0, 658314, -2955968),
    intArrayOf(0, 0, 2, 0, 213618, -569925), intArrayOf(0, 1, 0, 0, -185116, 48888), intArrayOf(0, 0, 0, 2, -114332, -3149),
    intArrayOf(2, 0, -2, 0, 58793, 246158), intArrayOf(2, -1, -1, 0, 57066, -152138), intArrayOf(2, 0, 1, 0, 53322, -170733),
    intArrayOf(2, -1, 0, 0, 45758, -204586), intArrayOf(0, 1, -1, 0, -40923, -129620), intArrayOf(1, 0, 0, 0, -34720, 108743),
    intArrayOf(0, 1, 1, 0, -30383, 104755), intArrayOf(2, 0, 0, -2, 15327, 10321), intArrayOf(0, 0, 1, 2, -12528, 0),
    intArrayOf(0, 0, 1, -2, 10980, 79661), intArrayOf(4, 0, -1, 0, 10675, -34782), intArrayOf(0, 0, 3, 0, 10034, -23210),
    intArrayOf(4, 0, -2, 0, 8548, -21636), intArrayOf(2, 1, -1, 0, -7888, 24208), intArrayOf(2, 1, 0, 0, -6766, 30824),
    intArrayOf(1, 0, -1, 0, -5163, -8379), intArrayOf(1, 1, 0, 0, 4987, -16675), intArrayOf(2, -1, 1, 0, 4036, -12831),
    intArrayOf(2, 0, 2, 0, 3994, -10445), intArrayOf(4, 0, 0, 0, 3861, -11650), intArrayOf(2, 0, -3, 0, 3665, 14403),
    intArrayOf(0, 1, -2, 0, -2689, -7003), intArrayOf(2, 0, -1, 2, -2602, 0), intArrayOf(2, -1, -2, 0, 2390, 10056),
    intArrayOf(1, 0, 1, 0, -2348, 6322), intArrayOf(2, -2, 0, 0, 2236, -9884), intArrayOf(0, 1, 2, 0, -2120, 5751),
    intArrayOf(0, 2, 0, 0, -2069, 0), intArrayOf(2, -2, -1, 0, 2048, -4950), intArrayOf(2, 0, 1, -2, -1773, 4130),
    intArrayOf(2, 0, 0, 2, -1595, 0), intArrayOf(4, -1, -1, 0, 1215, -3958), intArrayOf(0, 0, 2, 2, -1110, 0),
    intArrayOf(3, 0, -1, 0, -892, 3258), intArrayOf(2, 1, 1, 0, -810, 2616), intArrayOf(4, -1, -2, 0, 759, -1897),
    intArrayOf(0, 2, -1, 0, -713, -2117), intArrayOf(2, 2, -1, 0, -700, 2354), intArrayOf(2, 1, -2, 0, 691, 0),
    intArrayOf(2, -1, 0, -2, 596, 0), intArrayOf(4, 0, 1, 0, 549, -1423), intArrayOf(0, 0, 4, 0, 537, -1117),
    intArrayOf(4, -1, 0, 0, 520, -1571), intArrayOf(1, 0, -2, 0, -487, -1739), intArrayOf(2, 1, 0, -2, -399, 0),
    intArrayOf(0, 0, 2, -2, -381, -4421), intArrayOf(1, 1, 1, 0, 351, 0), intArrayOf(3, 0, -2, 0, -340, 0),
    intArrayOf(4, 0, -3, 0, 330, 0), intArrayOf(2, -1, 2, 0, 327, 0), intArrayOf(0, 2, 1, 0, -323, 1165),
    intArrayOf(1, 1, -1, 0, 299, 0), intArrayOf(2, 0, 3, 0, 294, 0), intArrayOf(2, 0, -1, -2, 0, 8752),
  )

  // D, M, M', F multiples; latitude coefficient (1e-6 deg).
  private val MOON_B = arrayOf(
    intArrayOf(0, 0, 0, 1, 5128122), intArrayOf(0, 0, 1, 1, 280602), intArrayOf(0, 0, 1, -1, 277693), intArrayOf(2, 0, 0, -1, 173237),
    intArrayOf(2, 0, -1, 1, 55413), intArrayOf(2, 0, -1, -1, 46271), intArrayOf(2, 0, 0, 1, 32573), intArrayOf(0, 0, 2, 1, 17198),
    intArrayOf(2, 0, 1, -1, 9266), intArrayOf(0, 0, 2, -1, 8822), intArrayOf(2, -1, 0, -1, 8216), intArrayOf(2, 0, -2, -1, 4324),
    intArrayOf(2, 0, 1, 1, 4200), intArrayOf(2, 1, 0, -1, -3359), intArrayOf(2, -1, -1, 1, 2463), intArrayOf(2, -1, 0, 1, 2211),
    intArrayOf(2, -1, -1, -1, 2065), intArrayOf(0, 1, -1, -1, -1870), intArrayOf(4, 0, -1, -1, 1828), intArrayOf(0, 1, 0, 1, -1794),
    intArrayOf(0, 0, 0, 3, -1749), intArrayOf(0, 1, -1, 1, -1565), intArrayOf(1, 0, 0, 1, -1491), intArrayOf(0, 1, 1, 1, -1475),
    intArrayOf(0, 1, 1, -1, -1410), intArrayOf(0, 1, 0, -1, -1344), intArrayOf(1, 0, 0, -1, -1335), intArrayOf(0, 0, 3, 1, 1107),
    intArrayOf(4, 0, 0, -1, 1021), intArrayOf(4, 0, -1, 1, 833), intArrayOf(0, 0, 1, -3, 777), intArrayOf(4, 0, -2, 1, 671),
    intArrayOf(2, 0, 0, -3, 607), intArrayOf(2, 0, 2, -1, 596), intArrayOf(2, -1, 1, -1, 491), intArrayOf(2, 0, -2, 1, -451),
    intArrayOf(0, 0, 3, -1, 439), intArrayOf(2, 0, 2, 1, 422), intArrayOf(2, 0, -3, -1, 421), intArrayOf(2, 1, -1, 1, -366),
    intArrayOf(2, 1, 0, 1, -351), intArrayOf(4, 0, 0, 1, 331), intArrayOf(2, -1, 1, 1, 315), intArrayOf(2, -2, 0, -1, 302),
    intArrayOf(0, 0, 1, 3, -283), intArrayOf(2, 1, 1, -1, -229), intArrayOf(1, 1, 0, -1, 223), intArrayOf(1, 1, 0, 1, 223),
    intArrayOf(0, 1, -2, -1, -220), intArrayOf(2, 1, -1, -1, -220), intArrayOf(1, 0, 1, 1, -185), intArrayOf(2, -1, -2, -1, 181),
    intArrayOf(0, 1, 2, 1, -177), intArrayOf(4, 0, -2, -1, 176), intArrayOf(4, -1, -1, -1, 166), intArrayOf(1, 0, 1, -1, -164),
    intArrayOf(4, 0, 1, -1, 132), intArrayOf(1, 0, -1, -1, -119), intArrayOf(4, -1, 0, -1, 115), intArrayOf(2, -2, 0, 1, 107),
  )

  /** Geocentric Moon on the ecliptic and equinox of the date (km), plus its longitude, latitude (degrees) and distance (km). */
  private fun moonOfDateEcliptic(t: Double): DoubleArray {
    val lp = 218.3164477 + 481267.88123421 * t - 0.0015786 * t * t + t * t * t / 538841 - t * t * t * t / 65194000
    val d = (297.8501921 + 445267.1114034 * t - 0.0018819 * t * t + t * t * t / 545868 - t * t * t * t / 113065000) * DEG
    val m = (357.5291092 + 35999.0502909 * t - 0.0001536 * t * t + t * t * t / 24490000) * DEG
    val mp = (134.9633964 + 477198.8675055 * t + 0.0087414 * t * t + t * t * t / 69699 - t * t * t * t / 14712000) * DEG
    val f = (93.2720950 + 483202.0175233 * t - 0.0036539 * t * t - t * t * t / 3526000 + t * t * t * t / 863310000) * DEG
    val a1 = (119.75 + 131.849 * t) * DEG; val a2 = (53.09 + 479264.290 * t) * DEG; val a3 = (313.45 + 481266.484 * t) * DEG
    val e = 1 - 0.002516 * t - 0.0000074 * t * t
    var sl = 0.0; var sr = 0.0; var sb = 0.0
    for (r in MOON_LR) {
      val arg = r[0] * d + r[1] * m + r[2] * mp + r[3] * f
      val ef = when (abs(r[1])) { 1 -> e; 2 -> e * e; else -> 1.0 }
      sl += r[4] * ef * sin(arg); sr += r[5] * ef * cos(arg)
    }
    for (r in MOON_B) {
      val ef = when (abs(r[1])) { 1 -> e; 2 -> e * e; else -> 1.0 }
      sb += r[4] * ef * sin(r[0] * d + r[1] * m + r[2] * mp + r[3] * f)
    }
    val lpr = lp * DEG
    sl += 3958 * sin(a1) + 1962 * sin(lpr - f) + 318 * sin(a2)
    sb += -2235 * sin(lpr) + 382 * sin(a3) + 175 * sin(a1 - f) + 175 * sin(a1 + f) + 127 * sin(lpr - mp) - 115 * sin(lpr + mp)
    val lon = lp + sl / 1e6; val lat = sb / 1e6; val dist = 385000.56 + sr / 1000
    val c = cos(lat * DEG)
    return doubleArrayOf(dist * c * cos(lon * DEG), dist * c * sin(lon * DEG), dist * sin(lat * DEG), lon, lat, dist)
  }

  /** Geocentric Moon on the J2000 ecliptic, km (precession from the date taken out). */
  private fun moonGeocentricEcliptic(t: Double): Vec3 {
    val r = moonOfDateEcliptic(t)
    // General precession in longitude since J2000.
    val p = (5029.0966 * t + 1.11113 * t * t) * ARCSEC / DEG
    val lon = (r[3] - p) * DEG; val lat = r[4] * DEG
    return Vec3(cos(lat) * cos(lon), cos(lat) * sin(lon), sin(lat)) * r[5]
  }

  /** Where a body appears from the site. Includes parallax, which matters for the Moon (up to 1 degree). */
  fun altAz(b: Body, time: SkyTime, site: Site, refraction: Boolean = true): AltAz {
    val t = time.t
    return if (b == Body.Moon) {
      // Moon on the true equator of the date, km, then seen from the observer rather than the Earth's centre.
      val r = moonOfDateEcliptic(t)
      val n = Sky.nutation(t)
      val eps = Sky.meanObliquity(t) + n.deps
      val lon = r[3] * DEG + n.dpsi; val lat = r[4] * DEG
      val ecl = Vec3(cos(lat) * cos(lon), cos(lat) * sin(lon), sin(lat)) * r[5]
      val eq = Vec3(ecl.x, ecl.y * cos(eps) - ecl.z * sin(eps), ecl.y * sin(eps) + ecl.z * cos(eps))
      Sky.nearbyToAltAz(eq, time, site, refraction)
    } else {
      val (dir, distAu) = planet(b, t)
      // Daily parallax is at most 9 arcsec for the Sun and less for planets beyond Venus; included anyway.
      val ofDate = Sky.toOfDateNoAberration(dir, t) * (distAu * AU_KM)
      Sky.nearbyToAltAz(Sky.addAberration(ofDate, t), time, site, refraction)
    }
  }

  /** Geocentric fixed-frame direction and distance (au), e.g. for tests. */
  fun geocentric(b: Body, time: SkyTime): Pair<Vec3, Double> = planet(b, time.t)

  /** Fraction of the Moon's disc that is lit, 0 to 1. */
  fun moonIllumination(time: SkyTime): Double {
    val (sun, sunAu) = planet(Body.Sun, time.t)
    val m = moonGeocentricEcliptic(time.t)
    val moon = eclipticToEquatorial(m).unit()
    val elong = acosSafe(sun.dot(moon))
    val i = atan2(sunAu * AU_KM * sin(elong), m.norm() - sunAu * AU_KM * cos(elong))
    return (1 + cos(i)) / 2
  }

  private fun acosSafe(x: Double) = PI / 2 - asin(x.coerceIn(-1.0, 1.0))

  /** Rough visual magnitude (enough to rank targets). */
  fun magnitude(b: Body, time: SkyTime): Double {
    val t = time.t
    if (b == Body.Sun) return -26.7
    if (b == Body.Moon) {
      val k = moonIllumination(time)
      return -12.7 + 2.5 * (1 - k) * 4 // crude: -12.7 full, about -2.7 at a thin crescent
    }
    val earth = heliocentric(Body.Sun, t)
    val p = heliocentric(b, t)
    val r = p.norm(); val delta = (p - earth).norm(); val rE = earth.norm()
    val phase = acosSafe((r * r + delta * delta - rE * rE) / (2 * r * delta)) / DEG
    val base = when (b) {
      Body.Mercury -> -0.613 + 6.328e-2 * phase - 1.6336e-3 * phase * phase + 3.3644e-5 * phase * phase * phase
      Body.Venus -> -4.384 - 1.044e-3 * phase + 3.687e-4 * phase * phase
      Body.Mars -> -1.601 + 0.02267 * phase - 0.0001302 * phase * phase
      Body.Jupiter -> -9.395 - 3.7e-4 * phase + 6.16e-4 * phase * phase
      Body.Saturn -> -8.914 + 0.026 * phase // ignores the rings' tilt
      Body.Uranus -> -7.110 + 0.002 * phase
      Body.Neptune -> -7.00
      else -> 0.0
    }
    return base + 5 * kotlin.math.log10(r * delta)
  }

  /** Apparent diameter in arcseconds. */
  fun diameterArcsec(b: Body, time: SkyTime): Double {
    val km = mapOf(Body.Sun to 1_392_700.0, Body.Moon to 3474.8, Body.Mercury to 4879.4, Body.Venus to 12_103.6, Body.Mars to 6779.0, Body.Jupiter to 139_820.0, Body.Saturn to 116_460.0, Body.Uranus to 50_724.0, Body.Neptune to 49_244.0).getValue(b)
    val dist = if (b == Body.Moon) moonOfDateEcliptic(time.t)[5] else planet(b, time.t).second * AU_KM
    return 2 * asin(km / 2 / dist) / ARCSEC
  }
}
