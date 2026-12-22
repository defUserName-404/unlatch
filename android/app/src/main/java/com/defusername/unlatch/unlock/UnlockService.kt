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
import com.defusername.unlatch.core.EventType
import com.defusername.unlatch.core.LinkTest
import com.defusername.unlatch.core.Platform
import com.defusername.unlatch.core.Problem
import com.defusername.unlatch.core.Settings
import com.defusername.unlatch.core.Status
import com.defusername.unlatch.protocol.LinkKeys
import com.defusername.unlatch.protocol.MacMessage
import com.defusername.unlatch.protocol.Version
import com.defusername.unlatch.security.HelperAuth
import com.defusername.unlatch.security.LinkCheck
import com.defusername.unlatch.security.PasswordVault
import com.defusername.unlatch.security.UnlockPolicy
import com.defusername.unlatch.update.Updater
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Ties the computer, the safety rules, the vault and the keyboard together, on one thread. A Mac is
 * unlocked by typing the password. Linux is asked with a signed message, and uses no keyboard.
 */
class UnlockService : Service(), Updater.Host {
    private lateinit var thread: HandlerThread
    private lateinit var handler: Handler
    private lateinit var keyboard: HidKeyboard
    private lateinit var channel: MacChannel
    private lateinit var vault: PasswordVault
    private lateinit var adapter: BluetoothAdapter
    private lateinit var auth: HelperAuth
    @Volatile private var stopping = false
    private var updating = false
    private var switching = false
    private val policy = UnlockPolicy { UUID.randomUUID().toString() }
    private val linkCheck = LinkCheck { UUID.randomUUID().toString() }
    private val notifications by lazy { getSystemService(NotificationManager::class.java) }
    private var platform = Platform.MAC
    private var challenge: MacMessage.Challenge? = null
    private var macLocked = false
    /** The password was typed, or Linux was told to unlock. */
    private var typed = false
    private var unlocking = false
    private var greeted = false
    private var macVersion: Version? = null
    private val keyguard by lazy { getSystemService(KeyguardManager::class.java) }

