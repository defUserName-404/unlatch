package com.defusername.unlatch.unlock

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
import com.defusername.unlatch.MainActivity
import com.defusername.unlatch.R
import com.defusername.unlatch.bluetooth.HidKeyboard
import com.defusername.unlatch.bluetooth.MacChannel
import com.defusername.unlatch.bluetooth.bluetoothAllowed
import com.defusername.unlatch.core.EventLog
import com.defusername.unlatch.core.Settings
import com.defusername.unlatch.core.Status
import com.defusername.unlatch.protocol.MacMessage
import com.defusername.unlatch.security.HelperAuth
import com.defusername.unlatch.security.PasswordVault
import com.defusername.unlatch.security.UnlockPolicy
import com.defusername.unlatch.update.Updater
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Ties the Mac helper, the safety rules, the vault and the keyboard together, on one thread. */
class UnlockService : Service(), Updater.Host {
    private lateinit var thread: HandlerThread
    private lateinit var handler: Handler
    private lateinit var keyboard: HidKeyboard
    private lateinit var channel: MacChannel
    private lateinit var vault: PasswordVault
    private lateinit var adapter: BluetoothAdapter
    private val auth = HelperAuth()
    @Volatile private var stopping = false
    private var updating = false
    private val policy = UnlockPolicy { UUID.randomUUID().toString() }
    private val notifications by lazy { getSystemService(NotificationManager::class.java) }
    private var macLocked = false
    private var typed = false
    private val keyguard by lazy { getSystemService(KeyguardManager::class.java) }

