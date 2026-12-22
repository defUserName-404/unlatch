package com.defusername.unlatch.unlock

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
import com.defusername.unlatch.MainActivity
import com.defusername.unlatch.R
import com.defusername.unlatch.bluetooth.HidKeyboard
import com.defusername.unlatch.bluetooth.bluetoothAllowed
import com.defusername.unlatch.core.Computer
import com.defusername.unlatch.core.ComputerState
import com.defusername.unlatch.core.EventLog
import com.defusername.unlatch.core.EventType
import com.defusername.unlatch.core.LinkTest
import com.defusername.unlatch.core.Platform
import com.defusername.unlatch.core.Problem
import com.defusername.unlatch.core.Settings
import com.defusername.unlatch.core.Status
import com.defusername.unlatch.protocol.LinkKeys
import com.defusername.unlatch.security.UnlockPolicy
import com.defusername.unlatch.update.Updater
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/** Keeps one [ComputerSession] per computer, and what they share: the keyboard, the rules, the notification, one thread. */
class UnlockService : Service(), ComputerSession.Shared, Updater.Host {
    private lateinit var thread: HandlerThread
    private lateinit var settings: Settings
    override lateinit var handler: Handler
        private set
    override lateinit var adapter: BluetoothAdapter
        private set
    override val context: Context get() = applicationContext
    override val policy = UnlockPolicy { UUID.randomUUID().toString() }
    override var keyboard: HidKeyboard? = null
        private set
    @Volatile override var stopping = false
        private set
    private var sessions = emptyList<ComputerSession>()
    private var updating = false

    /** Who waits for the keyboard to be gone. Not empty from when it starts to stop until then. */
    private val waiting = mutableListOf<() -> Unit>()
    private var shown: Pair<Status, String>? = null
    override val several get() = sessions.size > 1
    override val severalMacs get() = sessions.count { it.usesKeyboard && it.computer.address != null } > 1
    private val notifications by lazy { getSystemService(NotificationManager::class.java) }

