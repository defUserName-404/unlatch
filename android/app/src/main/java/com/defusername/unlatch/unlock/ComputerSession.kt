package com.defusername.unlatch.unlock

import android.app.KeyguardManager
import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.os.Handler
import android.os.SystemClock
import com.defusername.unlatch.bluetooth.HidKeyboard
import com.defusername.unlatch.bluetooth.MacChannel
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
import com.defusername.unlatch.protocol.MacMessage
import com.defusername.unlatch.protocol.Version
import com.defusername.unlatch.security.HelperAuth
import com.defusername.unlatch.security.LinkCheck
import com.defusername.unlatch.security.PasswordVault
import com.defusername.unlatch.security.UnlockPolicy
import com.defusername.unlatch.update.Updater
import java.util.UUID
import kotlinx.coroutines.flow.update

/**
 * The connection to one computer, and unlocking it. A Mac is unlocked by typing the password. Linux is
 * asked with a signed message, and uses no keyboard. Everything runs on [Shared.handler].
 */
class ComputerSession(val computer: Computer, private val shared: Shared) {
    /** What all computers have in common. */
    interface Shared {
        val context: Context
        val handler: Handler
        val adapter: BluetoothAdapter

        /** One for all, so that a fingerprint unlocks one computer only. */
        val policy: UnlockPolicy

        /** Android can be the keyboard of one computer at a time. Null while no Mac needs it. */
        val keyboard: HidKeyboard?
        val stopping: Boolean

        /** There is more than one computer, so say which one is meant. */
        val several: Boolean

        /** There is more than one Mac, so the keyboard may be with another one. */
        val severalMacs: Boolean

        /** The Mac that has the keyboard, or that it is on its way to. */
        fun ownsKeyboard(session: ComputerSession): Boolean
        fun onStatusChanged()
        fun showProblem(computer: Computer, problem: Problem)
        fun hideProblem(computer: Computer)
    }

    private val context = shared.context
    private val handler = shared.handler
    private val policy = shared.policy
    private val vault = PasswordVault(context, computer)
    private val auth = HelperAuth(computer)
    private val linkCheck = LinkCheck { UUID.randomUUID().toString() }
    private val keyguard = context.getSystemService(KeyguardManager::class.java)
    val usesKeyboard = computer.platform == Platform.MAC
    private val channel = MacChannel(
        shared.adapter, handler, computer.address,
        { line -> if (!closed) onLine(line) }, { if (!closed) onChannelChanged() }, ::log,
    )

    private var closed = false
    private var status = Status.away(computer.platform)
    private var checkingLink = false
    private var challenge: MacMessage.Challenge? = null
    private var locked = false

    /** The password was typed, or Linux was told to unlock. */
    private var typed = false
    private var unlocking = false
    private var awaitingKeyboard = false
    private var greeted = false
    private var version: Version? = null

    private val hasKeyboard get() = computer.address != null && shared.keyboard?.address == computer.address

    /** An unlock is under way and nothing was typed yet, so the keyboard must stay. */
    val needsKeyboard get() = usesKeyboard && unlocking && !typed

    private val checkResult = Runnable {
        unlocking = false
        if (locked || !channel.isConnected) {
            fail(
                when {
                    !typed -> Problem.NO_ANSWER
                    usesKeyboard -> Problem.NOT_UNLOCKED
                    else -> Problem.NOT_OBEYED
                },
            )
        }
    }

    /** False if [other] is reached in another way, and so needs a session of its own. */
    fun isFor(other: Computer) =
        other.id == computer.id && other.address == computer.address && other.platform == computer.platform

    fun start() {
        channel.start()
        call()
        refresh()
    }

    /** For good: a closed session does nothing more. */
    fun close(last: Status? = null) {
        if (closed) return
        stopTimers()
        endLinkCheck(LinkTest.NO_ANSWER)
        unlocking = false
        if (last != null) show(last)
        closed = true
        channel.stop()
    }

