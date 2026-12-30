package io.github.praveenchandrahas.pocketobservatory.session

import io.github.praveenchandrahas.pocketobservatory.camera.RawFrame
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import org.json.JSONObject

/**
 * Saves a session to disk so it can be replayed later: every RAW frame as plain
 * little-endian 16-bit samples (`f000001.raw`) with its settings beside it
 * (`f000001.json`), plus `sensors.csv` and `session.json`.
 */
class SessionRecorder(private val root: File) {
  private val io = Executors.newSingleThreadExecutor()
  private val queued = AtomicInteger(0)
  private var buffer: ByteBuffer? = null
  @Volatile var dir: File? = null
    private set
  @Volatile var framesWritten = 0
    private set
  @Volatile var framesDropped = 0
    private set

  /** Set when a recording was ended because storage ran low. */
  @Volatile var outOfSpace = false
    private set

  val active get() = dir != null

  fun start(info: JSONObject): File {
    val name = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
    val d = File(root, name).apply { mkdirs() }
    File(d, "session.json").writeText(info.put("started_wall_ms", System.currentTimeMillis()).toString(2))
    framesWritten = 0; framesDropped = 0; outOfSpace = false
    dir = d
    return d
  }

  fun stop() { dir = null }

  /** Queues a frame for writing. Drops it if the disk is falling behind, to bound memory use. */
  fun write(f: RawFrame) {
    val d = dir ?: return
    // A frame is 25 MB. Stop before the phone's storage is full.
    if (root.usableSpace < MIN_FREE_BYTES) { outOfSpace = true; dir = null; return }
    if (queued.get() >= 2) { framesDropped++; return }
    queued.incrementAndGet()
    io.execute {
      try {
        val base = "f%06d".format(f.index)
        val bytes = f.data.size * 2
        val buf = buffer?.takeIf { it.capacity() == bytes }
          ?: ByteBuffer.allocateDirect(bytes).order(ByteOrder.LITTLE_ENDIAN).also { buffer = it }
        buf.clear(); buf.asShortBuffer().put(f.data); buf.limit(bytes)
        RandomAccessFile(File(d, "$base.raw"), "rw").use { it.channel.write(buf) }
        File(d, "$base.json").writeText(f.meta.toString())
        framesWritten++
      } catch (e: Exception) {
        framesDropped++
      } finally {
        queued.decrementAndGet()
      }
    }
  }

  fun sessions(): List<File> = (root.listFiles { f -> f.isDirectory } ?: emptyArray()).sortedBy { it.name }

  companion object {
    const val MIN_FREE_BYTES = 4L * 1024 * 1024 * 1024

    /** Reads one recorded frame back, for replay. */
    fun readFrame(raw: File, index: Long): RawFrame {
      val meta = JSONObject(File(raw.path.removeSuffix(".raw") + ".json").readText())
      val w = meta.getInt("width"); val h = meta.getInt("height")
      val data = ShortArray(w * h)
      RandomAccessFile(raw, "r").use { f ->
        val buf = f.channel.map(java.nio.channels.FileChannel.MapMode.READ_ONLY, 0, raw.length()).order(ByteOrder.LITTLE_ENDIAN)
        buf.asShortBuffer().get(data)
      }
      meta.put("replayed_from", raw.name)
      return RawFrame(index, w, h, data, meta.optLong("sensor_timestamp_ns"), meta)
    }
  }
}
