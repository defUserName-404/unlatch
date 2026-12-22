package com.defusername.unlatch.unlock

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.os.CancellationSignal
import android.view.ContextThemeWrapper
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import com.defusername.unlatch.MainActivity
import com.defusername.unlatch.R
import com.defusername.unlatch.core.Computer
import com.defusername.unlatch.core.ComputerState
import com.defusername.unlatch.core.Settings
import com.defusername.unlatch.core.Status
import com.defusername.unlatch.security.Fingerprint

/**
 * Tap, touch the sensor, and the computer unlocks. Shown over whatever app is open, from the notification,
 * the Quick Settings tile or the app itself. If the computer cannot be unlocked now, opens the app instead.
 * With several locked, it starts with the one that [ComputerState.toUnlock] names and offers the others.
 */
class PromptActivity : Activity() {
    private val cancel = CancellationSignal()
    private val computers by lazy { Settings(this).computers }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val states = ComputerState.all.value
        val chosen = intent.getStringExtra(UnlockService.COMPUTER)
        val id = chosen ?: ComputerState.toUnlock(states, Settings(this).lastUnlocked)
        when (if (id == null) ComputerState.summary(states.values) else (states[id] ?: ComputerState.OFF).status) {
            Status.LOCKED -> ask(id, mayPick = chosen == null)
            Status.READY -> {
                Toast.makeText(this, "Your computer is already unlocked", Toast.LENGTH_SHORT).show()
                finish()
            }
            else -> {
                startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                finish()
            }
        }
    }

    private fun locked() = computers.filter { ComputerState.all.value[it.id]?.status == Status.LOCKED }

    private fun ask(id: String?, mayPick: Boolean) {
        val name = computers.firstOrNull { it.id == id }?.name.takeIf { computers.size > 1 } ?: "your computer"
        val other = ("Another computer" to ::pick).takeIf { mayPick && locked().size > 1 }
        // Moving the keyboard to another Mac takes a while, so begin before the finger is on the sensor.
        UnlockService.start(this, UnlockService.ACTION_USE_KEYBOARD, id)
        Fingerprint.ask(this, "Unlock $name", cancel, other) { ok ->
            if (ok) UnlockService.start(this, UnlockService.ACTION_UNLOCK, id)
            finish()
        }
    }

    private fun pick() {
        if (isFinishing || isDestroyed) return
        val locked = locked()
        val themed = ContextThemeWrapper(this, android.R.style.Theme_DeviceDefault_DayNight)
        val lines = object : ArrayAdapter<Computer>(themed, R.layout.picker_line, R.id.name, locked) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup) = super.getView(position, convertView, parent).apply {
                val computer = locked[position]
                findViewById<TextView>(R.id.name).text = computer.name ?: "Computer"
                findViewById<TextView>(R.id.kind).text = computer.platform.label
                findViewById<ImageView>(R.id.icon).setImageResource(computer.platform.icon)
            }
        }
        AlertDialog.Builder(themed)
            .setTitle("Unlock which computer?")
            .setAdapter(lines) { _, i -> ask(locked[i].id, mayPick = false) }
            .setNegativeButton("Cancel") { _, _ -> finish() }
            .setOnCancelListener { finish() }
            .show()
    }

    override fun onDestroy() {
        cancel.cancel()
        super.onDestroy()
    }
}
