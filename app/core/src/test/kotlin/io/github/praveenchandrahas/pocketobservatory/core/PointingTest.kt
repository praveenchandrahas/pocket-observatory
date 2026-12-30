package io.github.praveenchandrahas.pocketobservatory.core

import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PointingTest {
  private fun close(a: Double, b: Double, tol: Double = 1e-4) = assertTrue("$a vs $b", abs(a - b) < tol)

  @Test fun phoneFlatFaceUpLooksStraightDown() {
    // Lying flat on a table, screen up: device z is world up, so the back camera looks at the floor.
    val r = floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f)
    close(Pointing().attitude(r).axis.altDeg, -90.0)
  }

  @Test fun phoneFlatFaceDownLooksStraightUp() {
    val r = floatArrayOf(1f, 0f, 0f, 0f, -1f, 0f, 0f, 0f, -1f)
    close(Pointing().attitude(r).axis.altDeg, 90.0)
  }

  @Test fun phoneUprightFacingNorth() {
    // Upright in portrait, screen towards the user, user facing north: camera looks north at the horizon.
    // device x = east, device y = up, device z = south.
    val r = floatArrayOf(1f, 0f, 0f, 0f, 0f, -1f, 0f, 1f, 0f)
    val a = Pointing().attitude(r)
    close(a.axis.altDeg, 0.0); close(a.axis.azDeg, 0.0)
    // Image up is the phone's right edge (east), so the zenith is 90 degrees anticlockwise from image up.
    close(a.imageRollDeg, -90.0)
  }

  @Test fun declinationShiftsAzimuth() {
    val r = floatArrayOf(1f, 0f, 0f, 0f, 0f, -1f, 0f, 1f, 0f)
    close(Pointing(declinationDeg = -1.5).attitude(r).axis.azDeg, 358.5)
  }

  @Test fun matrixRoundTrips() {
    val p = Pointing()
    for (alt in listOf(-5.0, 10.0, 45.0, 80.0)) for (az in listOf(0.0, 91.0, 200.0, 359.0)) for (roll in listOf(-120.0, 0.0, 33.0)) {
      val a = p.attitude(Pointing.matrixFor(AltAz(alt, az), roll))
      close(a.axis.altDeg, alt, 1e-3); close(wrap180(a.axis.azDeg - az), 0.0, 1e-3); close(wrap180(a.imageRollDeg - roll), 0.0, 1e-3)
    }
  }

  @Test fun rotationVectorMatchesMatrix() {
    // Identity rotation.
    val m = Pointing.matrixFromRotationVector(floatArrayOf(0f, 0f, 0f, 1f))
    for (i in 0 until 9) close(m[i].toDouble(), if (i % 4 == 0) 1.0 else 0.0)
  }

  @Test fun guidanceArrowsAndPixels() {
    val p = Pointing()
    val a = p.attitude(Pointing.matrixFor(AltAz(30.0, 100.0), 0.0))
    // Target 2 degrees higher: straight up on the picture, above the centre.
    val g = p.guide(a, AltAz(32.0, 100.0))
    close(g.offDeg, 2.0, 1e-3); close(g.tiltDeg, 2.0); close(g.turnAzDeg, 0.0)
    close(wrap180(g.imageArrowDeg), 0.0, 1e-3)
    assertNotNull(g.pixel); close(g.pixel!!.first, 2048.0, 0.5); assertTrue(g.pixel!!.second < 1536)
    // Target to the right (higher azimuth): arrow points right on the picture.
    val g2 = p.guide(a, AltAz(30.0, 103.0))
    assertTrue(g2.imageArrowDeg in 80.0..100.0); assertTrue(g2.turnAzDeg > 0)
    // Target behind: no pixel.
    assertNull(p.guide(a, AltAz(-30.0, 280.0)).pixel)
  }

  @Test fun syncCorrectsCompass() {
    val p = Pointing()
    // The compass reads 10 degrees too high.
    val a = p.attitude(Pointing.matrixFor(AltAz(40.0, 130.0), 15.0))
    val truth = AltAz(40.2, 120.0)
    p.sync(a, truth)
    val c = p.corrected(a)
    close(c.altDeg, 40.2); close(c.azDeg, 120.0)
    // After the sync, guiding to the synced object says "you are there".
    assertTrue(p.guide(a, truth).offDeg < 1e-6)
    assertEquals(true, p.synced)
  }

  @Test fun fieldOfViewOf12R() {
    val (w, h) = Pointing().fieldOfViewDeg()
    close(w, 72.5, 0.2); close(h, 57.6, 0.2)
  }
}