    /** Only reconnects. Unlocking the phone never unlocks the computer by itself. */
    private val phoneUnlocked = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            handler.post(::connectAgain)
        }
    }

    private val bluetoothChanged = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            handler.post(::refreshStatus)
        }
    }

    private val checkResult = Runnable {
        unlocking = false
        if (macLocked || !channel.isConnected) {
            fail(
                when {
                    !typed -> Problem.NO_ANSWER
                    platform == Platform.LINUX -> Problem.NOT_OBEYED
                    else -> Problem.NOT_UNLOCKED
                },
            )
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
        platform = Settings(this).platform
        Status.current.value = if (usesKeyboard) Status.MAC_AWAY else Status.LINUX_AWAY
        startForeground(STATUS_ID, statusNotification())
        thread = HandlerThread("unlock").apply { start() }
        handler = Handler(thread.looper)
        val settings = Settings(this)
        vault = PasswordVault(this, settings.current)
        auth = HelperAuth(settings.current)
        adapter = getSystemService(BluetoothManager::class.java).adapter
        createLinks(settings)
        registerReceiver(phoneUnlocked, IntentFilter(Intent.ACTION_USER_PRESENT))
        registerReceiver(bluetoothChanged, IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED))
        if (!bluetoothAllowed()) { // Taken away in the phone's settings. Opening the app asks for it again.
            EventLog.add(EventType.PROBLEM, "Bluetooth is not allowed")
            stopSelf()
            return
        }
        Updater.host = this
        handler.post { startLinks() }
        EventLog.add(EventType.APP, "Started")
    }

    private val usesKeyboard get() = platform == Platform.MAC

    private fun createLinks(settings: Settings) {
        platform = settings.platform
        keyboard = HidKeyboard(this, adapter, handler, settings::computer, ::onKeyboardChanged)
        channel = MacChannel(adapter, handler, settings::computer, if (usesKeyboard) CALL_MAX_MS else CALL_FAR_MAX_MS, ::onLine, ::onChannelChanged)
    }

    private fun startLinks() {
        if (usesKeyboard) keyboard.start()
        channel.start()
        if (!usesKeyboard) channel.setComputerNear(true) // Nothing else tells when it is near.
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
        unlocking = false
        handler.removeCallbacks(resumeLinks) // Left over from an earlier try; it must not end this one.
        refreshStatus()
        channel.stop()
        keyboard.stop(done)
        handler.postDelayed(resumeLinks, UPDATE_WAIT_MS)
    }

    /** Another kind of computer was chosen, which needs the keyboard when this one did not, or the other way round. */
    private fun changePlatform() {
        if (updating || switching) return // The settings are read again when that is done.
        switching = true
        handler.removeCallbacks(checkResult)
        unlocking = false
        typed = false
        macLocked = false
        channel.stop()
        refreshStatus()
        keyboard.stop {
            switching = false
            if (stopping || updating) return@stop // An update makes new links itself.
            createLinks(Settings(this))
            startLinks()
        }
    }

    private val resumeLinks = Runnable {
        if (!updating || stopping) return@Runnable
        updating = false
        Updater.gaveUp()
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
            ACTION_RECONNECT -> handler.post(::reconnect)
            ACTION_TRY_AGAIN -> handler.post(::connectAgain)
            ACTION_REFRESH -> handler.post(::refreshStatus)
            ACTION_CHECK_LINK -> handler.post(::startLinkCheck)
            ACTION_UNLOCK -> handler.post(::askMac)
        }
        return START_STICKY
    }

    private fun reconnect() {
        if (Settings(this).platform != platform) {
            changePlatform()
            return
        }
        channel.close()
        if (usesKeyboard) keyboard.connectNow() else channel.setComputerNear(true)
    }

    override fun onDestroy() {
        stopping = true
        if (Updater.host === this) Updater.host = null
        Status.current.value = Status.OFF
        Status.macVersion.value = null
        Problem.current.value = null
        unregisterReceiver(phoneUnlocked)
        unregisterReceiver(bluetoothChanged)
        channel.stop()
        handler.removeCallbacksAndMessages(null)
        handler.post {
            endLinkCheck(LinkTest.NO_ANSWER)
            keyboard.stop {
                EventLog.add(EventType.APP, "Stopped")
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
            is MacMessage.AppVersion -> onMacVersion(message.version)
            is MacMessage.Challenge -> challenge = message
            null -> EventLog.add(EventType.PROBLEM, "Ignored an unknown message from the computer")
        }
    }

    private fun startLinkCheck() {
        linkCheck.start(newLinkKeys.getAndSet(null) ?: return)
        handler.removeCallbacks(linkNotAnswered)
        handler.postDelayed(linkNotAnswered, LINK_WAIT_MS)
        if (channel.isConnected && greeted) askForProof() else connectAgain() // Then asks as soon as the computer speaks.
    }

    /** The computer answers this whether it is locked or not. */
    private fun askForProof() {
        linkCheck.question()?.let { channel.send("CHECK $it") }
    }

    private val linkNotAnswered = Runnable { endLinkCheck(LinkTest.NO_ANSWER) }

    private fun endLinkCheck(result: LinkTest) {
        handler.removeCallbacks(linkNotAnswered)
        linkCheck.stop()
        // Not if the user has left the screen in the meantime.
        if (LinkTest.current.compareAndSet(LinkTest.CHECKING, result)) {
            val type = if (result == LinkTest.RIGHT) EventType.APP else EventType.PROBLEM
            EventLog.add(type, "Link code: ${result.name.lowercase().replace('_', ' ')}")
        }
    }

    private fun onProof(reply: MacMessage.Reply) {
        val keys = linkCheck.provenKeys(reply)
        val saved = keys != null && LinkTest.current.value == LinkTest.CHECKING && auth.link(keys, platform)
        endLinkCheck(if (saved) LinkTest.RIGHT else if (keys != null) LinkTest.NOT_SAVED else LinkTest.WRONG)
        refreshStatus()
    }

    private fun onReply(reply: MacMessage.Reply) {
        if (linkCheck.isAnswer(reply)) {
            onProof(reply)
            return
        }
        if (!policy.isAnswer(reply)) return
        if (!auth.isGenuine(reply)) {
            EventLog.add(EventType.PROBLEM, "Refused a reply without the right link code")
            fail(Problem.LINK_CHANGED)
            return
        }
        if (!policy.mayType(reply, now())) return
        if (usesKeyboard) typeNow() else tellToUnlock(reply)
    }

    /** Without waiting for the next regular try. */
    private fun connectAgain() {
        if (updating || switching) return
        if (usesKeyboard && !keyboard.isConnected) keyboard.connectNow() else if (!channel.isConnected) channel.setComputerNear(true)
    }

    private fun onChannelChanged() {
        greeted = false
        challenge = null
        macVersion = null // Every connection starts with the version, unless the computer has one too old to say it.
        Status.macVersion.value = null
        refreshStatus()
    }

    /** Not signed, so it may stop an unlock and start a look at GitHub, but never allow anything. */
    private fun onMacVersion(version: Version) {
        macVersion = version
        Status.macVersion.value = version.toString()
        Updater.macHas(applicationContext, version)
        refreshStatus()
        // Nothing works until this phone has the update, so do not wait for the Mac to be unlocked.
        if (Status.current.value == Status.PHONE_TOO_OLD) Updater.updateIfDue(applicationContext)
    }

    private fun macWorksWithThis() = macVersion?.worksWith(Updater.current) ?: true

    private fun onKeyboardChanged() {
        channel.setComputerNear(keyboard.isConnected)
        refreshStatus()
    }

    private fun refreshStatus() {
        if (stopping) return // A late update would bring the notification back after Stop.
        val status = when {
            updating -> Status.UPDATING
            !adapter.isEnabled -> Status.BLUETOOTH_OFF
            !usesKeyboard && !channel.isConnected -> Status.LINUX_AWAY
            usesKeyboard && keyboard.isStuck -> Status.BLUETOOTH_STUCK
            usesKeyboard && !keyboard.isConnected -> Status.MAC_AWAY
            !channel.isConnected -> Status.HELPER_AWAY
            !macWorksWithThis() -> if (macVersion!! > Updater.current) Status.PHONE_TOO_OLD else Status.MAC_TOO_OLD
            !auth.isLinked(platform) -> Status.NOT_LINKED
            usesKeyboard && !vault.hasPassword() -> Status.NO_PASSWORD
            macLocked && unlocking -> Status.UNLOCKING
            macLocked -> Status.LOCKED
            else -> Status.READY
        }
        // The status now says something more useful than the last failure does.
        if (status !in Status.KEEPS_PROBLEM) Problem.current.value = null
        val before = Status.current.value
        if (status == before) return
        Status.current.value = status
        val unlocked = status == Status.READY && (before == Status.LOCKED || before == Status.UNLOCKING)
        if (unlocked) EventLog.add(EventType.UNLOCK, "Computer unlocked") else EventLog.add(status.type, status.title)
        notifications.notify(STATUS_ID, statusNotification())
    }

    private fun onMacState(locked: Boolean) {
        if (!greeted) { // Not right after connecting: hearing from the computer shows that it is listening.
            greeted = true
            if (!Updater.current.isDevelopment) channel.send(MacMessage.version(Updater.current))
            askForProof()
        }
        macLocked = locked
        if (!locked) {
            unlocking = false
            if (typed) Settings(this).run { if (firstTry) firstTry = false }
            typed = false
            handler.removeCallbacks(checkResult)
            notifications.cancel(REQUEST_ID)
            Updater.updateIfDue(applicationContext)
        }
        refreshStatus()
    }

    /** Step 1, after a fingerprint: ask the computer to wake up and confirm that it is locked right now. */
    private fun askMac() {
        if (keyguard.isDeviceLocked) return
        if (!macWorksWithThis()) return // The status says which app needs an update.
        typed = false
        challenge = null
        unlocking = true
        Problem.current.value = null
        refreshStatus()
        notifications.cancel(REQUEST_ID)
        handler.removeCallbacks(checkResult)
        handler.postDelayed(checkResult, RESULT_WAIT_MS)
        if (!channel.send("CHECK ${policy.fingerprintGiven(now())}")) fail(Problem.NO_ANSWER)
    }

    /** Step 2 on Linux: it has just confirmed, and said what to sign. */
    private fun tellToUnlock(reply: MacMessage.Reply) {
        if (keyguard.isDeviceLocked) return
        val asked = challenge?.takeIf { it.nonce == reply.nonce }
        challenge = null
        if (asked == null) {
            fail(Problem.NO_ANSWER)
            return
        }
        when (val result = auth.signUnlock(asked)) {
            is HelperAuth.Result.Signed -> {
                typed = channel.send(MacMessage.unlock(asked.nonce, result.signature))
                if (typed) EventLog.add(EventType.UNLOCK, "Told the computer to unlock") else fail(Problem.NO_ANSWER)
            }
            HelperAuth.Result.Closed -> fail(Problem.EXPIRED)
            HelperAuth.Result.Broken -> fail(Problem.LINK_LOST)
        }
    }

    /** Step 2 on a Mac: it has just confirmed. */
    private fun typeNow() {
        if (keyguard.isDeviceLocked) return
        if (keyboard.capsLockOn) {
            fail(Problem.CAPS_LOCK)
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
                if (sent) EventLog.add(EventType.UNLOCK, "Password typed")
                else EventLog.add(EventType.PROBLEM, "Typing failed partway, Enter not pressed")
            }
            PasswordVault.Result.Closed -> fail(Problem.EXPIRED)
            PasswordVault.Result.Missing -> fail(Problem.NO_PASSWORD)
            PasswordVault.Result.Broken -> fail(Problem.PASSWORD_LOST)
        }
    }

    /** Ends this attempt with one message, so a later "did not unlock" cannot replace it. */
    private fun fail(problem: Problem) {
        handler.removeCallbacks(checkResult)
        unlocking = false
        typed = false
        EventLog.add(EventType.PROBLEM, problem.title)
        notifyUser(problem)
        refreshStatus()
        val status = Status.current.value
        if (status in Status.KEEPS_PROBLEM) Problem.current.value = problem
    }

    private fun notifyUser(problem: Problem) = notifications.notify(
        REQUEST_ID,
        Notification.Builder(this, REQUESTS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(problem.title)
            .setContentText(
                "${problem.detail} ${if (problem.fix == Problem.Fix.TRY_AGAIN) "Tap to try again." else "Tap to open Unlatch."}",
            )
            .setContentIntent(if (problem.fix == Problem.Fix.TRY_AGAIN) openPrompt() else openApp())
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
        const val ACTION_TRY_AGAIN = "tryAgain"
        const val ACTION_REFRESH = "refresh"
        private const val ACTION_CHECK_LINK = "checkLink"
        const val ACTION_UNLOCK = "unlock"
        private const val STATUS_CHANNEL = "status"
        private const val REQUESTS = "requests"
        private const val STATUS_ID = 1
        private const val REQUEST_ID = 2
        private const val RESULT_WAIT_MS = 10_000L
        private const val LINK_WAIT_MS = 12_000L
        private const val MESSAGE_MS = 60_000L
        private const val UPDATE_WAIT_MS = 120_000L
        private const val CALL_MAX_MS = 60_000L

        /** Without a keyboard link to say that the computer is near, most calls reach nobody. Saves battery. */
        private const val CALL_FAR_MAX_MS = 300_000L

        /** On its way to the service. Not in the intent, because Android keeps copies of those. */
        private val newLinkKeys = AtomicReference<LinkKeys?>()

        /** Takes over [keys], and saves them once the computer has proved that they are right. See [LinkTest]. */
        fun checkLink(context: Context, keys: LinkKeys) {
            newLinkKeys.getAndSet(keys)?.wipe()
            LinkTest.current.value = LinkTest.CHECKING
            start(context, ACTION_CHECK_LINK)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, UnlockService::class.java))
        }

        fun start(context: Context, action: String? = null) {
            context.startForegroundService(Intent(context, UnlockService::class.java).setAction(action))
        }
    }
}
