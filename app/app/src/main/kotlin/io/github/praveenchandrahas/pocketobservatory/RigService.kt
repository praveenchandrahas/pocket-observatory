package io.github.praveenchandrahas.pocketobservatory

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import io.github.praveenchandrahas.pocketobservatory.camera.CameraController
import io.github.praveenchandrahas.pocketobservatory.camera.CaptureSettings
import io.github.praveenchandrahas.pocketobservatory.camera.Preview
import io.github.praveenchandrahas.pocketobservatory.camera.RawFrame
import io.github.praveenchandrahas.pocketobservatory.core.MountProtocol
import io.github.praveenchandrahas.pocketobservatory.mount.MountLink
import io.github.praveenchandrahas.pocketobservatory.net.Lan
import io.github.praveenchandrahas.pocketobservatory.net.LanAddress
import io.github.praveenchandrahas.pocketobservatory.net.LanName
import io.github.praveenchandrahas.pocketobservatory.sensors.SensorLogger
import io.github.praveenchandrahas.pocketobservatory.session.SessionRecorder
import io.github.praveenchandrahas.pocketobservatory.stack.Stacker
import io.github.praveenchandrahas.pocketobservatory.web.WebServer
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import org.json.JSONArray
import org.json.JSONObject

/**
 * The rig itself: holds the camera, the motion sensors, the session recorder and the
 * web server that the remote screen talks to. Runs as a foreground service so capture
 * carries on with the phone's screen dimmed or the app in the background.
 */
class RigService : Service() {
  companion object {
    const val PORT = 8080
    /** The main sensor on its own. The default back camera (ID 0) stops at 0.8 s exposures on the 12R. */
    const val DEFAULT_CAMERA = "2"
    @Volatile var instance: RigService? = null
  }

  private var camera: CameraController? = null
  private lateinit var sensors: SensorLogger
  private lateinit var recorder: SessionRecorder
  lateinit var sky: SkyState; private set
  lateinit var mount: MountLink; private set
  lateinit var stacker: Stacker; private set
  private var web: WebServer? = null
  private var lanName: LanName? = null
  private var wakeLock: PowerManager.WakeLock? = null
  private val render = Executors.newSingleThreadExecutor()
  private val rendering = AtomicBoolean(false)
  private val replayer = Executors.newSingleThreadExecutor()
  @Volatile private var replaying = false

  @Volatile var settings = CaptureSettings(); private set
  @Volatile var lastJpeg: ByteArray? = null; private set
  @Volatile private var lastFrame: JSONObject? = null
  @Volatile private var framesSeen = 0L
  private val log = ArrayDeque<String>()

