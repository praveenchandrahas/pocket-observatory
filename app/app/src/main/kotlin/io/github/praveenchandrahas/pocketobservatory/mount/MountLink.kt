package io.github.praveenchandrahas.pocketobservatory.mount

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Handler
import android.os.HandlerThread
import android.os.ParcelUuid
import io.github.praveenchandrahas.pocketobservatory.core.MountProtocol
import java.util.ArrayDeque
import java.util.UUID

/**
 * Bluetooth LE link to the mount's ESP32. Finds it by its service, connects, listens to its
 * status reports and sends commands one at a time (Android allows only one GATT operation in
 * flight). While connected it pings every second, because the firmware stops the motors if
 * the phone goes quiet for 3 s.
 *
 * NOT YET TRIED: there is no mount hardware yet.
 */
@SuppressLint("MissingPermission") // the caller checks BLUETOOTH_SCAN and BLUETOOTH_CONNECT
class MountLink(private val context: Context, private val onEvent: (String) -> Unit) {
  private val thread = HandlerThread("mount").apply { start() }
  private val handler = Handler(thread.looper)
  private val adapter = (context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter
  private var gatt: BluetoothGatt? = null
  private var command: BluetoothGattCharacteristic? = null
  private val queue = ArrayDeque<ByteArray>()
  private var busy = false
  private var scanning = false

  @Volatile var state = "disconnected"; private set
  @Volatile var status: MountProtocol.Status? = null; private set
  @Volatile var statusAtMs = 0L; private set
  @Volatile var deviceAddress: String? = null; private set

  private val CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

  fun connect() = handler.post {
    if (adapter == null || !adapter.isEnabled) { state = "bluetooth off"; onEvent("mount: Bluetooth is off"); return@post }
    if (gatt != null || scanning) return@post
    val scanner = adapter.bluetoothLeScanner ?: run { state = "bluetooth unavailable"; return@post }
    scanning = true; state = "scanning"; onEvent("mount: scanning")
    val filter = ScanFilter.Builder().setServiceUuid(ParcelUuid(MountProtocol.SERVICE)).build()
    val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
    scanner.startScan(listOf(filter), settings, scanCallback)
    handler.postDelayed({
      if (scanning) { scanner.stopScan(scanCallback); scanning = false; state = "not found"; onEvent("mount: not found after 15 s") }
    }, 15_000)
  }

  private val scanCallback = object : ScanCallback() {
    override fun onScanResult(callbackType: Int, result: ScanResult) {
      handler.post {
        if (!scanning) return@post
        scanning = false
        adapter.bluetoothLeScanner?.stopScan(this)
        open(result.device)
      }
    }
    override fun onScanFailed(errorCode: Int) { handler.post { scanning = false; state = "scan failed $errorCode"; onEvent("mount: scan failed ($errorCode)") } }
  }

  private fun open(device: BluetoothDevice) {
    state = "connecting"; deviceAddress = device.address
    onEvent("mount: connecting to ${device.address}")
    gatt = device.connectGatt(context, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
  }

  fun disconnect() = handler.post {
    // Ask the mount to stop before letting go; the firmware also stops when the link drops.
    command?.let { send(MountProtocol.stop()) }
    handler.postDelayed({ gatt?.disconnect(); gatt?.close(); gatt = null; command = null; queue.clear(); busy = false; state = "disconnected" }, 300)
  }

  fun shutdown() { disconnect(); handler.postDelayed({ thread.quitSafely() }, 500) }

  /** Queues a command. Ignored unless connected. */
  fun send(bytes: ByteArray) = handler.post {
    if (command == null) return@post
    queue.addLast(bytes)
    pump()
  }

  private fun pump() {
    if (busy) return
    val g = gatt ?: return; val c = command ?: return
    val next = queue.pollFirst() ?: return
    busy = true
    val rc = g.writeCharacteristic(c, next, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT)
    if (rc != BluetoothGatt.GATT_SUCCESS) { busy = false; onEvent("mount: write refused ($rc)") }
  }

  private val keepAlive = object : Runnable {
    override fun run() {
      if (command != null) { if (queue.isEmpty()) send(MountProtocol.ping()); handler.postDelayed(this, MountProtocol.KEEPALIVE_MS) }
    }
  }

  private val gattCallback = object : BluetoothGattCallback() {
    override fun onConnectionStateChange(g: BluetoothGatt, st: Int, newState: Int) {
      handler.post {
        if (newState == BluetoothProfile.STATE_CONNECTED) {
          state = "discovering"; g.requestMtu(64); g.discoverServices()
        } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
          state = "disconnected"; command = null; busy = false; queue.clear(); g.close(); if (gatt === g) gatt = null
          onEvent("mount: disconnected")
        }
      }
    }

    override fun onServicesDiscovered(g: BluetoothGatt, st: Int) {
      handler.post {
        val svc = g.getService(MountProtocol.SERVICE)
        val cmd = svc?.getCharacteristic(MountProtocol.COMMAND)
        val stat = svc?.getCharacteristic(MountProtocol.STATUS)
        if (cmd == null || stat == null) { state = "wrong device"; onEvent("mount: service not found"); g.disconnect(); return@post }
        g.setCharacteristicNotification(stat, true)
        stat.getDescriptor(CCCD)?.let { busy = true; g.writeDescriptor(it, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE) }
        command = cmd
        state = "connected"; onEvent("mount: connected")
        handler.postDelayed(keepAlive, MountProtocol.KEEPALIVE_MS)
      }
    }

    override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, st: Int) { handler.post { busy = false; pump() } }
    override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, st: Int) {
      handler.post { busy = false; if (st != BluetoothGatt.GATT_SUCCESS) onEvent("mount: write failed ($st)"); pump() }
    }
    override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray) {
      if (c.uuid == MountProtocol.STATUS) {
        val s = MountProtocol.parseStatus(value) ?: return
        val prev = status
        status = s; statusAtMs = System.currentTimeMillis()
        if (prev?.fault != s.fault && s.fault != MountProtocol.Fault.NONE) onEvent("mount fault: ${s.fault.text}")
      }
    }
  }
}
