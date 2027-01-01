package io.github.praveenchandrahas.pocketobservatory.net

import android.content.Context
import android.net.wifi.WifiManager
import android.util.Log
import java.io.ByteArrayOutputStream
import java.net.DatagramPacket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.MulticastSocket
import java.net.NetworkInterface
import java.net.SocketTimeoutException

/** One usable address of the phone on a local network. */
data class LanAddress(val iface: String, val ip: Inet4Address, val prefix: Int) {
  val text: String get() = ip.hostAddress ?: ""

  /** True if [other] is on the same subnet as this address. */
  fun sameSubnet(other: InetAddress): Boolean {
    if (other !is Inet4Address) return false
    val mask = if (prefix <= 0) 0 else (-1 shl (32 - prefix.coerceAtMost(32)))
    return (toInt(ip) and mask) == (toInt(other) and mask)
  }

  private fun toInt(a: Inet4Address) = a.address.fold(0) { acc, b -> (acc shl 8) or (b.toInt() and 0xff) }
}

object Lan {
  /**
   * Interfaces that can never carry the web page to another device: mobile data, VPN-like
   * tunnels (the 12R has a "vgate0" one), Wi-Fi Direct and Wi-Fi Aware, and the kernel's
   * placeholder devices. Everything else (wlan0, the hotspot's wlan1/ap0/swlan0, USB
   * tethering) is kept, so a new name for a hotspot interface still shows up.
   */
  private val NOT_LAN = Regex("^(lo|r_rmnet|rmnet|ccmni|vgate|tun|ppp|dummy|p2p|wifi-aware|aware|ipsec|clat|v4-|ovnet|ifb|sit|gre|erspan|ip6|ip_vti|tunl|bond).*")

  fun addresses(): List<LanAddress> = try {
    NetworkInterface.getNetworkInterfaces().toList()
      .filter { it.isUp && !it.isLoopback && !NOT_LAN.matches(it.name) }
      .flatMap { nif ->
        nif.interfaceAddresses.mapNotNull { ia ->
          (ia.address as? Inet4Address)?.takeUnless { it.isLinkLocalAddress }?.let { LanAddress(nif.name, it, ia.networkPrefixLength.toInt()) }
        }
      }
      .sortedBy { if (it.iface == "wlan0") 0 else 1 }
  } catch (e: Exception) { emptyList() }
}

/**
 * Answers multicast DNS questions for one name, [HOST], with the phone's current address
 * on the asking device's network. Browsers on iPadOS, macOS, Windows 10+ and most Linux
 * desktops look up ".local" names this way, so http://pocket.local:8080 works on any
 * Wi-Fi or hotspot without knowing the address. Some networks (campus and hotel Wi-Fi
 * in particular) block multicast; then only the address on the phone's screen works.
 *
 * Only A records are answered; there is no IPv6 and no service browsing. It also watches
 * the address list and calls [onChange] when it changes (new network, hotspot on or off).
 */
class LanName(context: Context, private val onChange: (List<LanAddress>) -> Unit) {
  companion object {
    const val HOST = "pocket.local"
    private const val TAG = "LanName"
    private val GROUP: InetAddress = InetAddress.getByName("224.0.0.251")
    private const val PORT = 5353
    private const val TYPE_A = 1
    private const val TYPE_ANY = 255
  }

  private val lock = (context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager)
    .createMulticastLock("pocket-observatory-mdns").apply { setReferenceCounted(false) }
  @Volatile private var running = false
  @Volatile var lastError: String? = null; private set
  @Volatile var answered = 0; private set
  private var thread: Thread? = null

  fun start() {
    if (running) return
    running = true
    lock.acquire()
    thread = Thread(::loop, "mdns").apply { isDaemon = true; start() }
  }

  fun stop() {
    running = false
    thread?.interrupt()
    if (lock.isHeld) lock.release()
  }

  private fun loop() {
    var current = emptyList<LanAddress>()
    var socket: MulticastSocket? = null
    var lastCheck = 0L
    var announceLeft = 0
    var nextAnnounce = 0L
    while (running) {
      val now = System.currentTimeMillis()
      if (now - lastCheck > 5000 || socket == null) {
        lastCheck = now
        val fresh = Lan.addresses()
        if (fresh != current || socket == null) {
          val changed = fresh != current
          current = fresh
          socket?.close()
          socket = try { open(current) } catch (e: Exception) {
            lastError = "mDNS socket: ${e.message}"; Log.w(TAG, lastError!!); null
          }
          if (changed) onChange(current)
          announceLeft = 2; nextAnnounce = now
        }
      }
      val s = socket
      if (s == null) { sleep(5000); continue }
      if (announceLeft > 0 && now >= nextAnnounce) {
        for (a in current) send(s, a, answer(0, null, a, 120))
        announceLeft--; nextAnnounce = now + 1000
      }
      val buf = ByteArray(1500)
      val p = DatagramPacket(buf, buf.size)
      try { s.receive(p) } catch (_: SocketTimeoutException) { continue } catch (e: Exception) {
        if (running) { lastError = "mDNS receive: ${e.message}"; Log.w(TAG, lastError!!) }
        socket?.close(); socket = null; continue
      }
      try { handle(s, p, current) } catch (e: Exception) { Log.w(TAG, "bad packet: ${e.message}") }
    }
    socket?.close()
  }