  val filesRoot: File get() = File(getExternalFilesDir(null), "sessions")

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onCreate() {
    super.onCreate()
    val nm = getSystemService(NotificationManager::class.java)
    nm.createNotificationChannel(NotificationChannel("rig", "Rig running", NotificationManager.IMPORTANCE_LOW))
    val note = notification(Lan.addresses())
    if (Build.VERSION.SDK_INT >= 34) startForeground(1, note, ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA)
    else startForeground(1, note)

    wakeLock = getSystemService(PowerManager::class.java)
      .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "pocketobservatory:rig").apply { acquire() }
    sensors = SensorLogger(this).apply { start() }
    recorder = SessionRecorder(filesRoot.apply { mkdirs() })
    sky = SkyState(this, sensors)
    mount = MountLink(this, ::event)
    stacker = Stacker(
      onEvent = ::event,
      publish = { st, jpeg -> web?.broadcastPair(JSONObject().put("stack", st).toString(), jpeg) },
      // A different key from "stack", so the page doesn't wait for a picture after it.
      publishStatus = { st -> web?.broadcastText(JSONObject().put("stack_status", st).toString()) },
    )
    web = WebServer(PORT, this).apply { start(0, true) }
    lanName = LanName(this) { addrs ->
      nm.notify(1, notification(addrs))
      event("network: ${addrs.joinToString { "${it.iface} ${it.text}" }.ifEmpty { "no Wi-Fi or hotspot" }}")
    }.apply { start() }
    instance = this
    event("service started on port $PORT")
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int) = START_STICKY

  override fun onDestroy() {
    instance = null
    replaying = false
    web?.stop()
    lanName?.stop()
    mount.shutdown()
    stacker.shutdown()
    camera?.shutdown()
    sensors.shutdown()
    wakeLock?.release()
    super.onDestroy()
  }

  fun event(msg: String) {
    synchronized(log) { log.addLast("${System.currentTimeMillis()} $msg"); while (log.size > 60) log.removeFirst() }
    web?.broadcastText(JSONObject().put("event", msg).toString())
  }

  // ---- camera ----

  fun openCamera(id: String = DEFAULT_CAMERA): String {
    camera?.let { if (it.cameraId == id) { it.open(); return "ok" } else it.shutdown() }
    return try {
      camera = CameraController(this, id, ::onFrame, ::event).also { it.open() }
      "ok"
    } catch (e: Exception) {
      camera = null; event("camera $id unavailable: ${e.message}"); "error: ${e.message}"
    }
  }

  fun closeCamera() { camera?.shutdown(); camera = null }

  fun updateSettings(exposureMs: Double?, iso: Int?, focus: Float?) {
    val s = settings
    settings = CaptureSettings(
      exposureNs = exposureMs?.let { (it * 1e6).toLong() } ?: s.exposureNs,
      iso = iso ?: s.iso,
      focusDiopters = focus ?: s.focusDiopters,
    )
    camera?.let { if (it.repeating) it.start(settings) }
  }

  fun startStream() { camera?.start(settings) ?: event("start ignored: no camera open") }
  fun stopStream() { camera?.stop() }

  /** One frame. With [dng] it is also saved as a DNG file in the `snaps` folder. */
  fun snap(dng: Boolean): String? {
    val cam = camera ?: run { event("snap ignored: no camera open"); return null }
    val file = if (dng) File(File(filesRoot, "snaps").apply { mkdirs() }, "snap-${System.currentTimeMillis()}.dng") else null
    cam.snap(settings, file)
    return file?.name
  }

  // ---- recording and replay ----

  fun setRecording(on: Boolean): String? {
    if (on && !recorder.active) {
      val info = JSONObject()
        .put("device", "${Build.MANUFACTURER} ${Build.MODEL}")
        .put("android", Build.VERSION.RELEASE)
        .put("camera", camera?.cameraId)
        .put("elapsed_ns_at_start", SystemClock.elapsedRealtimeNanos())
      val dir = recorder.start(info)
      sensors.startRecording(File(dir, "sensors.csv"))
      event("recording to ${dir.name}")
    } else if (!on && recorder.active) {
      sensors.stopRecording(); recorder.stop()
      event("recording stopped: ${recorder.framesWritten} frames, ${recorder.framesDropped} dropped")
    }
    return recorder.dir?.name
  }

  /** Feeds a recorded session back through the same path live frames take. */
  fun replay(session: String, intervalMs: Long): Boolean {
    val dir = File(filesRoot, session)
    if (session.contains('/') || session.contains("..") || !dir.isDirectory) return false
    val frames = (dir.listFiles { f -> f.name.endsWith(".raw") } ?: emptyArray()).sortedBy { it.name }
    replaying = true
    replayer.execute {
      event("replaying ${frames.size} frames from $session")
      for ((i, raw) in frames.withIndex()) {
        if (!replaying) break
        try { onFrame(SessionRecorder.readFrame(raw, i + 1L)) } catch (e: Exception) { event("replay failed on ${raw.name}: ${e.message}") }
        Thread.sleep(intervalMs)
      }
      replaying = false
      event("replay finished")
    }
    return true
  }

  fun stopReplay() { replaying = false }

  // ---- frames ----

  private fun onFrame(f: RawFrame) {
    framesSeen++
    if (!f.meta.has("replayed_from")) recorder.write(f)
    // Before the preview's early return: the stack takes frames the preview skips, and drops its own.
    stacker.offer(f)
    // Rendering is skipped while the previous frame is still being drawn.
    if (!rendering.compareAndSet(false, true)) return
    render.execute {
      try {
        val t0 = SystemClock.elapsedRealtime()
        val (jpeg, stats) = Preview.render(f)
        lastJpeg = jpeg
        val info = JSONObject(f.meta.toString()).put("index", f.index)
          .put("stats", Preview.statsJson(stats)).put("render_ms", SystemClock.elapsedRealtime() - t0)
        lastFrame = info
        web?.broadcastPair(JSONObject().put("frame", info).toString(), jpeg)
      } catch (e: Throwable) {
        event("preview failed: $e")
      } finally {
        rendering.set(false)
      }
    }
  }

  // ---- status ----

  fun status(): JSONObject {
    val s = settings
    val o = JSONObject()
    o.put("camera", JSONObject()
      .put("id", camera?.cameraId)
      .put("state", camera?.state ?: "closed")
      .put("streaming", camera?.repeating ?: false)
      .put("raw_size", camera?.rawSize?.let { "${it.width}x${it.height}" }))
    o.put("settings", JSONObject().put("exposure_ms", s.exposureNs / 1e6).put("iso", s.iso).put("focus_diopters", s.focusDiopters.toDouble()))
    o.put("frames_seen", framesSeen)
    o.put("last_frame", lastFrame)
    o.put("recording", JSONObject().put("session", recorder.dir?.name).put("written", recorder.framesWritten).put("dropped", recorder.framesDropped)
      .put("stopped_low_storage", recorder.outOfSpace).put("free_gb", filesRoot.usableSpace / 1e9))
    o.put("replaying", replaying)
    o.put("sensors", sensors.snapshot())
    o.put("elapsed_ns", SystemClock.elapsedRealtimeNanos())
    o.put("wall_ms", System.currentTimeMillis())
    o.put("addresses", JSONArray(localAddresses()))
    o.put("lan_name", JSONObject().put("host", LanName.HOST).put("port", PORT)
      .put("answered", lanName?.answered ?: 0).put("error", lanName?.lastError ?: JSONObject.NULL))
    o.put("mount", mountStatus())
    o.put("stack", stacker.status())
    o.put("log", JSONArray(synchronized(log) { log.toList() }))
    return o
  }

  fun sessions(): JSONArray {
    val out = JSONArray()
    for (d in recorder.sessions()) {
      val files = d.listFiles() ?: emptyArray()
      out.put(JSONObject().put("name", d.name)
        .put("frames", files.count { it.name.endsWith(".raw") })
        .put("files", JSONArray(files.map { it.name }.sorted().take(500)))
        .put("bytes", files.sumOf { it.length() }))
    }
    return out
  }

  fun cameras(): JSONArray = CameraController.listCameras(this)

  // ---- mount ----

  fun mountStatus(): JSONObject {
    val o = JSONObject().put("state", mount.state).put("address", mount.deviceAddress)
    mount.status?.let { s ->
      o.put("pan_steps", s.pan).put("tilt_steps", s.tilt).put("pan_deg", s.panDeg).put("tilt_deg", s.tiltDeg)
        .put("pan_moving", s.panMoving).put("tilt_moving", s.tiltMoving).put("enabled", s.enabled)
        .put("pan_at_limit", s.panAtLimit).put("tilt_at_limit", s.tiltAtLimit)
        .put("fault", s.fault.text).put("supply_volts", s.supplyVolts).put("age_ms", System.currentTimeMillis() - mount.statusAtMs)
    }
    return o
  }

  /** Mount commands from the web page. Angles in degrees and degrees per second. */
  fun mountCommand(cmd: String, q: Map<String, String?>): String {
    fun d(k: String) = q[k]?.toDoubleOrNull()
    fun axis() = when (q["axis"]) { "pan", "0" -> MountProtocol.PAN; "tilt", "1" -> MountProtocol.TILT; else -> throw IllegalArgumentException("axis must be pan or tilt") }
    val bytes = when (cmd) {
      "connect" -> { mount.connect(); return "connecting" }
      "disconnect" -> { mount.disconnect(); return "disconnecting" }
      "move" -> MountProtocol.move(axis(), MountProtocol.degToSteps(d("deg") ?: return "deg missing"), ((d("speed_dps") ?: 5.0) * MountProtocol.STEPS_PER_DEG).toFloat())
      "rate" -> MountProtocol.rate(((d("pan_dps") ?: 0.0) * MountProtocol.STEPS_PER_DEG).toFloat(), ((d("tilt_dps") ?: 0.0) * MountProtocol.STEPS_PER_DEG).toFloat())
      "stop" -> MountProtocol.stop()
      "halt" -> MountProtocol.halt()
      "enable" -> MountProtocol.enable(q["on"] != "0")
      "zero" -> MountProtocol.setPosition(axis(), MountProtocol.degToSteps(d("deg") ?: 0.0))
      "limits" -> MountProtocol.setLimits(axis(), MountProtocol.degToSteps(d("min") ?: return "min missing"), MountProtocol.degToSteps(d("max") ?: return "max missing"))
      else -> return "unknown mount command"
    }
    if (mount.state != "connected") return "mount not connected"
    mount.send(bytes)
    return "sent"
  }

  /** The phone's addresses on Wi-Fi or its own hotspot; mobile data and tunnels are left out. */
  fun localAddresses(): List<String> = Lan.addresses().map { it.text }

  private fun notification(addrs: List<LanAddress>): Notification =
    Notification.Builder(this, "rig")
      .setContentTitle("Pocket Observatory")
      .setContentText(
        if (addrs.isEmpty()) "Rig running. Join Wi-Fi or turn on the hotspot to reach it."
        else "Open http://${LanName.HOST}:$PORT or http://${addrs.first().text}:$PORT"
      )
      .setSmallIcon(android.R.drawable.ic_menu_camera)
      .setOngoing(true)
      .setOnlyAlertOnce(true)
      .build()
}
