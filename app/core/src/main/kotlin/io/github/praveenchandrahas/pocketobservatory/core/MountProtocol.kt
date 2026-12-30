package io.github.praveenchandrahas.pocketobservatory.core

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID

/**
 * The phone's side of the Bluetooth LE messages to the mount. Must match
 * firmware/include/protocol.h byte for byte; the shared test vector in MountProtocolTest and in
 * firmware/test/test_motion checks both ends.
 */
object MountProtocol {
  val SERVICE: UUID = UUID.fromString("7a1c0001-5f0b-4c5e-9d6a-706f636b6574")
  val COMMAND: UUID = UUID.fromString("7a1c0002-5f0b-4c5e-9d6a-706f636b6574")
  val STATUS: UUID = UUID.fromString("7a1c0003-5f0b-4c5e-9d6a-706f636b6574")

  const val PAN = 0
  const val TILT = 1

  /** Microsteps for one full turn of an axis: 200 full steps x 256 microsteps x 16:1. Must match config.h. */
  const val STEPS_PER_REV = 819_200
  const val STEPS_PER_DEG = STEPS_PER_REV / 360.0

  /** The phone must say something at least this often while the mount moves, or it stops (firmware: 3 s). */
  const val KEEPALIVE_MS = 1000L

  private fun buf(n: Int) = ByteBuffer.allocate(n).order(ByteOrder.LITTLE_ENDIAN)

  fun move(axis: Int, target: Int, speed: Float): ByteArray { require(axis in 0..1); return buf(10).put(0x01).put(axis.toByte()).putInt(target).putFloat(speed).array() }
  fun rate(pan: Float, tilt: Float): ByteArray = buf(9).put(0x02).putFloat(pan).putFloat(tilt).array()
  fun stop(): ByteArray = byteArrayOf(0x03)
  fun setLimits(axis: Int, min: Int, max: Int): ByteArray { require(axis in 0..1 && min <= max); return buf(10).put(0x04).put(axis.toByte()).putInt(min).putInt(max).array() }
  fun setPosition(axis: Int, position: Int): ByteArray { require(axis in 0..1); return buf(6).put(0x05).put(axis.toByte()).putInt(position).array() }
  fun enable(on: Boolean): ByteArray = byteArrayOf(0x06, if (on) 1 else 0)
  fun ping(): ByteArray = byteArrayOf(0x07)
  fun halt(): ByteArray = byteArrayOf(0x08)

  enum class Fault(val code: Int, val text: String) {
    NONE(0, "none"), LOW_VOLTAGE(1, "motor supply low"), DRIVER(2, "motor driver not answering"),
    SILENCE(3, "stopped: phone went quiet"), BAD_COMMAND(4, "bad command"), UNKNOWN(-1, "unknown");
    companion object { fun of(code: Int) = values().firstOrNull { it.code == code } ?: UNKNOWN }
  }

  data class Status(
    val pan: Int, val tilt: Int,
    val panMoving: Boolean, val tiltMoving: Boolean, val enabled: Boolean, val panAtLimit: Boolean, val tiltAtLimit: Boolean,
    val fault: Fault, val supplyVolts: Double, val uptimeMs: Long,
  ) {
    val panDeg get() = pan / STEPS_PER_DEG
    val tiltDeg get() = tilt / STEPS_PER_DEG
  }

  fun parseStatus(b: ByteArray): Status? {
    if (b.size != 16) return null
    val bb = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN)
    val pan = bb.int; val tilt = bb.int
    val flags = bb.get().toInt() and 0xFF
    val fault = bb.get().toInt() and 0xFF
    val mv = bb.short.toInt() and 0xFFFF
    val up = bb.int.toLong() and 0xFFFFFFFFL
    return Status(pan, tilt, flags and 1 != 0, flags and 2 != 0, flags and 4 != 0, flags and 8 != 0, flags and 16 != 0, Fault.of(fault), mv / 1000.0, up)
  }

  fun degToSteps(deg: Double): Int = Math.round(deg * STEPS_PER_DEG).toInt()
}
