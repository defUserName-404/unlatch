package com.defusername.unlatch.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothSocket
import android.os.Handler
import com.defusername.unlatch.core.EventType
import java.io.IOException
import java.util.UUID
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * Text lines to and from Unlatch on the computer, a Mac or Linux, over the encrypted link made by Bluetooth pairing.
 * The phone calls one computer, the one at [address]; see PhoneLink.swift for why the Mac cannot call.
 */
@SuppressLint("MissingPermission") // UnlockService starts this only after permission is granted.
class MacChannel(
    private val adapter: BluetoothAdapter,
    private val handler: Handler,
    private val address: String?,
    private val onLine: (String) -> Unit,
    private val onChange: () -> Unit,
    private val log: (EventType, String) -> Unit,
) {
    private val callNow = Semaphore(0)
    @Volatile private var running = false
    @Volatile private var mayCall = false

    /** The longest pause between calls. Unlocking the phone also makes it call. */
    @Volatile private var retryMaxMs = CALL_FAR_MAX_MS
    @Volatile private var socket: BluetoothSocket? = null
    @Volatile private var open = false

    /** The computer has said something on this link. Until then it may be that nobody is there. */
    @Volatile private var heard = false

    val isConnected get() = open && heard

    fun start() {
        running = true
        thread(name = "mac-channel", isDaemon = true) {
            var wait = RETRY_MIN_MS
            while (running) {
                if (mayCall && address != null && callOnce(address)) wait = RETRY_MIN_MS
                if (callNow.tryAcquire(wait, TimeUnit.MILLISECONDS)) {
                    callNow.drainPermits()
                    wait = RETRY_MIN_MS
                } else {
                    wait = (wait * 2).coerceAtMost(retryMaxMs)
                }
            }
        }
    }

    /** For a Mac, only while the keyboard link is up: then it is awake and near, so calling is cheap. */
    fun setComputerNear(near: Boolean) {
        retryMaxMs = if (near) CALL_MAX_MS else CALL_FAR_MAX_MS
        mayCall = near
        if (near) callNow.release()
    }

    /** Nothing tells whether it is near, so most calls reach nobody. Fewer of them save battery. */
    fun callAnyway() {
        retryMaxMs = CALL_FAR_MAX_MS
        mayCall = true
        callNow.release()
    }

    fun stop() {
        running = false
        callNow.release()
        close()
    }

    /** Drops the link. The next call makes a new one. */
    fun close() {
        try { socket?.close() } catch (_: IOException) {}
    }

    fun send(line: String): Boolean = try {
        if (open) socket?.outputStream?.write("$line\n".toByteArray())
        open
    } catch (_: IOException) {
        false
    }

    /**
     * The computer speaks as soon as a link opens. macOS 27 can take a call without passing it to Unlatch: the link
     * then stays open and silent for good, so it is dropped, and the next call looks the service up again.
     *
     * Returns true if the helper said something, after that link has ended. Linux hangs up at once on a phone that is not
     * linked, and should not be called every few seconds then.
     */
    private fun callOnce(address: String): Boolean {
        var hangUp: Runnable? = null
        heard = false
        try {
            // The "secure" kind: Android requires a paired device and an encrypted link.
            adapter.getRemoteDevice(address).createRfcommSocketToServiceRecord(SERVICE).use {
                socket = it
                synchronized(CALLING) { it.connect() }
                open = true
                val giveUp = Runnable { if (!heard) close() }
                hangUp = giveUp
                handler.postDelayed(giveUp, GREETING_MS)
                it.inputStream.bufferedReader().forEachLine { line ->
                    if (!heard) {
                        heard = true
                        handler.post { log(EventType.CONNECTION, "Unlatch on the computer connected"); onChange() }
                    }
                    handler.post { onLine(line) }
                }
            }
        } catch (_: IOException) {
            // The helper is not running, or the link dropped. The loop tries again.
        } finally {
            hangUp?.let(handler::removeCallbacks)
            socket = null
            open = false
            if (heard) handler.post { log(EventType.CONNECTION, "Unlatch on the computer disconnected"); onChange() }
        }
        return heard
    }

    private companion object {
        const val RETRY_MIN_MS = 3_000L
        const val GREETING_MS = 10_000L
        const val CALL_MAX_MS = 60_000L
        const val CALL_FAR_MAX_MS = 300_000L

        /** Computers are called one after the other: calling is slow, and Android does not do it well twice at once. */
        val CALLING = Any()
        val SERVICE: UUID = UUID.fromString("B44E88F0-5B36-46DE-A641-AF11D3086608")
    }
}
