package com.defusername.unlatch.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHidDevice
import android.bluetooth.BluetoothHidDeviceAppSdpSettings
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.os.Handler
import android.os.SystemClock
import com.defusername.unlatch.core.EventLog
import com.defusername.unlatch.core.EventType

/** Makes the phone a Bluetooth keyboard for one computer at a time, the one that [computer] names. Everything runs on [handler]. */
@SuppressLint("MissingPermission") // UnlockService starts this only after permission is granted.
class HidKeyboard(
    private val context: Context,
    private val adapter: BluetoothAdapter,
    private val handler: Handler,
    private val computer: () -> String?,
    private val onChange: () -> Unit,
) {
    private var hid: BluetoothHidDevice? = null
    private var stopped = false
    private var registered = false
    private var registerTries = 0
    private var connected: BluetoothDevice? = null
    private var retryMs = RECONNECT_MIN_MS

    var capsLockOn = false
        private set

    /** The computer that everything typed goes to. */
    val address: String? get() = connected?.address

    /** The phone never released an old keyboard slot. Only restarting Bluetooth clears it. */
    val isStuck get() = !registered && registerTries >= STUCK_AFTER_TRIES

    private val retryRegister = Runnable {
        if (!registered) {
            if (++registerTries == STUCK_AFTER_TRIES) onChange()
            hid?.unregisterApp()
            register()
        }
    }
    private val reconnect = Runnable { connectToComputer() }

    private val profileListener = object : BluetoothProfile.ServiceListener {
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
            handler.post {
                if (stopped) { // It took so long that nobody needs it any more.
                    adapter.closeProfileProxy(profile, proxy)
                    return@post
                }
                hid = proxy as BluetoothHidDevice
                register()
            }
        }

        override fun onServiceDisconnected(profile: Int) {
            handler.post {
                hid = null
                registered = false
                registerTries = 0
                connected = null
                handler.removeCallbacks(retryRegister)
                handler.removeCallbacks(reconnect)
                onChange()
            }
        }
    }

    private val callback = object : BluetoothHidDevice.Callback() {
        override fun onAppStatusChanged(pluggedDevice: BluetoothDevice?, isRegistered: Boolean) {
            registered = isRegistered
            registerTries = 0
            onChange()
            handler.removeCallbacks(retryRegister)
            if (isRegistered) connectNow() else if (hid != null) handler.postDelayed(retryRegister, REGISTER_RETRY_MS)
        }

        override fun onConnectionStateChanged(device: BluetoothDevice, state: Int) {
            if (device.address != computer()) {
                if (state == BluetoothProfile.STATE_CONNECTED) hid?.disconnect(device)
                return
            }
            when (state) {
                BluetoothProfile.STATE_CONNECTED -> {
                    connected = device
                    capsLockOn = false
                    retryMs = RECONNECT_MIN_MS
                    handler.removeCallbacks(reconnect)
                    EventLog.add(EventType.CONNECTION, "Connected to ${device.name}")
                    onChange()
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    if (connected != null) EventLog.add(EventType.CONNECTION, "Disconnected from ${device.name}")
                    connected = null
                    onChange()
                    scheduleReconnect()
                }
            }
        }

        override fun onGetReport(device: BluetoothDevice, type: Byte, id: Byte, bufferSize: Int) {
            hid?.replyReport(device, type, id, Keyboard.RELEASE)
        }

        override fun onSetReport(device: BluetoothDevice, type: Byte, id: Byte, data: ByteArray) {
            readLeds(data)
            hid?.reportError(device, BluetoothHidDevice.ERROR_RSP_SUCCESS)
        }

        override fun onInterruptData(device: BluetoothDevice, reportId: Byte, data: ByteArray) = readLeds(data)
    }

    fun start() {
        if (!adapter.getProfileProxy(context, profileListener, BluetoothProfile.HID_DEVICE)) {
            EventLog.add(EventType.PROBLEM, "This phone does not offer keyboard mode")
        }
    }

    /** Disconnects before unregistering: doing both at once left this phone's Bluetooth stuck. */
    fun stop(done: () -> Unit) {
        val proxy = hid
        val device = connected
        stopped = true
        hid = null // Stops the callbacks from reconnecting or re-registering.
        handler.removeCallbacks(retryRegister)
        handler.removeCallbacks(reconnect)
        connected = null
        if (proxy != null && device != null) proxy.disconnect(device)
        handler.postDelayed({
            proxy?.unregisterApp()
            handler.postDelayed({
                proxy?.let { adapter.closeProfileProxy(BluetoothProfile.HID_DEVICE, it) }
                done()
            }, RELEASE_WAIT_MS)
        }, if (device != null) RELEASE_WAIT_MS else 0)
    }

    fun connectNow() {
        retryMs = RECONNECT_MIN_MS
        handler.removeCallbacks(reconnect)
        connected?.takeIf { it.address != computer() }?.let { hid?.disconnect(it); connected = null }
        connectToComputer()
    }

    /** Clears the field, types [password], presses Enter once. Presses no Enter if any key failed. */
    fun typePassword(password: ByteArray): Boolean {
        if (!clearField()) return false
        for (b in password) {
            val report = Keyboard.reportFor(b.toInt().toChar())
            val sent = report != null && tap(report)
            report?.fill(0)
            if (!sent) {
                clearField()
                return false
            }
        }
        return tap(Keyboard.ENTER)
    }

    /** The key that woke the Mac may have left a character in the password field. */
    private fun clearField() = tap(Keyboard.SELECT_ALL) && tap(Keyboard.BACKSPACE)

    private fun tap(report: ByteArray): Boolean {
        val proxy = hid ?: return false
        val device = connected ?: return false
        val down = proxy.sendReport(device, Keyboard.REPORT_ID, report)
        SystemClock.sleep(KEY_GAP_MS)
        val up = proxy.sendReport(device, Keyboard.REPORT_ID, Keyboard.RELEASE)
        SystemClock.sleep(KEY_GAP_MS)
        return down && up
    }

    private fun readLeds(data: ByteArray) {
        val leds = data.lastOrNull()?.toInt() ?: return
        capsLockOn = leds and Keyboard.CAPS_LOCK_LED != 0
    }

    /** registerApp's return value is unreliable on this phone; only onAppStatusChanged counts. */
    private fun register() {
        val sdp = BluetoothHidDeviceAppSdpSettings(
            "Unlatch", "Phone keyboard", "unlatch",
            BluetoothHidDevice.SUBCLASS1_KEYBOARD, Keyboard.DESCRIPTOR,
        )
        hid?.registerApp(sdp, null, null, { handler.post(it) }, callback)
        handler.postDelayed(retryRegister, REGISTER_RETRY_MS)
    }

    private fun connectToComputer() {
        val address = computer() ?: return
        val proxy = hid ?: return
        if (!registered || connected != null) return
        val device = adapter.bondedDevices.firstOrNull { it.address == address }
        if (device == null) {
            EventLog.add(EventType.PROBLEM, "The chosen computer is no longer paired")
            return
        }
        proxy.connect(device)
        scheduleReconnect()
    }

    private fun scheduleReconnect() {
        if (hid == null) return
        handler.removeCallbacks(reconnect)
        handler.postDelayed(reconnect, retryMs)
        retryMs = (retryMs * 2).coerceAtMost(RECONNECT_MAX_MS)
    }

    private companion object {
        const val KEY_GAP_MS = 15L
        const val RELEASE_WAIT_MS = 1_500L
        const val REGISTER_RETRY_MS = 4_000L
        const val STUCK_AFTER_TRIES = 3
        const val RECONNECT_MIN_MS = 15_000L
        const val RECONNECT_MAX_MS = 300_000L
    }
}
