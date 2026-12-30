package io.github.praveenchandrahas.pocketobservatory.core

import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

const val DEG = PI / 180.0
const val ARCSEC = DEG / 3600.0

/** Brings an angle in degrees into 0..360. */
fun wrap360(d: Double): Double { val r = d % 360.0; return if (r < 0) r + 360.0 else r }

/** Brings an angle in degrees into -180..180. */
fun wrap180(d: Double): Double { val r = wrap360(d); return if (r > 180.0) r - 360.0 else r }

class Vec3(val x: Double, val y: Double, val z: Double) {
  operator fun plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)
  operator fun minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)
  operator fun times(k: Double) = Vec3(x * k, y * k, z * k)
  fun dot(o: Vec3) = x * o.x + y * o.y + z * o.z
  fun norm() = sqrt(dot(this))
  fun unit(): Vec3 { val n = norm(); return Vec3(x / n, y / n, z / n) }
  /** Angle between two directions, in degrees. */
  fun angleTo(o: Vec3): Double = acos((dot(o) / (norm() * o.norm())).coerceIn(-1.0, 1.0)) / DEG

  companion object {
    /** Unit vector from a longitude-like and a latitude-like angle, both in degrees. */
    fun fromSpherical(lonDeg: Double, latDeg: Double): Vec3 {
      val c = cos(latDeg * DEG)
      return Vec3(c * cos(lonDeg * DEG), c * sin(lonDeg * DEG), sin(latDeg * DEG))
    }
  }
}

/** A 3x3 matrix, row by row. */
class Mat3(private val m: DoubleArray) {
  operator fun times(v: Vec3) = Vec3(
    m[0] * v.x + m[1] * v.y + m[2] * v.z,
    m[3] * v.x + m[4] * v.y + m[5] * v.z,
    m[6] * v.x + m[7] * v.y + m[8] * v.z,
  )

  operator fun times(o: Mat3): Mat3 {
    val r = DoubleArray(9)
    for (i in 0..2) for (j in 0..2) r[i * 3 + j] = m[i * 3] * o.m[j] + m[i * 3 + 1] * o.m[3 + j] + m[i * 3 + 2] * o.m[6 + j]
    return Mat3(r)
  }

  fun transpose() = Mat3(doubleArrayOf(m[0], m[3], m[6], m[1], m[4], m[7], m[2], m[5], m[8]))

  companion object {
    // Rotations of the coordinate frame (not of the vector) about each axis, angle in radians.
    fun rotX(a: Double): Mat3 { val c = cos(a); val s = sin(a); return Mat3(doubleArrayOf(1.0, 0.0, 0.0, 0.0, c, s, 0.0, -s, c)) }
    fun rotZ(a: Double): Mat3 { val c = cos(a); val s = sin(a); return Mat3(doubleArrayOf(c, s, 0.0, -s, c, 0.0, 0.0, 0.0, 1.0)) }
  }
}