    /** Starts over, even if there seems to be a connection. The keyboard is not touched. */
    fun reconnect() {
        channel.close()
        call()
    }

    /**
     * Having the keyboard shows that a Mac is awake and near. The only Mac is called just then. With several, the
     * others have no keyboard to tell, and are called anyway, as Linux is, to know whether they are locked.
     */
    private fun call() =
        if (usesKeyboard && (hasKeyboard || !shared.severalMacs)) channel.setComputerNear(hasKeyboard) else channel.callAnyway()

    /** Without waiting for the next regular try. */
    fun connectAgain() {
        if (usesKeyboard && !hasKeyboard && shared.ownsKeyboard(this)) shared.keyboard?.connectNow()
        if (!channel.isConnected) call()
    }

    fun onKeyboardChanged() {
        if (usesKeyboard) call()
        if (awaitingKeyboard && hasKeyboard) askWhenSettled()
        refresh()
    }

    private fun onChannelChanged() {
        greeted = false
        challenge = null
        version = null // Every connection starts with the version, unless the computer has one too old to say it.
        refresh()
    }

    private fun onLine(line: String) {
        when (val message = MacMessage.parse(line)) {
            is MacMessage.State -> onState(message.locked)
            is MacMessage.Reply -> onReply(message)
            is MacMessage.AppVersion -> onVersion(message.version)
            is MacMessage.Challenge -> challenge = message
            is MacMessage.Linked -> if (linkCheck.isMine(message.nonce)) onProof(linkCheck.provenKeys(message))
            is MacMessage.Refused -> if (linkCheck.isMine(message.nonce)) onProof(null)
            null -> log(EventType.PROBLEM, "Ignored an unknown message from the computer")
        }
    }

    /** Takes over [keys]. */
    fun checkLink(keys: LinkKeys) {
        dropLinkCheck()
        checkingLink = true
        val public = if (usesKeyboard) null else auth.newKey()
        if (!usesKeyboard && public == null) {
            keys.wipe()
            endLinkCheck(LinkTest.NOT_SAVED)
            return
        }
        linkCheck.start(keys, public)
        handler.removeCallbacks(linkNotAnswered)
        handler.postDelayed(linkNotAnswered, LINK_WAIT_MS)
        if (channel.isConnected && greeted) askForProof() else connectAgain() // Then asks as soon as the computer speaks.
    }

    /** Another check has taken its place, so this one has no result to show. */
    fun dropLinkCheck() {
        if (!checkingLink) return
        handler.removeCallbacks(linkNotAnswered)
        linkCheck.stop()
        checkingLink = false
        if (!usesKeyboard) auth.dropNewKey() // Does nothing once it is kept.
    }

    /** The computer answers this whether it is locked or not. */
    private fun askForProof() {
        linkCheck.question()?.let(channel::send)
    }

    private val linkNotAnswered = Runnable { endLinkCheck(LinkTest.NO_ANSWER) }

    private fun endLinkCheck(result: LinkTest) {
        if (!checkingLink) return
        dropLinkCheck()
        // Not if the user has left the screen in the meantime.
        if (LinkTest.current.compareAndSet(LinkTest.CHECKING, result)) {
            val type = if (result == LinkTest.RIGHT) EventType.APP else EventType.PROBLEM
            log(type, "Link code: ${result.name.lowercase().replace('_', ' ')}")
        }
    }

    /** Linux has the new key by now, so that one is kept even if the user has left the screen. */
    private fun onProof(keys: LinkKeys?) {
        val saved = keys != null &&
            if (usesKeyboard) LinkTest.current.value == LinkTest.CHECKING && auth.link(keys) else auth.keepNewKey(keys)
        endLinkCheck(if (saved) LinkTest.RIGHT else if (keys != null) LinkTest.NOT_SAVED else LinkTest.WRONG)
        refresh()
    }

