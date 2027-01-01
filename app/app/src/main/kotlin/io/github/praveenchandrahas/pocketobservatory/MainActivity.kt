package io.github.praveenchandrahas.pocketobservatory

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import io.github.praveenchandrahas.pocketobservatory.net.Lan
import io.github.praveenchandrahas.pocketobservatory.net.LanName
import kotlinx.coroutines.delay

/**
 * The phone's own screen shows almost nothing: where to point a browser, and what the rig
 * is doing, in dim red so it does not spoil night vision. Everything else is on the web page.
 * A tap lights the screen and shows a QR code of the address for a minute, for the iPad's
 * camera; a second tap, or the minute running out, dims it again.
 */
class MainActivity : ComponentActivity() {
  private val askPermissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { startRig() }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    window.attributes = window.attributes.apply { screenBrightness = 0.02f }

    val wanted = buildList {
      add(Manifest.permission.CAMERA)
      add(Manifest.permission.BLUETOOTH_SCAN)
      add(Manifest.permission.BLUETOOTH_CONNECT)
      if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
    }
    if (wanted.all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }) startRig()
    else askPermissions.launch(wanted.toTypedArray())

    setContent {
      var lines by remember { mutableStateOf(listOf("Starting…")) }
      var bright by remember { mutableStateOf(false) }
      var brightSince by remember { mutableStateOf(0L) }
      var url by remember { mutableStateOf<String?>(null) }
      var batteryOk by remember { mutableStateOf(true) }
      LaunchedEffect(Unit) {
        while (true) {
          lines = describe()
          url = Lan.addresses().firstOrNull()?.let { "http://${it.text}:${RigService.PORT}" }
          batteryOk = getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)
          if (bright && System.currentTimeMillis() - brightSince > 60_000) bright = false
          delay(1000)
        }
      }
      LaunchedEffect(bright) {
        window.attributes = window.attributes.apply { screenBrightness = if (bright) 0.8f else 0.02f }
      }
      val red = if (bright) Color(0xFFFF4040) else Color(0xFF800000)
      Column(
        modifier = Modifier.fillMaxSize().background(Color.Black)
          .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
            bright = !bright; brightSince = System.currentTimeMillis()
          }
          .padding(24.dp),
        verticalArrangement = Arrangement.Center,
      ) {
        Text("Pocket Observatory", color = Color(0xFFB00000), fontSize = 22.sp)
        Text("Open in a browser on the same Wi-Fi or hotspot:", color = red, fontSize = 15.sp, modifier = Modifier.padding(top = 12.dp))
        Text("http://${LanName.HOST}:${RigService.PORT}", color = red, fontSize = 20.sp, modifier = Modifier.padding(top = 4.dp))
        Text(url ?: "No Wi-Fi or hotspot yet", color = red, fontSize = 20.sp, modifier = Modifier.padding(top = 4.dp))
        val u = url
        if (bright && u != null) {
          val qr = remember(u) { qrBitmap(u) }
          Image(qr.asImageBitmap(), contentDescription = u, filterQuality = FilterQuality.None,
            modifier = Modifier.padding(top = 12.dp).size(220.dp))
        } else {
          Text("Tap the screen for a QR code", color = red, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
        }
        if (!batteryOk) {
          Text("Tap here to let the rig keep running with the screen off", color = Color(0xFFFF6000), fontSize = 15.sp,
            modifier = Modifier.padding(top = 12.dp).clickable {
              startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
            })
        }
        Text("Page stops answering with the screen off? Tap here, then Battery → Allow background activity.",
          color = red, fontSize = 13.sp,
          modifier = Modifier.padding(top = 8.dp).clickable {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
          })
        for (l in lines) Text(l, color = red, fontSize = 15.sp, modifier = Modifier.padding(top = 8.dp))
      }
    }
  }

  private fun startRig() {
    if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) return
    startForegroundService(Intent(this, RigService::class.java))
  }

  private fun describe(): List<String> {
    val rig = RigService.instance
      ?: return listOf(
        if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) "Rig not running"
        else "Camera permission is needed"
      )
    val s = rig.status()
    val cam = s.getJSONObject("camera")
    val set = s.getJSONObject("settings")
    val rec = s.getJSONObject("recording")
    val lan = s.getJSONObject("lan_name")
    return listOfNotNull(
      if (lan.isNull("error")) null else "Name lookup off: ${lan.getString("error")}",
      "Camera ${cam.opt("id") ?: "-"}: ${cam.getString("state")}${if (cam.getBoolean("streaming")) ", streaming" else ""}",
      "${set.getDouble("exposure_ms") / 1000} s, ISO ${set.getInt("iso")}",
      "Frames: ${s.getLong("frames_seen")}",
      if (rec.isNull("session")) "Not recording" else "Recording ${rec.getString("session")}: ${rec.getInt("written")} frames",
    )
  }

  /** Black-on-white QR code with a four-module quiet zone, one pixel per module (scaled up unsmoothed). */
  private fun qrBitmap(text: String): Bitmap {
    val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.MARGIN to 0))
    val q = 4
    val n = m.width + 2 * q
    val px = IntArray(n * n) { i ->
      val x = i % n - q; val y = i / n - q
      if (x in 0 until m.width && y in 0 until m.height && m.get(x, y)) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
    }
    return Bitmap.createBitmap(px, n, n, Bitmap.Config.ARGB_8888)
  }
}