  private fun sleep(ms: Long) = try { Thread.sleep(ms) } catch (_: InterruptedException) {}

  private fun open(addrs: List<LanAddress>): MulticastSocket? {
    if (addrs.isEmpty()) return null
    val s = MulticastSocket(null)
    s.reuseAddress = true
    s.bind(InetSocketAddress(PORT))
    s.timeToLive = 255
    s.soTimeout = 500
    var joined = 0
    for (name in addrs.map { it.iface }.distinct()) {
      val nif = NetworkInterface.getByName(name) ?: continue
      try { s.joinGroup(InetSocketAddress(GROUP, PORT), nif); joined++ } catch (e: Exception) { Log.w(TAG, "join $name: ${e.message}") }
    }
    if (joined == 0) { s.close(); throw IllegalStateException("could not join the mDNS group") }
    lastError = null
    return s
  }

  private fun handle(s: MulticastSocket, p: DatagramPacket, addrs: List<LanAddress>) {
    val d = p.data; val len = p.length
    if (len < 12) return
    val id = u16(d, 0); val flags = u16(d, 2); val qd = u16(d, 4)
    if (flags and 0x8000 != 0) return // a response, not a question
    var off = 12
    repeat(qd) {
      val (name, next) = readName(d, off, len)
      if (next + 4 > len) return
      val type = u16(d, next); val cls = u16(d, next + 2) and 0x7fff
      off = next + 4
      if (cls == 1 && (type == TYPE_A || type == TYPE_ANY) && name.equals(HOST, ignoreCase = true)) {
        val from = p.address
        val a = addrs.firstOrNull { it.sameSubnet(from) } ?: addrs.firstOrNull() ?: return
        answered++
        if (p.port != PORT) {
          // A plain DNS client asking over multicast: answer it directly, echoing the question.
          val r = answer(id, name, a, 10)
          s.send(DatagramPacket(r, r.size, from, p.port))
        } else send(s, a, answer(0, null, a, 120))
      }
    }
  }

  private fun send(s: MulticastSocket, a: LanAddress, bytes: ByteArray) {
    try {
      NetworkInterface.getByName(a.iface)?.let { s.networkInterface = it }
      s.send(DatagramPacket(bytes, bytes.size, GROUP, PORT))
    } catch (e: Exception) { Log.w(TAG, "send on ${a.iface}: ${e.message}") }
  }

  /** A DNS response carrying one A record for [HOST]; with [question] set, the question is echoed too. */
  private fun answer(id: Int, question: String?, a: LanAddress, ttl: Int): ByteArray {
    val o = ByteArrayOutputStream()
    fun w16(v: Int) { o.write(v shr 8 and 0xff); o.write(v and 0xff) }
    w16(id); w16(0x8400); w16(if (question != null) 1 else 0); w16(1); w16(0); w16(0)
    if (question != null) { writeName(o, HOST); w16(TYPE_A); w16(1) }
    writeName(o, HOST)
    w16(TYPE_A)
    w16(if (question != null) 1 else 0x8001) // cache-flush bit only on real mDNS answers
    w16(ttl shr 16); w16(ttl and 0xffff)
    w16(4); o.write(a.ip.address)
    return o.toByteArray()
  }

  private fun writeName(o: ByteArrayOutputStream, name: String) {
    for (label in name.split('.')) { val b = label.toByteArray(); o.write(b.size); o.write(b) }
    o.write(0)
  }

  /** Reads a possibly compressed name; returns it and the offset just after it in the packet. */
  private fun readName(d: ByteArray, start: Int, len: Int): Pair<String, Int> {
    val parts = ArrayList<String>()
    var off = start; var end = -1; var jumps = 0
    while (true) {
      if (off >= len) throw IllegalArgumentException("name runs off the packet")
      val n = d[off].toInt() and 0xff
      when {
        n == 0 -> { if (end < 0) end = off + 1; break }
        n and 0xc0 == 0xc0 -> {
          if (off + 1 >= len || ++jumps > 16) throw IllegalArgumentException("bad pointer")
          if (end < 0) end = off + 2
          off = ((n and 0x3f) shl 8) or (d[off + 1].toInt() and 0xff)
        }
        else -> {
          if (off + 1 + n > len) throw IllegalArgumentException("label runs off the packet")
          parts.add(String(d, off + 1, n, Charsets.UTF_8)); off += 1 + n
        }
      }
    }
    return parts.joinToString(".") to end
  }

  private fun u16(d: ByteArray, i: Int) = ((d[i].toInt() and 0xff) shl 8) or (d[i + 1].toInt() and 0xff)
}
