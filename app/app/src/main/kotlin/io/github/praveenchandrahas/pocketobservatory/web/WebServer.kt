package io.github.praveenchandrahas.pocketobservatory.web

import fi.iki.elonen.NanoHTTPD
import fi.iki.elonen.NanoWSD
import io.github.praveenchandrahas.pocketobservatory.RigService
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.util.concurrent.CopyOnWriteArraySet
import org.json.JSONObject

/**
 * The remote screen's door into the rig: a web page, a small JSON API under /api, file
 * downloads under /files, and a WebSocket at /ws that pushes each new picture.
 *
 * There is no login. Anyone on the same network can see the pictures and change the
 * settings, so run it only on a network you trust.
 */
class WebServer(port: Int, private val rig: RigService) : NanoWSD(port) {
  private val sockets = CopyOnWriteArraySet<Client>()

  inner class Client(handshake: IHTTPSession) : WebSocket(handshake) {
    override fun onOpen() { sockets.add(this) }
    override fun onClose(code: WebSocketFrame.CloseCode?, reason: String?, initiatedByRemote: Boolean) { sockets.remove(this) }
    override fun onMessage(message: WebSocketFrame) {}
    override fun onPong(pong: WebSocketFrame) {}
    override fun onException(exception: IOException) { sockets.remove(this) }
  }

  override fun openWebSocket(handshake: IHTTPSession): WebSocket = Client(handshake)

  // Each picture goes out as a JSON message followed by the JPEG, and the page pairs them up, so
  // nothing may be sent between the two: every send holds this lock.
  private val sendLock = Any()

  fun broadcastText(text: String) = synchronized(sendLock) {
    for (s in sockets) try { s.send(text) } catch (e: IOException) { sockets.remove(s) }
  }

  /** A JSON message and the JPEG it describes, back to back. */
  fun broadcastPair(text: String, bytes: ByteArray) = synchronized(sendLock) {
    for (s in sockets) try { s.send(text); s.send(bytes) } catch (e: IOException) { sockets.remove(s) }
  }

  override fun serveHttp(session: IHTTPSession): Response {
    val uri = session.uri
    val q = session.parameters.mapValues { it.value.firstOrNull() }
    return try {
      when {
        uri == "/" || uri == "/index.html" ->
          newChunkedResponse(Response.Status.OK, "text/html; charset=utf-8", rig.assets.open("index.html"))
        uri == "/api/status" -> json(rig.status())
        uri == "/api/cameras" -> json(JSONObject().put("cameras", rig.cameras()))
        uri == "/api/open" -> json(JSONObject().put("result", rig.openCamera(q["camera"] ?: RigService.DEFAULT_CAMERA)))
        uri == "/api/close" -> { rig.closeCamera(); ok() }
        uri == "/api/settings" -> {
          rig.updateSettings(q["exposure_ms"]?.toDoubleOrNull(), q["iso"]?.toIntOrNull(), q["focus"]?.toFloatOrNull())
          json(rig.status().getJSONObject("settings"))
        }
        uri == "/api/start" -> { rig.startStream(); ok() }
        uri == "/api/stop" -> { rig.stopStream(); ok() }
        uri == "/api/snap" -> json(JSONObject().put("dng", rig.snap(q["dng"] == "1")))
        uri == "/api/record" -> json(JSONObject().put("session", rig.setRecording(q["on"] != "0")))
        uri == "/api/sessions" -> json(JSONObject().put("sessions", rig.sessions()))
        uri == "/api/replay" ->
          if (q["stop"] == "1") { rig.stopReplay(); ok() }
          else json(JSONObject().put("started", rig.replay(q["session"] ?: "", q["interval_ms"]?.toLongOrNull() ?: 1000)))
        uri == "/api/frame.jpg" -> rig.lastJpeg?.let {
          newFixedLengthResponse(Response.Status.OK, "image/jpeg", it.inputStream(), it.size.toLong())
        } ?: error(Response.Status.NOT_FOUND, "no frame yet")
        uri == "/api/stack" -> {
          q["on"]?.let { rig.stacker.setEnabled(it != "0") }
          json(rig.stacker.status())
        }
        uri == "/api/stack/reset" -> { rig.stacker.reset(); ok() }
        uri == "/api/stack/status" -> json(rig.stacker.status())
        uri == "/api/stack.jpg" -> (if (q["full"] == "1") rig.stacker.fullJpeg() else rig.stacker.lastJpeg)?.let {
          newFixedLengthResponse(Response.Status.OK, "image/jpeg", it.inputStream(), it.size.toLong()).apply { addHeader("Cache-Control", "no-store") }
        } ?: error(Response.Status.NOT_FOUND, "no stack yet")
        uri == "/api/pointing" -> json(rig.sky.pointingJson())
        uri == "/api/tonight" -> json(rig.sky.tonightJson(q["optic"], q["min_alt"]?.toDoubleOrNull() ?: 20.0, q["dark"] == "1", q["limit"]?.toIntOrNull() ?: 40))
        uri == "/api/target" -> json(JSONObject().put("result", rig.sky.setTarget(if (q["clear"] == "1") null else q["id"])))
        uri == "/api/sync" -> json(JSONObject().put("result", if (q["clear"] == "1") { rig.sky.clearSync(); "cleared" } else rig.sky.sync(q["id"] ?: "")))
        uri == "/api/optic" -> json(JSONObject().put("ok", rig.sky.setOptic(q["id"] ?: "")))
        uri == "/api/site" -> {
          val lat = q["lat"]?.toDoubleOrNull(); val lon = q["lon"]?.toDoubleOrNull()
          if (lat != null && lon != null) rig.sky.setSite(lat, lon, q["height"]?.toDoubleOrNull() ?: 0.0)
          json(rig.sky.pointingJson().getJSONObject("site"))
        }
        uri == "/api/mount/status" -> json(rig.mountStatus())
        uri.startsWith("/api/mount/") -> json(JSONObject().put("result", rig.mountCommand(uri.removePrefix("/api/mount/"), q)))
        uri.startsWith("/files/") -> file(uri.removePrefix("/files/"))
        else -> error(Response.Status.NOT_FOUND, "not found")
      }
    } catch (e: Exception) {
      error(Response.Status.INTERNAL_ERROR, e.toString())
    }
  }

  private fun file(relative: String): Response {
    val root = rig.filesRoot.canonicalFile
    val f = File(root, relative).canonicalFile
    if (!f.path.startsWith(root.path + File.separator) || !f.isFile) return error(Response.Status.NOT_FOUND, "not found")
    val mime = when (f.extension) { "json" -> "application/json"; "csv" -> "text/csv"; "dng" -> "image/x-adobe-dng"; else -> "application/octet-stream" }
    return newFixedLengthResponse(Response.Status.OK, mime, FileInputStream(f), f.length())
  }

  private fun json(o: JSONObject): Response =
    newFixedLengthResponse(Response.Status.OK, "application/json", o.toString()).apply { addHeader("Cache-Control", "no-store") }

  private fun ok() = json(JSONObject().put("ok", true))

  private fun error(status: Response.Status, msg: String): Response =
    newFixedLengthResponse(status, "application/json", JSONObject().put("error", msg).toString())
}