    /** Only reconnects. Unlocking the phone never unlocks the Mac by itself. */
    private val phoneUnlocked = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            handler.post {
                if (!keyboard.isConnected) keyboard.connectNow() else if (!channel.isConnected) channel.setComputerNear(true)
            }
        }
    }

    private val bluetoothChanged = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            handler.post(::refreshStatus)
        }
    }

    private val checkResult = Runnable {
        if (macLocked || !channel.isConnected) {
            if (typed) {
                notifyUser("Mac did not unlock", "Tap to try again. If it keeps failing, save your password again.", openPrompt())
            } else {
                notifyUser("Your Mac did not answer", "Tap to try again.", openPrompt())
            }
            EventLog.add(if (typed) "Mac did not unlock" else "The Mac did not answer")
        }
    }

    override fun onCreate() {
        super.onCreate()
        EventLog.open(this)
        notifications.createNotificationChannel(
            NotificationChannel(STATUS_CHANNEL, "Status", NotificationManager.IMPORTANCE_LOW),
        )
        notifications.createNotificationChannel(
            NotificationChannel(REQUESTS, "Problems", NotificationManager.IMPORTANCE_HIGH),
        )
        Status.current.value = Status.MAC_AWAY
        startForeground(STATUS_ID, statusNotification())
        thread = HandlerThread("unlock").apply { start() }
        handler = Handler(thread.looper)
        vault = PasswordVault(this)
        val settings = Settings(this)
        adapter = getSystemService(BluetoothManager::class.java).adapter
        createLinks(settings)
        registerReceiver(phoneUnlocked, IntentFilter(Intent.ACTION_USER_PRESENT))
        registerReceiver(bluetoothChanged, IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED))
        if (!bluetoothAllowed()) { // Taken away in the phone's settings. Opening the app asks for it again.
            EventLog.add("Bluetooth is not allowed")
            stopSelf()
            return
        }
        Updater.host = this
        handler.post { startLinks() }
        EventLog.add("Started")
    }

    private fun createLinks(settings: Settings) {
        keyboard = HidKeyboard(this, adapter, handler, settings::computer, ::onKeyboardChanged)
        channel = MacChannel(adapter, handler, settings::computer, ::onLine, ::refreshStatus)
    }

    private fun startLinks() {
        keyboard.start()
        channel.start()
        refreshStatus()
    }

    /**
     * An update ends this app. If that happens while it is connected as a keyboard, the phone's Bluetooth
     * gets stuck, so disconnect first. The service itself keeps running: if the update fails, Android
     * might not let it start again from the background.
     */
    private fun pauseLinks(done: () -> Unit) {
        updating = true
        handler.removeCallbacks(checkResult)
        handler.removeCallbacks(resumeLinks) // Left over from an earlier try; it must not end this one.
        refreshStatus()
        channel.stop()
        keyboard.stop(done)
        handler.postDelayed(resumeLinks, UPDATE_WAIT_MS)
    }

    private val resumeLinks = Runnable {
        if (!updating || stopping) return@Runnable
        updating = false
        createLinks(Settings(this))
        startLinks()
    }

    /** Waits until the keyboard has disconnected. Not for the main thread. */
    override fun pauseForUpdate() {
        val released = CountDownLatch(1)
        handler.post { pauseLinks(released::countDown) }
        released.await(10, TimeUnit.SECONDS)
    }

    override fun resumeAfterUpdate() {
        handler.post(resumeLinks)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_RECONNECT -> handler.post { channel.close(); keyboard.connectNow() }
            ACTION_REFRESH -> handler.post(::refreshStatus)
            ACTION_UNLOCK -> handler.post(::askMac)
        }
        return START_STICKY
    }

    override fun onDestroy() {
        stopping = true
        if (Updater.host === this) Updater.host = null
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
            is MacMessage.State -> onMacState(message.locked)
            is MacMessage.Reply -> onReply(message)
            is MacMessage.AppVersion -> Updater.macHas(applicationContext, message.version)
            null -> EventLog.add("Ignored an unknown message from the Mac app")
        }
    }

    private fun onReply(reply: MacMessage.Reply) {
        if (!auth.isGenuine(reply)) {
            EventLog.add("Refused a reply without the right link code")
            fail("Link your Mac again", "Its link code has changed. Tap to open Unlatch.", openApp())
            return
        }
        if (policy.mayType(reply, now())) typeNow()
    }

    private fun onKeyboardChanged() {
        channel.setComputerNear(keyboard.isConnected)
        refreshStatus()
    }

    private fun refreshStatus() {
        if (stopping) return // A late update would bring the notification back after Stop.
        val status = when {
            updating -> Status.UPDATING
            !adapter.isEnabled -> Status.BLUETOOTH_OFF
            keyboard.isStuck -> Status.BLUETOOTH_STUCK
            !keyboard.isConnected -> Status.MAC_AWAY
            !channel.isConnected -> Status.HELPER_AWAY
            !auth.isLinked() -> Status.NOT_LINKED
            !vault.hasPassword() -> Status.NO_PASSWORD
            macLocked -> Status.LOCKED
            else -> Status.READY
        }
        if (status == Status.current.value) return
        Status.current.value = status
        EventLog.add(status.title)
        notifications.notify(STATUS_ID, statusNotification())
    }

    private fun onMacState(locked: Boolean) {
        macLocked = locked
        if (!locked) {
            handler.removeCallbacks(checkResult)
            notifications.cancel(REQUEST_ID)
            Updater.updateIfDue(applicationContext)
        }
        refreshStatus()
    }

    /** Step 1, after a fingerprint: ask the Mac to wake up and confirm that it is locked right now. */
    private fun askMac() {
        if (keyguard.isDeviceLocked) return
        typed = false
        notifications.cancel(REQUEST_ID)
        handler.removeCallbacks(checkResult)
        handler.postDelayed(checkResult, RESULT_WAIT_MS)
        channel.send("CHECK ${policy.fingerprintGiven(now())}")
    }

    /** Step 2: the Mac has just confirmed. */
    private fun typeNow() {
        if (keyguard.isDeviceLocked) return
        if (keyboard.capsLockOn) {
            fail("Caps Lock is on", "Turn it off on your Mac, then tap to try again.", openPrompt())
            return
        }
        when (val result = vault.open()) {
            is PasswordVault.Result.Open -> {
                val sent = try {
                    keyboard.typePassword(result.password)
                } finally {
                    result.password.fill(0)
                }
                typed = true
                EventLog.add(if (sent) "Password typed" else "Typing failed partway, Enter not pressed")
            }
            PasswordVault.Result.Closed -> fail("Fingerprint expired", "Tap, then touch the sensor again.", openPrompt())
            PasswordVault.Result.Missing -> fail("No Mac password saved", "Tap to add it.", openApp())
            PasswordVault.Result.Broken ->
                fail("Save your Mac password again", "The fingerprints on this phone changed. Tap to open Unlatch.", openApp())
        }
    }

    /** Ends this attempt with one message, so a later "did not unlock" cannot replace it. */
    private fun fail(title: String, text: String, tap: PendingIntent) {
        handler.removeCallbacks(checkResult)
        notifyUser(title, text, tap)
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
            .setTimeoutAfter(MESSAGE_MS)
            .build(),
    )

    private fun statusNotification() = Notification.Builder(this, STATUS_CHANNEL)
        .setSmallIcon(R.drawable.ic_notification)
        .setContentTitle(Status.current.value.title)
        .setContentText(Status.current.value.detail)
        .setContentIntent(openPrompt())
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
        const val ACTION_UNLOCK = "unlock"
        private const val STATUS_CHANNEL = "status"
        private const val REQUESTS = "requests"
        private const val STATUS_ID = 1
        private const val REQUEST_ID = 2
        private const val RESULT_WAIT_MS = 10_000L
        private const val MESSAGE_MS = 60_000L
        private const val UPDATE_WAIT_MS = 120_000L

        fun stop(context: Context) {
            context.stopService(Intent(context, UnlockService::class.java))
        }

        fun start(context: Context, action: String? = null) {
            context.startForegroundService(Intent(context, UnlockService::class.java).setAction(action))
        }
    }
}
