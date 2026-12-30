package io.github.praveenchandrahas.pocketobservatory.core

import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * Works out where the phone's back camera is looking from the phone's orientation sensors,
 * and how to move it to reach a target.
 *
 * Frames used here:
 * - Device: x to the right of the screen, y to the top of the screen, z out of the screen
 *   (Android's convention, phone held upright in portrait). The back camera looks along -z.
 * - World: x east, y north, z up. "North" is magnetic north until [declinationDeg] is applied.
 * - Image: the RAW frame as the sensor delivers it, 4096 x 3072, column to the right, row down.
 *   On the 12R the sensor sits turned by 90 degrees (SENSOR_ORIENTATION 90), so the image's
 *   right is the phone's bottom and the image's top is the phone's right edge.
 *
 * UNTESTED against the real phone's image orientation: check with a known object before trusting
 * the image-based numbers (the alt/az numbers do not depend on it).
 */
class Pointing(
  /** Magnetic declination at the site: true north minus magnetic north, degrees east positive. */
  var declinationDeg: Double = 0.0,
  /** Camera focal length in pixels and the image size, for placing targets on the picture. */
  val focalPx: Double = 2795.0,
  val imageWidth: Int = 4096,
  val imageHeight: Int = 3072,
  /** Degrees the image is turned from the phone's upright screen; 90 for the 12R's back camera. */
  val sensorOrientationDeg: Int = 90,
) {
  /** Correction learned from a sync, added to what the sensors say. */
  var syncAzDeg = 0.0
    private set
  var syncAltDeg = 0.0
    private set
  var synced = false
    private set

  /** Where the camera looks and how the picture is turned, from the sensors alone. */
  class Attitude(
    /** Camera axis. */
    val axis: AltAz,
    /** Turn of the image about the camera axis: the angle from "towards the zenith" to the image's up, clockwise as seen on the picture, degrees. */
    val imageRollDeg: Double,
    /** World-frame unit vectors of the image's right and up directions and of the camera axis. */
    internal val right: Vec3,
    internal val up: Vec3,
    internal val forward: Vec3,
  )

  /**
   * [r] is Android's rotation matrix from SensorManager.getRotationMatrix (row-major 3x3):
   * world = r * device. It is built from the rotation vector or from gravity and the magnetometer.
   */
  fun attitude(r: FloatArray): Attitude {
    require(r.size >= 9)
    fun col(i: Int) = Vec3(r[i].toDouble(), r[3 + i].toDouble(), r[6 + i].toDouble())
    val devX = col(0); val devY = col(1); val devZ = col(2)
    val forward = (devZ * -1.0).unit()
    // Image axes in device terms, for a sensor turned by sensorOrientationDeg.
    val (imgRight, imgUp) = when (((sensorOrientationDeg % 360) + 360) % 360) {
      0 -> devX to devY
      90 -> (devY * -1.0) to devX
      180 -> (devX * -1.0) to (devY * -1.0)
      else -> devY to (devX * -1.0)
    }
    val rot = Mat3.rotZ(-declinationDeg * DEG) // magnetic frame to true frame, about the vertical
    val f = rot.transpose() * forward
    val ri = rot.transpose() * imgRight
    val u = rot.transpose() * imgUp
    val alt = asin(f.z.coerceIn(-1.0, 1.0)) / DEG
    val az = wrap360(atan2(f.x, f.y) / DEG)
    // Image roll: compare the image's up with the direction towards the zenith on the picture.
    val zen = Vec3(0.0, 0.0, 1.0)
    val zenOnImage = (zen - f * zen.dot(f))
    val roll = if (zenOnImage.norm() < 1e-6) 0.0 else atan2(zenOnImage.dot(ri), zenOnImage.dot(u)) / DEG
    return Attitude(AltAz(alt, az), roll, ri, u, f)
  }

  /** Sensor attitude with the sync correction applied. */
  fun corrected(a: Attitude): AltAz =
    AltAz((a.axis.altDeg + syncAltDeg).coerceIn(-90.0, 90.0), wrap360(a.axis.azDeg + syncAzDeg))

  /** The user has centred [truth] in the picture. Learn the difference. */
  fun sync(a: Attitude, truth: AltAz) {
    syncAzDeg = wrap180(truth.azDeg - a.axis.azDeg)
    syncAltDeg = truth.altDeg - a.axis.altDeg
    synced = true
  }

  fun clearSync() { syncAzDeg = 0.0; syncAltDeg = 0.0; synced = false }

  /** How to get from where the camera points to a target. */
  class Guidance(
    /** Angle between the camera axis and the target, degrees. */
    val offDeg: Double,
    /** Move the phone this much left (negative) or right (positive) in azimuth, degrees. */
    val turnAzDeg: Double,
    /** Tilt the phone up (positive) or down (negative), degrees. */
    val tiltDeg: Double,
    /** Direction to the target on the picture, degrees clockwise from the image's up. */
    val imageArrowDeg: Double,
    /** Where the target falls on the RAW image (column, row), or null if outside it. */
    val pixel: Pair<Double, Double>?,
  )

  fun guide(a: Attitude, target: AltAz): Guidance {
    val now = corrected(a)
    // Undo the sync on the target, so the comparison is made in the sensors' own frame.
    val t = AltAz(target.altDeg - syncAltDeg, wrap360(target.azDeg - syncAzDeg)).toVec()
    val x = t.dot(a.right); val y = t.dot(a.up); val z = t.dot(a.forward)
    val off = a.forward.angleTo(t)
    val arrow = wrap360(atan2(x, y) / DEG)
    val pixel = if (z > 0) {
      val col = imageWidth / 2.0 + focalPx * x / z
      val row = imageHeight / 2.0 - focalPx * y / z
      if (col in 0.0..imageWidth.toDouble() && row in 0.0..imageHeight.toDouble()) col to row else null
    } else null
    return Guidance(off, wrap180(target.azDeg - now.azDeg), target.altDeg - now.altDeg, arrow, pixel)
  }

  /** Width and height of the picture in degrees. */
  fun fieldOfViewDeg(): Pair<Double, Double> =
    (2 * atan(imageWidth / 2.0 / focalPx) / DEG) to (2 * atan(imageHeight / 2.0 / focalPx) / DEG)

  companion object {
    /** Builds Android's rotation matrix from a rotation-vector reading (x, y, z[, w]), as SensorManager does. */
    fun matrixFromRotationVector(v: FloatArray): FloatArray {
      val q1 = v[0].toDouble(); val q2 = v[1].toDouble(); val q3 = v[2].toDouble()
      val q0 = if (v.size >= 4) v[3].toDouble() else kotlin.math.sqrt((1 - q1 * q1 - q2 * q2 - q3 * q3).coerceAtLeast(0.0))
      val sq1 = 2 * q1 * q1; val sq2 = 2 * q2 * q2; val sq3 = 2 * q3 * q3
      val q1q2 = 2 * q1 * q2; val q3q0 = 2 * q3 * q0; val q1q3 = 2 * q1 * q3
      val q2q0 = 2 * q2 * q0; val q2q3 = 2 * q2 * q3; val q1q0 = 2 * q1 * q0
      return floatArrayOf(
        (1 - sq2 - sq3).toFloat(), (q1q2 - q3q0).toFloat(), (q1q3 + q2q0).toFloat(),
        (q1q2 + q3q0).toFloat(), (1 - sq1 - sq3).toFloat(), (q2q3 - q1q0).toFloat(),
        (q1q3 - q2q0).toFloat(), (q2q3 + q1q0).toFloat(), (1 - sq1 - sq2).toFloat(),
      )
    }

    /** A rotation matrix for a phone whose camera points at [axis] with the given roll; for tests and the simulator-free checks. */
    fun matrixFor(axis: AltAz, imageRollDeg: Double, sensorOrientationDeg: Int = 90): FloatArray {
      val f = axis.toVec()
      val zen = Vec3(0.0, 0.0, 1.0)
      // Image up with no roll: towards the zenith (or north when looking straight up or down).
      var up0 = zen - f * zen.dot(f)
      if (up0.norm() < 1e-9) up0 = Vec3(0.0, 1.0, 0.0) - f * f.y
      up0 = up0.unit()
      val right0 = Vec3(f.y * up0.z - f.z * up0.y, f.z * up0.x - f.x * up0.z, f.x * up0.y - f.y * up0.x) // forward x up
      val c = cos(imageRollDeg * DEG); val s = sin(imageRollDeg * DEG)
      val up = up0 * c + right0 * -s
      val right = right0 * c + up0 * s
      val (devX, devY) = when (((sensorOrientationDeg % 360) + 360) % 360) {
        0 -> right to up
        90 -> up to (right * -1.0)
        180 -> (right * -1.0) to (up * -1.0)
        else -> (up * -1.0) to right
      }
      val devZ = f * -1.0
      return floatArrayOf(
        devX.x.toFloat(), devY.x.toFloat(), devZ.x.toFloat(),
        devX.y.toFloat(), devY.y.toFloat(), devZ.y.toFloat(),
        devX.z.toFloat(), devY.z.toFloat(), devZ.z.toFloat(),
      )
    }
  }
}