    /** Only reconnects. Unlocking the phone never unlocks a computer by itself. */
    private val phoneUnlocked = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            handler.post(::connectAgain)
        }
    }

    private val bluetoothChanged = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            handler.post(::refresh)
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
        settings = Settings(this)
        ComputerState.all.value = computers().associate { it.id to ComputerState(Status.away(it.platform)) }
        startForeground(STATUS_ID, statusNotification(summary(), title()))
        thread = HandlerThread("unlock").apply { start() }
        handler = Handler(thread.looper)
        adapter = getSystemService(BluetoothManager::class.java).adapter
        registerReceiver(phoneUnlocked, IntentFilter(Intent.ACTION_USER_PRESENT))
        registerReceiver(bluetoothChanged, IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED))
        if (!bluetoothAllowed()) { // Taken away in the phone's settings. Opening the app asks for it again.
            EventLog.add(EventType.PROBLEM, "Bluetooth is not allowed")
            stopSelf()
            return
        }
        Updater.host = this
        handler.post(::sync)
        EventLog.add(EventType.APP, "Started")
    }

    /** During setup there may be none yet, but the keyboard must be ready for the Mac that is about to be paired. */
    private fun computers() = settings.computersOrNew

    private fun session(id: String?) = sessions.firstOrNull { it.computer.id == id }

    private fun keyboardOwner() = session(Computer.keyboardOwner(sessions.map { it.computer }, settings.keyboardMac)?.id)
    override fun ownsKeyboard(session: ComputerSession) = session === keyboardOwner()

    /** Makes the sessions and the keyboard match the computers in the settings. Leaves alone what has not changed. */
    private fun sync() {
        if (stopping || updating || waiting.isNotEmpty()) return // Called again when that is done.
        val computers = computers()
        val (kept, gone) = sessions.partition { session -> computers.any(session::isFor) }
        gone.forEach {
            it.close()
            hideProblem(it.computer)
        }
        val ids = computers.map { it.id }
        ComputerState.all.value.keys.filter { it !in ids }.forEach(ComputerState::remove)
        val all = computers.map { computer -> kept.firstOrNull { it.isFor(computer) } ?: ComputerSession(computer, this) }
        sessions = all
        (all - kept.toSet()).forEach { it.start() }

        val owner = keyboardOwner()
        val keyboard = keyboard
        when {
            owner == null -> if (keyboard != null) stopKeyboard {}
            keyboard == null ->
                this.keyboard = HidKeyboard(this, adapter, handler, { keyboardOwner()?.computer?.address }, ::onKeyboardChanged).also { it.start() }
            // Otherwise it is there, or on its way.
            owner !in kept || (keyboard.address != null && keyboard.address != owner.computer.address) -> moveKeyboard()
        }
        onKeyboardChanged() // There may now be several Macs, or only one again.
        onStatusChanged()
    }

    /** Makes the keyboard go to its owner. */
    private fun moveKeyboard() {
        keyboard?.connectNow(hurry = severalMacs)
        onKeyboardChanged() // It does not tell when it leaves a computer by itself.
    }

    private fun stopKeyboard(done: () -> Unit) {
        waiting += done
        if (waiting.size > 1) return // Already on its way.
        val finish = {
            val all = waiting.toList()
            waiting.clear()
            all.forEach { it() }
            sync() // The computers may have changed in the meantime.
        }
        val old = keyboard
        keyboard = null
        if (old == null) finish() else old.stop(finish)
    }

    /**
     * An update ends this app. If that happens while it is connected as a keyboard, the phone's Bluetooth
     * gets stuck, so disconnect first. The service itself keeps running: if the update fails, Android
     * might not let it start again from the background.
     */
    private fun pauseLinks(done: () -> Unit) {
        updating = true
        handler.removeCallbacks(resumeLinks) // Left over from an earlier try; it must not end this one.
        sessions.forEach { it.close(Status.UPDATING) }
        sessions = emptyList()
        stopKeyboard(done)
        handler.postDelayed(resumeLinks, UPDATE_WAIT_MS)
    }

    private val resumeLinks = Runnable {
        if (!updating || stopping) return@Runnable
        updating = false
        Updater.gaveUp()
        sync()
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
        val id = intent?.getStringExtra(COMPUTER)
        when (intent?.action) {
            ACTION_RECONNECT -> handler.post { reconnect(id) }
            ACTION_TRY_AGAIN -> handler.post(::connectAgain)
            ACTION_REFRESH -> handler.post(::refresh)
            ACTION_CHECK_LINK -> handler.post(::startLinkCheck)
            ACTION_USE_KEYBOARD -> handler.post { useKeyboard(id) }
            ACTION_UNLOCK -> handler.post { unlock(id) }
        }
        return START_STICKY
    }

    /** The user chose this computer, perhaps not for the first time. */
    private fun reconnect(id: String?) {
        val before = session(id)
        // The keyboard is what shows a Mac that this phone is there, so setup needs it.
        settings.computers.firstOrNull { it.id == id && it.platform == Platform.MAC && it.address != null }?.let { settings.keyboardMac = it.id }
        sync()
        val session = session(id) ?: return
        if (session !== before) return // It has just started.
        session.reconnect()
        if (session === keyboardOwner()) moveKeyboard()
    }

    private fun connectAgain() = sessions.forEach { it.connectAgain() }

    private fun refresh() = sessions.forEach { it.refresh() }

    private fun onKeyboardChanged() = sessions.forEach { it.onKeyboardChanged() }

    private fun startLinkCheck() {
        val (id, keys) = newLink.getAndSet(null) ?: return
        sync()
        val session = session(id)
        sessions.forEach { if (it !== session) it.dropLinkCheck() }
        if (session == null) { // Busy with an update.
            keys.wipe()
            LinkTest.current.compareAndSet(LinkTest.CHECKING, LinkTest.NO_ANSWER)
        } else {
            session.checkLink(keys)
        }
    }

    /** Brings the keyboard to this Mac. Does nothing for Linux, or if it is there already. */
    private fun useKeyboard(id: String?) {
        val session = session(id) ?: return
        if (!session.usesKeyboard || session.computer.address == null || keyboard?.address == session.computer.address) return
        if (sessions.any { it !== session && it.needsKeyboard }) return
        settings.keyboardMac = session.computer.id
        moveKeyboard()
    }

    private fun unlock(id: String?) {
        val session = session(id) ?: return
        sessions.forEach { if (it !== session) it.giveUp() }
        if (session !== keyboardOwner()) useKeyboard(id) // Usually on its way since the prompt appeared.
        session.unlock()
    }

    override fun onDestroy() {
        stopping = true
        if (Updater.host === this) Updater.host = null
        ComputerState.all.value = emptyMap()
        unregisterReceiver(phoneUnlocked)
        unregisterReceiver(bluetoothChanged)
        handler.post {
            handler.removeCallbacks(resumeLinks)
            sessions.forEach { it.close() }
            sessions = emptyList()
            stopKeyboard {
                EventLog.add(EventType.APP, "Stopped")
                thread.quitSafely()
            }
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun summary() = ComputerState.summary(ComputerState.all.value.values)

    private fun title() = ComputerState.title(computers(), ComputerState.all.value)

    override fun onStatusChanged() {
        if (stopping) return
        val status = summary()
        val title = title()
        if (shown == status to title) return
        shown = status to title
        notifications.notify(STATUS_ID, statusNotification(status, title))
    }

    override fun hideProblem(computer: Computer) = notifications.cancel(computer.id, REQUEST_ID)

    override fun showProblem(computer: Computer, problem: Problem) = notifications.notify(
        computer.id,
        REQUEST_ID,
        Notification.Builder(this, REQUESTS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(if (several && computer.name != null) "${computer.name}: ${problem.title}" else problem.title)
            .setContentText(
                "${problem.detail} ${if (problem.fix == Problem.Fix.TRY_AGAIN) "Tap to try again." else "Tap to open Unlatch."}",
            )
            .setContentIntent(if (problem.fix == Problem.Fix.TRY_AGAIN) openPrompt(computer.id) else openApp())
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setTimeoutAfter(MESSAGE_MS)
            .build(),
    )

    private fun statusNotification(status: Status, title: String) = Notification.Builder(this, STATUS_CHANNEL)
        .setSmallIcon(R.drawable.ic_notification)
        .setContentTitle(title)
        .setContentText(status.detail)
        .setContentIntent(openPrompt())
        .setOngoing(true)
        .build()

    private fun openApp() =
        PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)

    /** The identifier keeps Android from mixing up the intents of different computers. */
    private fun openPrompt(id: String? = null) = PendingIntent.getActivity(
        this, 1, Intent(this, PromptActivity::class.java).setIdentifier(id).putExtra(COMPUTER, id), PendingIntent.FLAG_IMMUTABLE,
    )

    companion object {
        const val ACTION_RECONNECT = "reconnect"
        const val ACTION_TRY_AGAIN = "tryAgain"
        const val ACTION_REFRESH = "refresh"
        private const val ACTION_CHECK_LINK = "checkLink"
        const val ACTION_UNLOCK = "unlock"
        const val ACTION_USE_KEYBOARD = "useKeyboard"

        /** Extra: which computer, by its id. */
        const val COMPUTER = "computer"
        private const val STATUS_CHANNEL = "status"
        private const val REQUESTS = "requests"
        private const val STATUS_ID = 1
        private const val REQUEST_ID = 2
        private const val MESSAGE_MS = 60_000L
        private const val UPDATE_WAIT_MS = 120_000L

        /** On its way to the service. Not in the intent, because Android keeps copies of those. */
        private val newLink = AtomicReference<Pair<String, LinkKeys>?>()

        /** Takes over [keys], and saves them once the computer has proved that they are right. See [LinkTest]. */
        fun checkLink(context: Context, id: String, keys: LinkKeys) {
            newLink.getAndSet(id to keys)?.second?.wipe()
            LinkTest.current.value = LinkTest.CHECKING
            start(context, ACTION_CHECK_LINK)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, UnlockService::class.java))
        }

        fun start(context: Context, action: String? = null, id: String? = null) {
            context.startForegroundService(Intent(context, UnlockService::class.java).setAction(action).putExtra(COMPUTER, id))
        }
    }
}
