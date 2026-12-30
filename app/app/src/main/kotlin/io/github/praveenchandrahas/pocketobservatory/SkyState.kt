package io.github.praveenchandrahas.pocketobservatory

import android.content.Context
import android.hardware.GeomagneticField
import io.github.praveenchandrahas.pocketobservatory.core.AltAz
import io.github.praveenchandrahas.pocketobservatory.core.Bodies
import io.github.praveenchandrahas.pocketobservatory.core.Optic
import io.github.praveenchandrahas.pocketobservatory.core.Pointing
import io.github.praveenchandrahas.pocketobservatory.core.Site
import io.github.praveenchandrahas.pocketobservatory.core.Sky
import io.github.praveenchandrahas.pocketobservatory.core.SkyTime
import io.github.praveenchandrahas.pocketobservatory.core.Target
import io.github.praveenchandrahas.pocketobservatory.core.Tonight
import io.github.praveenchandrahas.pocketobservatory.sensors.SensorLogger
import org.json.JSONArray
import org.json.JSONObject

/**
 * The sky side of the rig: where we are, where the phone points, what is up tonight and
 * which way to move to reach the chosen target.
 */
class SkyState(context: Context, private val sensors: SensorLogger) {
  private val prefs = context.getSharedPreferences("sky", Context.MODE_PRIVATE)

  var site: Site = Site(
    prefs.getFloat("lat", 17.385f).toDouble(),
    prefs.getFloat("lon", 78.4867f).toDouble(),
    prefs.getFloat("height", 540f).toDouble(),
  )
    private set

  val pointing = Pointing(declinationDeg = declinationFor(site))
  @Volatile var target: Target? = null; private set
  @Volatile var optic: Optic = Optic.find(prefs.getString("optic", "bare") ?: "bare") ?: Optic.BARE; private set

  private fun declinationFor(s: Site): Double =
    GeomagneticField(s.latDeg.toFloat(), s.lonDeg.toFloat(), s.heightM.toFloat(), System.currentTimeMillis()).declination.toDouble()

  fun setSite(lat: Double, lon: Double, height: Double) {
    require(lat in -90.0..90.0 && lon in -180.0..180.0)
    site = Site(lat, lon, height)
    pointing.declinationDeg = declinationFor(site)
    prefs.edit().putFloat("lat", lat.toFloat()).putFloat("lon", lon.toFloat()).putFloat("height", height.toFloat()).apply()
  }

  fun setOptic(id: String): Boolean {
    val o = Optic.find(id) ?: return false
    optic = o; prefs.edit().putString("optic", id).apply(); return true
  }

  fun now() = SkyTime(System.currentTimeMillis())

  private fun attitude(): Pointing.Attitude? {
    val rv = sensors.latest("rotation")?.second ?: return null
    return pointing.attitude(Pointing.matrixFromRotationVector(rv))
  }

  fun setTarget(id: String?): String {
    if (id == null) { target = null; return "cleared" }
    val t = Target.find(id) ?: return "unknown target"
    target = t
    return if (Tonight.forbidden(t.altAz(now(), site), now(), site)) "set, but it is within ${Tonight.SUN_KEEP_OUT_DEG.toInt()} degrees of the Sun: do not point there" else "set"
  }

  /** The user has centred [id] in the picture. */
  fun sync(id: String): String {
    val a = attitude() ?: return "no orientation reading yet"
    val t = Target.find(id) ?: return "unknown target"
    val time = now()
    val h = t.altAz(time, site)
    if (h.altDeg < 0) return "${t.label} is below the horizon"
    pointing.sync(a, h)
    return "synced on ${t.label}: compass corrected by %.1f degrees".format(pointing.syncAzDeg)
  }

  fun clearSync() = pointing.clearSync()

  fun pointingJson(): JSONObject {
    val o = JSONObject()
    val time = now()
    o.put("site", JSONObject().put("lat", site.latDeg).put("lon", site.lonDeg).put("height", site.heightM))
    o.put("declination_deg", pointing.declinationDeg)
    o.put("optic", optic.id)
    val a = attitude() ?: return o.put("error", "no orientation reading yet")
    val c = pointing.corrected(a)
    val rd = Sky.toRaDec(c, time, site)
    o.put("alt", c.altDeg).put("az", c.azDeg).put("image_roll_deg", a.imageRollDeg)
    o.put("sensor_alt", a.axis.altDeg).put("sensor_az", a.axis.azDeg)
    o.put("ra", rd.raDeg).put("dec", rd.decDeg)
    o.put("synced", pointing.synced).put("sync_az_deg", pointing.syncAzDeg).put("sync_alt_deg", pointing.syncAltDeg)
    val sun = Bodies.altAz(Bodies.Body.Sun, time, site)
    o.put("sun_separation_deg", c.separationDeg(sun))
    o.put("sun_warning", Tonight.forbidden(c, time, site))
    target?.let { t ->
      val h = t.altAz(time, site)
      val g = pointing.guide(a, h)
      val tg = JSONObject().put("id", t.id).put("label", t.label).put("alt", h.altDeg).put("az", h.azDeg)
        .put("off_deg", g.offDeg).put("turn_az_deg", g.turnAzDeg).put("tilt_deg", g.tiltDeg).put("image_arrow_deg", g.imageArrowDeg)
        .put("below_horizon", h.altDeg < 0).put("near_sun", Tonight.forbidden(h, time, site))
      g.pixel?.let { tg.put("pixel_x", it.first).put("pixel_y", it.second) }
      o.put("target", tg)
    }
    return o
  }

  fun tonightJson(opticId: String?, minAlt: Double, dark: Boolean, limit: Int): JSONObject {
    val o = Optic.find(opticId ?: "") ?: optic
    val time = now()
    val d = Tonight.darkness(time, site)
    val plan = Tonight.plan(time, site, o, minAlt, dark)
    val list = JSONArray()
    for (e in plan.take(limit)) {
      list.put(JSONObject().put("id", e.target.id).put("label", e.target.label).put("type", e.target.type)
        .put("alt", e.now.altDeg).put("az", e.now.azDeg)
        // "Up now" also needs a dark enough sky: the Moon from sunset, everything else from the end of civil twilight.
        .put("up_now", e.now.altDeg >= minAlt && !e.tooCloseToSun && d.sunAltDeg < (if (e.target.type == "moon") 0.0 else -6.0))
        .put("mag", e.magnitude).put("size_arcmin", e.sizeArcmin).put("best_alt", e.bestAltDeg).put("best_time_ms", e.bestTimeMs)
        .put("up_from_ms", e.upFromMs ?: JSONObject.NULL).put("up_until_ms", e.upUntilMs ?: JSONObject.NULL)
        .put("score", e.score).put("notes", JSONArray(e.notes)))
    }
    return JSONObject().put("optic", JSONObject().put("id", o.id).put("label", o.label).put("field_deg", o.fieldDeg))
      .put("darkness", JSONObject().put("state", d.state).put("sun_alt", d.sunAltDeg).put("moon_alt", d.moonAltDeg)
        .put("moon_illumination", d.moonIllumination).put("dark_start_ms", d.darkStartMs ?: JSONObject.NULL).put("dark_end_ms", d.darkEndMs ?: JSONObject.NULL))
      .put("targets", list)
  }

  @Suppress("unused") private fun altAzJson(h: AltAz) = JSONObject().put("alt", h.altDeg).put("az", h.azDeg)
}
