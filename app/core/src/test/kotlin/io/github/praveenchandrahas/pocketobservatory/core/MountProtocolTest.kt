package io.github.praveenchandrahas.pocketobservatory.core

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MountProtocolTest {
  private fun bytes(vararg v: Int) = ByteArray(v.size) { v[it].toByte() }

  @Test fun statusMatchesFirmwareTestVector() {
    // Same bytes as test_protocol_status_layout in firmware/test/test_motion/test_main.cpp.
    val s = MountProtocol.parseStatus(bytes(0x04, 0x03, 0x02, 0x01, 0xFE, 0xFF, 0xFF, 0xFF, 0x05, 0x03, 0x44, 0x2F, 0xD0, 0xC0, 0xB0, 0xA0))!!
    assertEquals(0x01020304, s.pan); assertEquals(-2, s.tilt)
    assertTrue(s.panMoving); assertTrue(s.enabled); assertTrue(!s.tiltMoving && !s.panAtLimit && !s.tiltAtLimit)
    assertEquals(MountProtocol.Fault.SILENCE, s.fault)
    assertEquals(12.1, s.supplyVolts, 1e-9); assertEquals(0xA0B0C0D0L, s.uptimeMs)
    assertNull(MountProtocol.parseStatus(ByteArray(15)))
  }

  @Test fun commandsMatchFirmwareLayout() {
    // Move: code, axis, target i32, speed f32 (the firmware test parses the same layout).
    val m = MountProtocol.move(1, -123456, 2500.5f)
    assertEquals(10, m.size); assertEquals(0x01.toByte(), m[0]); assertEquals(1.toByte(), m[1])
    assertArrayEquals(bytes(0xC0, 0x1D, 0xFE, 0xFF), m.copyOfRange(2, 6))   // -123456
    assertArrayEquals(bytes(0x00, 0x48, 0x1C, 0x45), m.copyOfRange(6, 10))  // 2500.5f
    assertEquals(9, MountProtocol.rate(9.5f, -3.25f).size)
    assertArrayEquals(bytes(0x03), MountProtocol.stop())
    assertArrayEquals(bytes(0x06, 0x01), MountProtocol.enable(true))
    assertEquals(10, MountProtocol.setLimits(0, -10, 10).size)
    assertEquals(6, MountProtocol.setPosition(0, 5).size)
  }

  @Test fun stepConversion() {
    assertEquals(819_200, MountProtocol.degToSteps(360.0))
    // One microstep is about 1.58 arcseconds.
    assertEquals(1.58, 3600 / MountProtocol.STEPS_PER_DEG, 0.01)
  }
}
