package io.github.praveenchandrahas.pocketobservatory.camera

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.DngCreator
import android.hardware.camera2.TotalCaptureResult
import android.hardware.camera2.params.OutputConfiguration
import android.hardware.camera2.params.SessionConfiguration
import android.media.Image
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.Size
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteOrder
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicLong
import org.json.JSONArray
import org.json.JSONObject

/** Manual exposure settings. Focus is in dioptres: 0 is the lens's idea of infinity. */
data class CaptureSettings(
  val exposureNs: Long = 1_000_000_000L,
  val iso: Int = 800,
  val focusDiopters: Float = 0f,
)

/** One RAW frame copied out of the camera: Bayer samples, row-major, no padding. */
class RawFrame(
  val index: Long,
  val width: Int,
  val height: Int,
  val data: ShortArray,
  val timestampNs: Long,
  val meta: JSONObject,
)

/**
 * Owns one Camera2 device and delivers RAW frames with fully manual settings.
 * Everything runs on its own thread; callbacks arrive on that thread.
 */
class CameraController(
  context: Context,
  val cameraId: String,
  private val onFrame: (RawFrame) -> Unit,
  private val onEvent: (String) -> Unit,
) {
  private val manager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
  val characteristics: CameraCharacteristics = manager.getCameraCharacteristics(cameraId)
  val rawSize: Size

  private val thread = HandlerThread("camera-$cameraId").apply { start() }
  private val handler = Handler(thread.looper)
  private val executor = Executor { handler.post(it) }
  private val reader: ImageReader
  private var device: CameraDevice? = null
  private var session: CameraCaptureSession? = null
  private val frameCounter = AtomicLong(0)

  // An image and its capture result arrive separately; pair them by sensor timestamp.
  private val images = HashMap<Long, Image>()
  private val results = HashMap<Long, TotalCaptureResult>()
  private val requestWallMs = HashMap<Long, Long>()
  private var pendingDng: File? = null

  @Volatile var state: String = "closed"
    private set
  @Volatile var repeating = false
    private set

  init {
    val map = characteristics.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
    val sizes = map?.getOutputSizes(ImageFormat.RAW_SENSOR)
    require(!sizes.isNullOrEmpty()) { "camera $cameraId offers no RAW output" }
    rawSize = sizes.maxByOrNull { it.width.toLong() * it.height }!!
    reader = ImageReader.newInstance(rawSize.width, rawSize.height, ImageFormat.RAW_SENSOR, 3)
    reader.setOnImageAvailableListener({ r ->
      val image = try { r.acquireNextImage() } catch (e: IllegalStateException) {
        onEvent("frame dropped: reader full"); null
      }
      if (image != null) { images[image.timestamp] = image; pair(image.timestamp) }
    }, handler)
  }

  @SuppressLint("MissingPermission")
  fun open() = handler.post {
    if (device != null || state == "opening") return@post
    state = "opening"
    try {
      manager.openCamera(cameraId, executor, object : CameraDevice.StateCallback() {
        override fun onOpened(camera: CameraDevice) { device = camera; createSession(camera) }
        override fun onDisconnected(camera: CameraDevice) { fail("disconnected"); camera.close() }
        override fun onError(camera: CameraDevice, error: Int) { fail("device error $error"); camera.close() }
      })
    } catch (e: Exception) { fail("open failed: ${e.message}") }
  }

  private fun createSession(camera: CameraDevice) {
    val config = SessionConfiguration(
      SessionConfiguration.SESSION_REGULAR,
      listOf(OutputConfiguration(reader.surface)),
      executor,
      object : CameraCaptureSession.StateCallback() {
        override fun onConfigured(s: CameraCaptureSession) { session = s; state = "ready"; onEvent("camera $cameraId ready") }
        override fun onConfigureFailed(s: CameraCaptureSession) { fail("session configuration failed") }
      },
    )
    try { camera.createCaptureSession(config) } catch (e: Exception) { fail("session failed: ${e.message}") }
  }

  private fun fail(why: String) {
    state = "error: $why"; repeating = false; session = null; device = null
    onEvent("camera $cameraId $why")
  }

  private fun buildRequest(s: CaptureSettings): CaptureRequest {
    val b = device!!.createCaptureRequest(CameraDevice.TEMPLATE_MANUAL)
    b.addTarget(reader.surface)
    b.set(CaptureRequest.CONTROL_MODE, CameraMetadata.CONTROL_MODE_OFF)
    b.set(CaptureRequest.CONTROL_AE_MODE, CameraMetadata.CONTROL_AE_MODE_OFF)
    b.set(CaptureRequest.CONTROL_AF_MODE, CameraMetadata.CONTROL_AF_MODE_OFF)
    b.set(CaptureRequest.CONTROL_AWB_MODE, CameraMetadata.CONTROL_AWB_MODE_OFF)
    b.set(CaptureRequest.SENSOR_EXPOSURE_TIME, s.exposureNs)
    b.set(CaptureRequest.SENSOR_FRAME_DURATION, s.exposureNs)
    b.set(CaptureRequest.SENSOR_SENSITIVITY, s.iso)
    b.set(CaptureRequest.LENS_FOCUS_DISTANCE, s.focusDiopters)
    b.set(CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE, CameraMetadata.LENS_OPTICAL_STABILIZATION_MODE_OFF)
    b.set(CaptureRequest.NOISE_REDUCTION_MODE, CameraMetadata.NOISE_REDUCTION_MODE_OFF)
    b.set(CaptureRequest.EDGE_MODE, CameraMetadata.EDGE_MODE_OFF)
    b.set(CaptureRequest.HOT_PIXEL_MODE, CameraMetadata.HOT_PIXEL_MODE_OFF)
    b.set(CaptureRequest.STATISTICS_LENS_SHADING_MAP_MODE, CameraMetadata.STATISTICS_LENS_SHADING_MAP_MODE_OFF)
    return b.build()
  }

  private val captureCallback = object : CameraCaptureSession.CaptureCallback() {
    override fun onCaptureStarted(s: CameraCaptureSession, request: CaptureRequest, timestamp: Long, frameNumber: Long) {
      requestWallMs[timestamp] = System.currentTimeMillis()
    }
    override fun onCaptureCompleted(s: CameraCaptureSession, request: CaptureRequest, result: TotalCaptureResult) {
      val ts = result.get(CaptureResult.SENSOR_TIMESTAMP) ?: return
      results[ts] = result
      pair(ts)
    }
    override fun onCaptureFailed(s: CameraCaptureSession, request: CaptureRequest, failure: android.hardware.camera2.CaptureFailure) {
      onEvent("capture failed, reason ${failure.reason}")
    }
  }

  /** Take one frame. If [dng] is given, the frame is also written there as a DNG file. */
  fun snap(s: CaptureSettings, dng: File? = null) = handler.post {
    val sess = session ?: return@post onEvent("snap ignored: camera not ready")
    pendingDng = dng
    try { sess.capture(buildRequest(s), captureCallback, handler) } catch (e: Exception) { onEvent("snap failed: ${e.message}") }
  }

  /** Stream frames back to back with these settings until [stop]. Call again to change settings. */
  fun start(s: CaptureSettings) = handler.post {
    val sess = session ?: return@post onEvent("start ignored: camera not ready")
    try { sess.setRepeatingRequest(buildRequest(s), captureCallback, handler); repeating = true }
    catch (e: Exception) { onEvent("start failed: ${e.message}") }
  }

  fun stop() = handler.post {
    try { session?.stopRepeating() } catch (_: Exception) {}
    repeating = false
  }

  fun close() = handler.post {
    repeating = false
    try { session?.close() } catch (_: Exception) {}
    try { device?.close() } catch (_: Exception) {}
    session = null; device = null; state = "closed"
    images.values.forEach { it.close() }; images.clear(); results.clear()
  }

  fun shutdown() { close(); handler.post { reader.close() }; thread.quitSafely() }

  private fun pair(ts: Long) {
    val image = images[ts] ?: return
    val result = results[ts] ?: return
    images.remove(ts); results.remove(ts)
    val wall = requestWallMs.remove(ts)
    try {
      val w = image.width; val h = image.height
      val plane = image.planes[0]
      val shorts = plane.buffer.order(ByteOrder.nativeOrder()).asShortBuffer()
      val data = ShortArray(w * h)
      val strideShorts = plane.rowStride / 2
      if (strideShorts == w) shorts.get(data, 0, minOf(data.size, shorts.remaining()))
      else for (y in 0 until h) { shorts.position(y * strideShorts); shorts.get(data, y * w, w) }

      val meta = describe(result)
      meta.put("camera", cameraId).put("width", w).put("height", h)
      if (wall != null) meta.put("exposure_start_wall_ms", wall)
      meta.put("delivered_elapsed_ns", SystemClock.elapsedRealtimeNanos())

      pendingDng?.let { file ->
        pendingDng = null
        try {
          DngCreator(characteristics, result).use { dng -> FileOutputStream(file).use { dng.writeImage(it, image) } }
          meta.put("dng", file.name)
        } catch (e: Exception) { onEvent("DNG write failed: ${e.message}") }
      }
      onFrame(RawFrame(frameCounter.incrementAndGet(), w, h, data, ts, meta))
    } catch (e: Throwable) {
      onEvent("frame handling failed: $e")
    } finally {
      image.close()
    }
    // Forget anything that never found its partner.
    if (images.size > 4) { val old = images.keys.min(); images.remove(old)?.close() }
    if (results.size > 8) results.remove(results.keys.min())
    if (requestWallMs.size > 16) requestWallMs.remove(requestWallMs.keys.min())
  }

  /** JSON cannot hold NaN or infinity; some phones report them. */
  private fun fin(v: Float?): Double? = v?.toDouble()?.takeIf { it.isFinite() }

  private fun describe(r: TotalCaptureResult): JSONObject {
    val o = JSONObject()
    o.put("sensor_timestamp_ns", r.get(CaptureResult.SENSOR_TIMESTAMP))
    o.put("exposure_ns", r.get(CaptureResult.SENSOR_EXPOSURE_TIME))
    o.put("frame_duration_ns", r.get(CaptureResult.SENSOR_FRAME_DURATION))
    o.put("iso", r.get(CaptureResult.SENSOR_SENSITIVITY))
    o.put("focus_diopters", fin(r.get(CaptureResult.LENS_FOCUS_DISTANCE)))
    o.put("lens_state", r.get(CaptureResult.LENS_STATE))
    o.put("focal_length_mm", fin(r.get(CaptureResult.LENS_FOCAL_LENGTH)))
    o.put("aperture", fin(r.get(CaptureResult.LENS_APERTURE)))
    o.put("rolling_shutter_skew_ns", r.get(CaptureResult.SENSOR_ROLLING_SHUTTER_SKEW))
    o.put("white_level", r.get(CaptureResult.SENSOR_DYNAMIC_WHITE_LEVEL)
      ?: characteristics.get(CameraCharacteristics.SENSOR_INFO_WHITE_LEVEL))
    val black = r.get(CaptureResult.SENSOR_DYNAMIC_BLACK_LEVEL)
    if (black != null) o.put("black_level", JSONArray(black.map { fin(it) ?: 64.0 }))
    else characteristics.get(CameraCharacteristics.SENSOR_BLACK_LEVEL_PATTERN)?.let { p ->
      o.put("black_level", JSONArray((0 until 4).map { p.getOffsetForIndex(it % 2, it / 2).toDouble() }))
    }
    r.get(CaptureResult.COLOR_CORRECTION_GAINS)?.let { g ->
      o.put("wb_gains", JSONArray(listOf(g.red, g.greenEven, g.greenOdd, g.blue).map { fin(it) ?: 1.0 }))
    }
    r.get(CaptureResult.SENSOR_NEUTRAL_COLOR_POINT)?.let { n ->
      o.put("neutral_point", JSONArray(n.map { fin(it.toFloat()) ?: 1.0 }))
    }
    o.put("cfa", characteristics.get(CameraCharacteristics.SENSOR_INFO_COLOR_FILTER_ARRANGEMENT))
    return o
  }

  companion object {
    /** A short description of every camera an ordinary app can see, for the status page. */
    fun listCameras(context: Context): JSONArray {
      val m = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
      val out = JSONArray()
      for (id in m.cameraIdList) {
        val c = m.getCameraCharacteristics(id)
        val o = JSONObject().put("id", id)
        o.put("facing", when (c.get(CameraCharacteristics.LENS_FACING)) {
          CameraMetadata.LENS_FACING_BACK -> "back"; CameraMetadata.LENS_FACING_FRONT -> "front"; else -> "external"
        })
        c.get(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)?.let {
          o.put("exposure_min_ns", it.lower).put("exposure_max_ns", it.upper)
        }
        c.get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)?.let { o.put("iso_min", it.lower).put("iso_max", it.upper) }
        c.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.firstOrNull()?.let { o.put("focal_length_mm", it.toDouble()) }
        val raw = c.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)?.getOutputSizes(ImageFormat.RAW_SENSOR)
        o.put("raw_sizes", JSONArray((raw ?: emptyArray()).map { "${it.width}x${it.height}" }))
        o.put("physical_ids", JSONArray(c.physicalCameraIds.toList()))
        out.put(o)
      }
      return out
    }
  }
}
