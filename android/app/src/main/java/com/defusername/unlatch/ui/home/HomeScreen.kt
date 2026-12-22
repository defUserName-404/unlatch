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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.defusername.unlatch.R
import com.defusername.unlatch.core.Platform
import com.defusername.unlatch.core.Problem
import com.defusername.unlatch.core.Status
import com.defusername.unlatch.core.UpdateState
import com.defusername.unlatch.core.UpdateState.Step
import com.defusername.unlatch.ui.components.BarButton
import com.defusername.unlatch.ui.components.Group
import com.defusername.unlatch.ui.components.LatchMark
import com.defusername.unlatch.ui.components.Line
import com.defusername.unlatch.ui.components.LinkLine
import com.defusername.unlatch.ui.components.Page
import com.defusername.unlatch.ui.components.Rule
import com.defusername.unlatch.ui.components.SmallButton
import com.defusername.unlatch.ui.components.SwitchLine
import com.defusername.unlatch.ui.settings.SettingsActions
import com.defusername.unlatch.ui.settings.UpdateLine
import kotlinx.coroutines.delay

/** Everything the home screen needs to know about setup. */
data class Setup(
    val platform: Platform = Platform.MAC,
    val macApp: Boolean = false,
    val bluetoothAllowed: Boolean = false,
    val computer: String? = null,
    val linked: Boolean = false,
    val passwordSaved: Boolean = false,
    val enabled: Boolean = true,
    /** Setup is done, but no unlock has worked yet. */
    val firstTry: Boolean = false,
    /** Offer the Quick Settings tile on the home screen. */
    val offerTile: Boolean = false,
) {
    private val steps get() = listOfNotNull(
        macApp, bluetoothAllowed, computer != null, linked, passwordSaved.takeIf { platform == Platform.MAC }, // Linux needs none.
    )
    val total get() = steps.size
    val done get() = steps.count { it }
    val complete get() = done == total

    /** How much of the mark is lit, out of 3. */
    val ridges get() = done * 3f / total

    /** The first step still to do, from 1. An earlier step can become undone again, for example in Android's settings. */
    val next get() = steps.indexOf(false) + 1

    /** The next step, and finished ones to correct them. Nothing works without Bluetooth, which is only allowed once. */
    fun canOpen(step: Int) = step == next || (steps[step - 1] && (step < BLUETOOTH || (step > BLUETOOTH && bluetoothAllowed)))

    companion object {
        private const val BLUETOOTH = 2
    }
}

/** The two apps' versions, and what the updater is doing. */
data class Versions(val phone: String, val mac: String?, val update: UpdateState, val mayUpdate: Boolean)

interface HomeActions : SettingsActions {
    fun allowBluetooth()
    fun installUpdate()
    fun openSettings()
    fun setEnabled(on: Boolean)
    fun unlockMac()
    fun connectAgain()
    fun turnBluetoothOn()
    fun openBluetoothSettings()
}