    private fun onReply(reply: MacMessage.Reply) {
        if (linkCheck.isAnswer(reply)) {
            onProof(linkCheck.provenKeys(reply))
            return
        }
        val address = computer.address ?: return
        if (!policy.isAnswer(address, reply)) return
        if (!auth.isGenuine(reply)) {
            log(EventType.PROBLEM, "Refused a reply without the right link code")
            fail(Problem.LINK_CHANGED)
            return
        }
        if (!policy.mayType(address, reply, now())) return
        if (usesKeyboard) typeNow() else tellToUnlock(reply)
    }

    /** Not signed, so it may stop an unlock and start a look at GitHub, but never allow anything. */
    private fun onVersion(new: Version) {
        version = new
        Updater.macHas(context, new)
        refresh()
        // Nothing works until this phone has the update, so do not wait for the computer to be unlocked.
        if (status == Status.PHONE_TOO_OLD) Updater.updateIfDue(context)
    }

    private fun worksWithThis() = version?.worksWith(Updater.current) ?: true

    fun refresh() {
        if (closed || shared.stopping) return // A late update would bring the notification back after Stop.
        show(
            when {
                !shared.adapter.isEnabled -> Status.BLUETOOTH_OFF
                !usesKeyboard && !channel.isConnected -> Status.LINUX_AWAY
                usesKeyboard && shared.keyboard?.isStuck == true -> Status.BLUETOOTH_STUCK
                usesKeyboard && !hasKeyboard && !(shared.severalMacs && channel.isConnected) -> Status.MAC_AWAY
                !channel.isConnected -> Status.HELPER_AWAY
                !worksWithThis() -> if (version!! > Updater.current) Status.PHONE_TOO_OLD else Status.MAC_TOO_OLD
                !auth.isLinked(computer.platform) -> Status.NOT_LINKED
                usesKeyboard && !vault.hasPassword() -> Status.NO_PASSWORD
                locked && unlocking -> Status.UNLOCKING
                locked -> Status.LOCKED
                else -> Status.READY
            },
        )
    }

    private fun show(new: Status) {
        ComputerState.all.update { all ->
            // Otherwise the status says something more useful than the last failure does.
            val problem = all[computer.id]?.problem.takeIf { new in Status.KEEPS_PROBLEM }
            all + (computer.id to ComputerState(new, problem, version?.toString(), hasKeyboard))
        }
        val before = status
        if (new == before) return
        status = new
        val unlocked = new == Status.READY && (before == Status.LOCKED || before == Status.UNLOCKING)
        if (unlocked) log(EventType.UNLOCK, "Computer unlocked") else log(new.type, new.title)
        shared.onStatusChanged()
    }

    private fun onState(nowLocked: Boolean) {
        if (!greeted) { // Not right after connecting: hearing from the computer shows that it is listening.
            greeted = true
            if (!Updater.current.isDevelopment) channel.send(MacMessage.version(Updater.current))
            askForProof()
        }
        locked = nowLocked
        if (!nowLocked) {
            unlocking = false
            if (typed) Settings(context).unlocked(computer.id)
            typed = false
            stopTimers()
            shared.hideProblem(computer)
            Updater.updateIfDue(context)
        }
        refresh()
    }

    /** After a fingerprint. If the keyboard is still with another Mac, or has just arrived, first waits for it. */
    fun unlock() {
        val address = computer.address ?: return
        if (keyguard.isDeviceLocked) return
        if (!worksWithThis()) return // The status says which app needs an update.
        typed = false
        challenge = null
        unlocking = true
        ComputerState.clearProblem(computer.id)
        refresh()
        shared.hideProblem(computer)
        stopTimers()
        if (!usesKeyboard || (hasKeyboard && shared.keyboard?.isSettled == true)) {
            ask(address)
            return
        }
        policy.awaitKeyboard(address, now())
        awaitingKeyboard = true
        handler.postDelayed(noKeyboard, UnlockPolicy.KEYBOARD_WINDOW_MS)
        if (hasKeyboard) askWhenSettled()
    }

