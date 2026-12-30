package io.github.praveenchandrahas.pocketobservatory

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/**
 * The phone's own screen shows almost nothing: where to point a browser, and what the rig
 * is doing, in dim red so it does not spoil night vision. Everything else is on the web page.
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
      LaunchedEffect(Unit) {
        while (true) {
          lines = describe()
          delay(1000)
        }
      }
      Column(
        modifier = Modifier.fillMaxSize().background(Color.Black).padding(24.dp),
        verticalArrangement = Arrangement.Center,
      ) {
        Text("Pocket Observatory", color = Color(0xFFB00000), fontSize = 22.sp)
        for (l in lines) Text(l, color = Color(0xFF800000), fontSize = 15.sp, modifier = Modifier.padding(top = 8.dp))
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
    return rig.localAddresses().map { "http://$it:${RigService.PORT}" } + listOf(
      "Camera ${cam.opt("id") ?: "-"}: ${cam.getString("state")}${if (cam.getBoolean("streaming")) ", streaming" else ""}",
      "${set.getDouble("exposure_ms") / 1000} s, ISO ${set.getInt("iso")}",
      "Frames: ${s.getLong("frames_seen")}",
      if (rec.isNull("session")) "Not recording" else "Recording ${rec.getString("session")}: ${rec.getInt("written")} frames",
    )
  }
}