@Composable
fun HomeScreen(setup: Setup, status: Status, problem: Problem?, versions: Versions, actions: HomeActions) = Page(
    "Unlatch",
    action = { if (setup.complete) BarButton(R.drawable.ic_settings, "Settings", actions::openSettings) },
) {
    if (setup.complete) {
        if (problem != null && status == Status.LOCKED) ProblemPanel(problem, actions) else StatePanel(setup, status, versions, actions)
        // In the panel above when nothing works without it.
        if (status != Status.PHONE_TOO_OLD) UpdateCard(versions, actions::installUpdate)
        when {
            setup.firstTry -> if (status == Status.READY) {
                Card("Try it now", "Lock your computer with ${if (setup.platform == Platform.MAC) "Control + Command + Q" else "Super + L"}. Then unlock it here.")
            }
            setup.offerTile -> Card("Unlock from any app", "Add Unlatch to Quick Settings") { SmallButton("Add tile", actions::addTile) }
        }
        Spacer(Modifier.height(16.dp))
        Group { SwitchLine("Use Unlatch", setup.enabled, actions::setEnabled) }
        Text(
            if (versions.update.step == Step.NEWEST) "Version ${versions.phone}, the newest" else "Version ${versions.phone}",
            Modifier.fillMaxWidth().padding(top = 20.dp),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    } else {
        val mac = setup.platform == Platform.MAC
        if (problem != null && problem.fix != Problem.Fix.TRY_AGAIN) Panel(problem.title, problem.detail, setup.ridges)
        else Panel(
            "Set up Unlatch",
            "${setup.done} of ${setup.total} done. " +
                if (mac) "Your password is only ever typed on your Mac." else "Linux needs no password on this phone.",
            setup.ridges,
        )
        UpdateCard(versions, actions::installUpdate)
        Spacer(Modifier.height(16.dp))
        Group {
            Step(1, setup, "Get the computer app", "For a Mac or Linux. It says when it is locked", setup.macApp, actions::getMacApp)
            Rule()
            Step(2, setup, "Allow Bluetooth", if (mac) "So this phone can act as a keyboard" else "To reach your computer", setup.bluetoothAllowed, actions::allowBluetooth)
            Rule()
            Step(3, setup, "Choose your computer", setup.computer ?: "The only one it will unlock", setup.computer != null, actions::chooseComputer)
            Rule()
            Step(4, setup, "Link your computer", "Scan or type the code it shows", setup.linked, actions::enterCode)
            if (mac) {
                Rule()
                Step(5, setup, "Save your Mac password", "Locked behind your fingerprint", setup.passwordSaved, actions::savePassword)
            }
        }
        Spacer(Modifier.height(16.dp))
        Group {
            LinkLine("Activity", "What Unlatch did recently", actions::showActivity)
            Rule()
            UpdateLine(versions.update, versions.phone, actions::checkForUpdates)
        }
    }
}

@Composable
private fun StatePanel(setup: Setup, status: Status, versions: Versions, actions: HomeActions) = when (status) {
    Status.LOCKED -> Panel(status.title, status.detail, 3f) { PanelButton("Unlock my computer", onClick = actions::unlockMac) }
    Status.UNLOCKING -> Panel(status.title, status.detail, 2f)
    Status.READY -> Panel(status.title, status.detail, 3f)
    Status.OFF -> Panel(status.title, status.detail, 0f)
    Status.BLUETOOTH_OFF -> Panel(status.title, status.detail, 1f) { PanelButton("Turn on Bluetooth", onClick = actions::turnBluetoothOn) }
    Status.BLUETOOTH_STUCK -> Panel(status.title, status.detail, 1f) {
        PanelButton("Open Bluetooth settings", onClick = actions::openBluetoothSettings)
    }
    Status.MAC_AWAY, Status.LINUX_AWAY, Status.HELPER_AWAY -> Panel(status.title, status.detail, 1f) { ConnectButton(actions::connectAgain) }
    Status.PHONE_TOO_OLD -> Panel(status.title, phoneTooOld(versions), 1f) {
        PanelButton(
            when (versions.update.step) {
                Step.CHECKING -> "Checking…"
                Step.DOWNLOADING -> "Downloading…"
                Step.INSTALLING -> "Installing…"
                else -> "Update now"
            },
            enabled = !versions.update.busy,
            onClick = actions::installUpdate,
        )
    }
    Status.MAC_TOO_OLD -> Panel(
        status.title,
        "It has version ${versions.mac} and this phone has ${versions.phone}. " +
            if (setup.platform == Platform.MAC) "On your Mac, click Unlatch in the menu bar, then Check for Updates."
            else "On your computer, download the new Unlatch-linux.tar.gz and run install.sh again.",
        1f,
    )
    Status.UPDATING, Status.NOT_LINKED, Status.NO_PASSWORD -> Panel(status.title, status.detail, 1f)
}

private fun phoneTooOld(versions: Versions) = when (versions.update.step) {
    Step.CHECK_FAILED -> "Could not reach GitHub. Check this phone's internet connection."
    Step.INSTALL_FAILED -> "The update was not installed. Try again."
    Step.NEWEST -> "Your computer has Unlatch ${versions.mac}, but GitHub does not offer it to this phone yet. Try again later."
    else -> "Your computer has Unlatch ${versions.mac}. This phone needs it too before it can unlock it."
}

@Composable
private fun ProblemPanel(problem: Problem, actions: HomeActions) = Panel(problem.title, problem.detail, 1f) {
    when (problem.fix) {
        Problem.Fix.TRY_AGAIN -> PanelButton("Try again", onClick = actions::unlockMac)
        Problem.Fix.LINK -> PanelButton("Link your computer", onClick = actions::enterCode)
        Problem.Fix.PASSWORD -> PanelButton("Save password", onClick = actions::savePassword)
    }
}

/** A try gives no answer when it fails, so show for a moment that it is under way. */
@Composable
private fun ConnectButton(onClick: () -> Unit) {
    var trying by remember { mutableStateOf(false) }
    LaunchedEffect(trying) {
        if (trying) {
            delay(8_000)
            trying = false
        }
    }
    PanelButton(if (trying) "Looking for your computer…" else "Try again", enabled = !trying) {
        trying = true
        onClick()
    }
}

/** An update that can wait. Unlocking keeps working. */
@Composable
private fun UpdateCard(versions: Versions, onInstall: () -> Unit) {
    val update = versions.update
    if (update.step != Step.READY && update.step != Step.INSTALLING && update.step != Step.INSTALL_FAILED) return
    val name = update.version?.let { "Version $it" } ?: "An update"
    Card(
        when (update.step) {
            Step.INSTALLING -> "Installing…"
            Step.INSTALL_FAILED -> "Update not installed"
            else -> "$name is ready"
        },
        when {
            update.step == Step.INSTALLING -> "Unlatch closes for a moment"
            update.step == Step.INSTALL_FAILED -> "$name is still waiting"
            !versions.mayUpdate -> "Android first asks you to allow it"
            else -> "Takes a few seconds"
        },
    ) { if (!update.busy) SmallButton(if (update.step == Step.READY) "Install" else "Try again", onInstall) }
}

/** Something to know or do, below the panel. */
@Composable
private fun Card(title: String, detail: String, end: @Composable () -> Unit = {}) {
    Spacer(Modifier.height(16.dp))
    Group { Line(title, detail, end = end) }
}

/** The one dark surface on the screen, in both themes: the state at a glance. */
@Composable
private fun Panel(title: String, detail: String, lit: Float, action: @Composable () -> Unit = {}) {
    val ridges by animateFloatAsState(lit, tween(700), label = "ridges")
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp), color = PanelColor, contentColor = Color.White) {
        Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            LatchMark(
                ridges, on = Brass, off = Color.White.copy(alpha = 0.16f), keyhole = Color.White,
                modifier = Modifier.size(112.dp),
            )
            Column(
                Modifier.padding(top = 20.dp).semantics { liveRegion = LiveRegionMode.Polite },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(title, textAlign = TextAlign.Center, style = MaterialTheme.typography.displaySmall)
                Text(
                    detail,
                    Modifier.padding(top = 6.dp),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color.White.copy(alpha = 0.82f),
                )
            }
            action()
        }
    }
}

@Composable
private fun PanelButton(label: String, enabled: Boolean = true, onClick: () -> Unit) = Button(
    onClick,
    Modifier.padding(top = 20.dp).fillMaxWidth().heightIn(min = 56.dp),
    enabled = enabled,
    shape = RoundedCornerShape(16.dp),
    colors = ButtonDefaults.buttonColors(
        containerColor = Brass,
        contentColor = Color(0xFF2A1F00),
        disabledContainerColor = Color.White.copy(alpha = 0.16f),
        disabledContentColor = Color.White,
    ),
) { Text(label) }

@Composable
private fun Step(number: Int, setup: Setup, title: String, detail: String, done: Boolean, onClick: () -> Unit) {
    val next = number == setup.next
    val colors = MaterialTheme.colorScheme
    Line(title, detail, onClick.takeIf { setup.canOpen(number) }) {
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

private val PanelColor = Color(0xFF0B3D3A)
private val Brass = Color(0xFFFFD166)
