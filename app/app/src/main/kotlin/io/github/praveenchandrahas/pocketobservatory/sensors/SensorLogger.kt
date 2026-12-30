package io.github.praveenchandrahas.pocketobservatory.sensors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.HandlerThread
import java.io.BufferedWriter
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import org.json.JSONArray
import org.json.JSONObject

/**
 * Listens to the motion sensors used for pointing. Keeps the latest reading of each for
 * the status page and, while a session is recording, appends every reading to a CSV file.
 * Timestamps are nanoseconds on the same clock as the camera's frame timestamps.
 */
class SensorLogger(context: Context) : SensorEventListener {
  private val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
  private val thread = HandlerThread("sensors").apply { start() }
  private val handler = Handler(thread.looper)
  private val latest = ConcurrentHashMap<String, Pair<Long, FloatArray>>()
  private var writer: BufferedWriter? = null

  private val wanted = linkedMapOf(
    Sensor.TYPE_ACCELEROMETER to "accel",
    Sensor.TYPE_GYROSCOPE to "gyro",
    Sensor.TYPE_MAGNETIC_FIELD to "mag",
    Sensor.TYPE_MAGNETIC_FIELD_UNCALIBRATED to "mag_raw",
    Sensor.TYPE_GRAVITY to "gravity",
    Sensor.TYPE_ROTATION_VECTOR to "rotation",
    Sensor.TYPE_GAME_ROTATION_VECTOR to "game_rotation",
  )

  fun start() {
    for ((type, _) in wanted) {
      val s = manager.getDefaultSensor(type) ?: continue
      manager.registerListener(this, s, SensorManager.SENSOR_DELAY_GAME, handler)
    }
  }

  fun stop() { manager.unregisterListener(this); stopRecording() }

  fun shutdown() { stop(); thread.quitSafely() }

  fun startRecording(file: File) = handler.post {
    writer?.close()
    writer = file.bufferedWriter().also { it.write("timestamp_ns,sensor,v0,v1,v2,v3,v4\n") }
  }

  fun stopRecording() = handler.post { writer?.close(); writer = null }

  override fun onSensorChanged(e: SensorEvent) {
    val name = wanted[e.sensor.type] ?: return
    latest[name] = e.timestamp to e.values.clone()
    val w = writer ?: return
    val sb = StringBuilder(96).append(e.timestamp).append(',').append(name)
    for (v in e.values) sb.append(',').append(v)
    w.write(sb.append('\n').toString())
  }

  override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {}

  /** Latest reading of one sensor by its short name ("rotation", "gravity", ...), and its timestamp. */
  fun latest(name: String): Pair<Long, FloatArray>? = latest[name]

  fun snapshot(): JSONObject {
    val o = JSONObject()
    for ((name, reading) in latest) {
      o.put(name, JSONObject().put("t_ns", reading.first).put("v", JSONArray(reading.second.map { it.toDouble() })))
    }
    return o
  }
}
