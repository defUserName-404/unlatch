package com.defusername.unlatch.ui.home

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.defusername.unlatch.core.Status
import com.defusername.unlatch.ui.components.Group
import com.defusername.unlatch.ui.components.LatchMark
import com.defusername.unlatch.ui.components.Line
import com.defusername.unlatch.ui.components.Page
import com.defusername.unlatch.ui.setup.Computer

/** Everything the home screen needs to know about setup. */
data class Setup(
    val bluetoothAllowed: Boolean = false,
    val computer: String? = null,
    val linked: Boolean = false,
    val passwordSaved: Boolean = false,
    val enabled: Boolean = true,
) {
    val done get() = listOf(bluetoothAllowed, computer != null, linked, passwordSaved).count { it }
    val complete get() = done == STEPS

    companion object { const val STEPS = 4 }
}

interface HomeActions {
    fun allowBluetooth()
    fun chooseComputer()
    fun enterCode()
    fun savePassword()
    fun showActivity()
    fun update()
    fun setEnabled(on: Boolean)
    fun unlockMac()
    fun turnBluetoothOn()
    fun openBluetoothSettings()
}

@Composable
fun HomeScreen(setup: Setup, status: Status, update: String, actions: HomeActions) = Page {
    if (setup.complete) {
        StatusPanel(status.title, status.detail, if (status == Status.READY || status == Status.LOCKED) 3 else if (status == Status.OFF) 0 else 1) {
            when (status) {
                Status.LOCKED -> PanelButton("Unlock my Mac", actions::unlockMac)
                Status.BLUETOOTH_OFF -> PanelButton("Turn on Bluetooth", actions::turnBluetoothOn)
                Status.BLUETOOTH_STUCK -> PanelButton("Open Bluetooth settings", actions::openBluetoothSettings)
                else -> Unit
            }
        }
        Spacer(Modifier.height(16.dp))
        Group {
            Line("Unlock my Mac", if (setup.enabled) "On" else "Off") { Switch(setup.enabled, actions::setEnabled) }
        }
        Spacer(Modifier.height(16.dp))
        Group {
            Line("Computer", setup.computer, actions::chooseComputer)
            Rule()
            Line("Mac password", "Saved. Tap to replace or delete", actions::savePassword)
            Rule()
            Line("Link code", "Saved. Tap to scan a new one", actions::enterCode)
            Rule()
            Line("Activity", "What Unlatch did recently", actions::showActivity)
            Rule()
            Line("Updates", update, actions::update)
        }
    } else {
        StatusPanel("Set up Unlatch", "${setup.done} of ${Setup.STEPS} done. Your password never leaves this phone except to be typed on your Mac.", setup.done)
        Spacer(Modifier.height(16.dp))
        Group {
            Step(1, setup, "Allow Bluetooth", "So this phone can act as a keyboard", setup.bluetoothAllowed, actions::allowBluetooth)
            Rule()
            Step(2, setup, "Choose your Mac", setup.computer ?: "The only computer it will type to", setup.computer != null, actions::chooseComputer)
            Rule()
            Step(3, setup, "Link to your Mac", "Scan or type the code it shows", setup.linked, actions::enterCode)
            Rule()
            Step(4, setup, "Save your Mac password", "Locked behind your fingerprint", setup.passwordSaved, actions::savePassword)
        }
        if (setup.bluetoothAllowed) {
            Spacer(Modifier.height(16.dp))
            Group {
                Line("Activity", "What Unlatch did recently", actions::showActivity)
                Rule()
                Line("Updates", update, actions::update)
            }
        }
    }
}

/** The one dark surface on the screen, in both themes: the state at a glance. */
@Composable
private fun StatusPanel(title: String, detail: String, lit: Int, action: @Composable () -> Unit = {}) {
    val ridges by animateFloatAsState(lit.toFloat(), tween(700), label = "ridges")
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp), color = Panel, contentColor = Color.White) {
        Column(Modifier.padding(24.dp)) {
            LatchMark(ridges, on = Brass, off = Color.White.copy(alpha = 0.16f), keyhole = Color.White, modifier = Modifier.size(112.dp))
            Column(Modifier.padding(top = 20.dp).semantics { liveRegion = LiveRegionMode.Polite }) {
                Text(title, style = MaterialTheme.typography.displaySmall)
                Text(
                    detail,
                    Modifier.padding(top = 6.dp),
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color.White.copy(alpha = 0.82f),
                )
            }
            action()
        }
    }
}

@Composable
private fun PanelButton(label: String, onClick: () -> Unit) = Button(
    onClick,
    Modifier.padding(top = 20.dp),
    shape = RoundedCornerShape(14.dp),
    colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = Brass, contentColor = Color(0xFF2A1F00)),
) { Text(label) }

/** Only the next step can be tapped, plus finished ones to correct them. */
@Composable
private fun Step(number: Int, setup: Setup, title: String, detail: String, done: Boolean, onClick: () -> Unit) {
    val next = !done && setup.done == number - 1
    val colors = MaterialTheme.colorScheme
    Line(title, detail, onClick.takeIf { next || (done && number > 1) }) {
        Box(
            Modifier.size(32.dp).then(
                when {
                    done -> Modifier.background(colors.secondaryContainer, CircleShape)
                    next -> Modifier.background(colors.primary, CircleShape)
                    else -> Modifier.border(1.5.dp, colors.outlineVariant, CircleShape)
                },
            ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                if (done) "✓" else "$number",
                style = MaterialTheme.typography.labelLarge,
                color = if (done) colors.onSecondaryContainer else if (next) colors.onPrimary else colors.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Rule() = HorizontalDivider(Modifier.padding(horizontal = 20.dp), color = MaterialTheme.colorScheme.outlineVariant)

private val Panel = Color(0xFF0B3D3A)
private val Brass = Color(0xFFFFD166)