    private val noKeyboard = Runnable { fail(Problem.NO_KEYBOARD) }

    private fun askWhenSettled() {
        handler.removeCallbacks(settled)
        handler.postDelayed(settled, HidKeyboard.SETTLE_MS)
    }

    private val settled = Runnable {
        val address = computer.address
        // If it is gone again, this waits for the next time, or until the time is up.
        if (address == null || !awaitingKeyboard || !policy.keyboardArrived(shared.keyboard?.address, now())) return@Runnable
        stopTimers()
        if (keyguard.isDeviceLocked) giveUp() else ask(address)
    }

    /** Step 1: ask the computer to wake up and confirm that it is locked right now. */
    private fun ask(address: String) {
        handler.postDelayed(checkResult, RESULT_WAIT_MS)
        if (!channel.send(MacMessage.check(policy.fingerprintGiven(address, now())))) fail(Problem.NO_ANSWER)
    }

    private fun stopTimers() {
        awaitingKeyboard = false
        handler.removeCallbacks(checkResult)
        handler.removeCallbacks(noKeyboard)
        handler.removeCallbacks(settled)
    }

    /** The user went on to unlock another computer, before this one answered. */
    fun giveUp() {
        if (!unlocking || typed) return
        stopTimers()
        unlocking = false
        refresh()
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
                if (typed) log(EventType.UNLOCK, "Told the computer to unlock") else fail(Problem.NO_ANSWER)
            }
            // The fingerprint is only seconds old here, so it has not expired. After a new one was added, some Android
            // versions say only that the key is closed, and it never opens again.
            HelperAuth.Result.Closed, HelperAuth.Result.Broken -> fail(Problem.LINK_LOST)
        }
    }

    /** Step 2 on a Mac: it has just confirmed. */
    private fun typeNow() {
        if (keyguard.isDeviceLocked) return
        val keyboard = shared.keyboard
        // Also checked right before typing: this password must not end up in another Mac.
        if (keyboard == null || !policy.isRightKeyboard(keyboard.address)) {
            fail(Problem.NO_ANSWER)
            return
        }
        if (keyboard.capsLockOn) {
            fail(Problem.CAPS_LOCK)
            return
        }
        when (val result = vault.open()) {
            is PasswordVault.Result.Open -> {
                val sent = try {
                    policy.isRightKeyboard(keyboard.address) && keyboard.typePassword(result.password)
                } finally {
                    result.password.fill(0)
                }
                typed = true
                if (sent) log(EventType.UNLOCK, "Password typed")
                else log(EventType.PROBLEM, "Typing failed partway, Enter not pressed")
            }
            PasswordVault.Result.Closed -> fail(Problem.EXPIRED)
            PasswordVault.Result.Missing -> fail(Problem.NO_PASSWORD)
            PasswordVault.Result.Broken -> fail(Problem.PASSWORD_LOST)
        }
    }

    /** Ends this attempt with one message, so a later "did not unlock" cannot replace it. */
    private fun fail(problem: Problem) {
        stopTimers()
        unlocking = false
        typed = false
        log(EventType.PROBLEM, problem.title)
        shared.showProblem(computer, problem)
        refresh()
        if (status !in Status.KEEPS_PROBLEM) return
        ComputerState.all.update { all -> all[computer.id]?.let { all + (computer.id to it.copy(problem = problem)) } ?: all }
    }

    private fun log(type: EventType, text: String) =
        EventLog.add(type, if (shared.several && computer.name != null) "${computer.name}: $text" else text)

    private fun now() = SystemClock.elapsedRealtime()

    private companion object {
        const val RESULT_WAIT_MS = 10_000L
        const val LINK_WAIT_MS = 12_000L
    }
}
