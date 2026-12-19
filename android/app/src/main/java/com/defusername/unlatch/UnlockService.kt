package com.defusername.unlatch

import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.SystemClock
import com.defusername.unlatch.bluetooth.HidKeyboard
import com.defusername.unlatch.bluetooth.MacChannel
import com.defusername.unlatch.bluetooth.MacMessage
import com.defusername.unlatch.security.HelperAuth
import com.defusername.unlatch.security.PasswordVault
import com.defusername.unlatch.security.UnlockPolicy
import java.util.UUID

/** Ties the Mac helper, the safety rules, the vault and the keyboard together, on one thread. */
class UnlockService : Service() {
    private lateinit var thread: HandlerThread
    private lateinit var handler: Handler
    private lateinit var keyboard: HidKeyboard
    private lateinit var channel: MacChannel
    private lateinit var vault: PasswordVault
    private lateinit var adapter: BluetoothAdapter
    private val auth = HelperAuth()
    @Volatile private var stopping = false
    private val policy = UnlockPolicy { UUID.randomUUID().toString() }
    private val notifications by lazy { getSystemService(NotificationManager::class.java) }
    private val keyguard by lazy { getSystemService(KeyguardManager::class.java) }

    private val phoneUnlocked = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            handler.post {
                if (!keyboard.isConnected) keyboard.connectNow() else if (!channel.isConnected) channel.setComputerNear(true)
                tryUnlock()
            }
        }
    }

    private val bluetoothChanged = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            handler.post(::refreshStatus)
        }
    }

    private val checkResult = Runnable {
        if (policy.attempted) {
            notifyUser("Mac did not unlock", "Log in yourself. If this repeats, save the password again.", openApp())
            EventLog.add("Mac did not unlock. Paused until you log in yourself")
        }
    }

    override fun onCreate() {
        super.onCreate()
        EventLog.open(this)
        notifications.createNotificationChannel(
            NotificationChannel(STATUS_CHANNEL, "Status", NotificationManager.IMPORTANCE_LOW),
        )
        notifications.createNotificationChannel(
            NotificationChannel(REQUESTS, "Unlock requests", NotificationManager.IMPORTANCE_HIGH),
        )
        Status.current.value = Status.MAC_AWAY
        startForeground(STATUS_ID, statusNotification())
        thread = HandlerThread("unlock").apply { start() }
        handler = Handler(thread.looper)
        vault = PasswordVault(this)
        val settings = Settings(this)
        adapter = getSystemService(BluetoothManager::class.java).adapter
        keyboard = HidKeyboard(this, adapter, handler, settings::computer, ::tryUnlock, ::onKeyboardChanged)
        channel = MacChannel(adapter, handler, settings::computer, ::onLine, ::refreshStatus)
        registerReceiver(phoneUnlocked, IntentFilter(Intent.ACTION_USER_PRESENT))
        registerReceiver(bluetoothChanged, IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED))
        handler.post { keyboard.start(); refreshStatus() }
        channel.start()
        EventLog.add("Started")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_RECONNECT -> handler.post { channel.close(); keyboard.connectNow() }
            ACTION_REFRESH -> handler.post(::refreshStatus)
            ACTION_CONFIRMED -> handler.post {
                policy.confirmedOnPhone()
                tryUnlock()
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        stopping = true
        Status.current.value = Status.OFF
        unregisterReceiver(phoneUnlocked)
        unregisterReceiver(bluetoothChanged)
        channel.stop()
        handler.removeCallbacksAndMessages(null)
        handler.post {
            keyboard.stop {
                EventLog.add("Stopped")
                thread.quitSafely()
            }
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun onLine(line: String) {
        when (val message = MacMessage.parse(line)) {
            is MacMessage.State -> if (!message.locked) onMacUnlocked()
            is MacMessage.Reply -> onReply(message)
            MacMessage.Want -> {
                policy.macWants(now())
                if (!keyboard.isConnected) keyboard.connectNow()
                tryUnlock()
            }
            null -> EventLog.add("Ignored an unknown message from the Mac app")
        }
    }

    private fun onReply(reply: MacMessage.Reply) {
        if (!auth.isGenuine(reply)) {
            EventLog.add("Refused a reply without the right link code")
            return
        }
        if (policy.acceptReply(reply, now())) typeNow()
    }

    private fun onKeyboardChanged() {
        channel.setComputerNear(keyboard.isConnected)
        refreshStatus()
    }

    private fun refreshStatus() {
        if (stopping) return // A late update would bring the notification back after Stop.
        val status = when {
            !adapter.isEnabled -> Status.BLUETOOTH_OFF
            keyboard.isStuck -> Status.BLUETOOTH_STUCK
            !keyboard.isConnected -> Status.MAC_AWAY
            !channel.isConnected -> Status.HELPER_AWAY
            !auth.isLinked() -> Status.NOT_LINKED
            !vault.hasPassword() -> Status.NO_PASSWORD
            else -> Status.READY
        }
        if (status == Status.current.value) return
        Status.current.value = status
        EventLog.add(status.title)
        notifications.notify(STATUS_ID, statusNotification())
    }

    private fun onMacUnlocked() {
        if (policy.attempted) EventLog.add("Mac unlocked")
        policy.macUnlocked()
        handler.removeCallbacks(checkResult)
        notifications.cancel(REQUEST_ID)
    }

    /** Step 1: if the rules allow it, ask the Mac to confirm that it is locked right now. */
    private fun tryUnlock() {
        if (keyguard.isDeviceLocked || !keyboard.isConnected) return
        policy.beginCheck(now())?.let { channel.send("CHECK $it") }
    }

    /** Step 2: the Mac has just confirmed. */
    private fun typeNow() {
        if (keyguard.isDeviceLocked) return
        if (keyboard.capsLockOn) {
            notifyUser("Caps Lock is on", "Turn it off on the Mac, then try again.", openApp())
            return
        }
        when (val result = vault.open()) {
            is PasswordVault.Result.Open -> {
                val sent = try {
                    policy.typed()
                    keyboard.typePassword(result.password)
                } finally {
                    result.password.fill(0)
                }
                EventLog.add(if (sent) "Password typed" else "Typing failed partway, Enter not pressed")
                handler.removeCallbacks(checkResult)
                handler.postDelayed(checkResult, RESULT_WAIT_MS)
            }
            PasswordVault.Result.Closed -> notifyUser("Unlock your Mac?", "Tap, then touch the sensor.", openPrompt())
            PasswordVault.Result.Missing -> notifyUser("No password saved", "Tap to set up.", openApp())
            PasswordVault.Result.Broken ->
                notifyUser("Save your Mac password again", "Your phone's fingerprints changed.", openApp())
        }
    }

    private fun notifyUser(title: String, text: String, tap: PendingIntent) = notifications.notify(
        REQUEST_ID,
        Notification.Builder(this, REQUESTS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(tap)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setTimeoutAfter(UnlockPolicy.CONFIRMED_WINDOW_MS)
            .build(),
    )

    private fun statusNotification() = Notification.Builder(this, STATUS_CHANNEL)
        .setSmallIcon(R.drawable.ic_notification)
        .setContentTitle(Status.current.value.title)
        .setContentText(Status.current.value.detail)
        .setContentIntent(openApp())
        .setOngoing(true)
        .build()

    private fun openApp() =
        PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)

    private fun openPrompt() =
        PendingIntent.getActivity(this, 1, Intent(this, PromptActivity::class.java), PendingIntent.FLAG_IMMUTABLE)

    private fun now() = SystemClock.elapsedRealtime()

    companion object {
        const val ACTION_RECONNECT = "reconnect"
        const val ACTION_REFRESH = "refresh"
        const val ACTION_CONFIRMED = "confirmed"
        private const val STATUS_CHANNEL = "status"
        private const val REQUESTS = "requests"
        private const val STATUS_ID = 1
        private const val REQUEST_ID = 2
        private const val RESULT_WAIT_MS = 6_000L

        fun stop(context: Context) {
            context.stopService(Intent(context, UnlockService::class.java))
        }

        fun start(context: Context, action: String? = null) {
            context.startForegroundService(Intent(context, UnlockService::class.java).setAction(action))
        }
    }
}
