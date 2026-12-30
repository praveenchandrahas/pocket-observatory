package io.github.praveenchandrahas.pocketobservatory.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TonightTest {
  private val hyderabad = Site(17.385, 78.4867, 540.0)
  // 2026-12-30 20:30 IST = 15:00 UTC.
  private val evening = SkyTime(1798642800000L)

  @Test fun catalogueLoads() {
    assertEquals(151, Target.catalogue.size)
    assertEquals(110, Target.catalogue.count { it.id.matches(Regex("M\\d+")) })
    assertNotNull(Target.find("m42")); assertNotNull(Target.find("Pleiades")); assertNotNull(Target.find("Jupiter"))
    assertEquals(null, Target.find("Sun"))
  }

  @Test fun winterEveningInHyderabad() {
    val plan = Tonight.plan(evening, hyderabad, Optic.MONOCULAR)
    val ids = plan.map { it.target.id }
    // Orion, Taurus and Andromeda objects are up on a December evening.
    for (id in listOf("M42", "M45", "M31")) assertTrue("$id missing from $ids", id in ids)
    // Far-southern objects never get above 20 degrees from 17 N.
    assertFalse("IC2391" in ids)
    assertFalse(ids.contains("Sun"))
    // The list is ranked.
    assertTrue(plan.zipWithNext().all { (a, b) -> a.score >= b.score })
  }

  @Test fun darknessTimes() {
    val d = Tonight.darkness(evening, hyderabad)
    assertEquals("dark", d.state)
    // Astronomical twilight ends around 19:10 IST and starts around 05:25 IST at this time of year.
    assertNotNull(d.darkEndMs)
    val endIstHour = ((d.darkEndMs!! / 3_600_000.0 + 5.5) % 24)
    assertTrue("dark ends at $endIstHour h IST", endIstHour in 5.0..6.0)
  }

  @Test fun sunKeepOut() {
    val noon = SkyTime(1798612200000L) // 12:00 IST
    val sun = Bodies.altAz(Bodies.Body.Sun, noon, hyderabad)
    assertTrue(Tonight.forbidden(sun, noon, hyderabad))
    assertTrue(Tonight.forbidden(AltAz(sun.altDeg + 10, sun.azDeg), noon, hyderabad))
    assertFalse(Tonight.forbidden(AltAz(sun.altDeg - 40, sun.azDeg), noon, hyderabad))
  }
}
