package com.defusername.unlatch.ui.home

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import com.defusername.unlatch.core.ComputerState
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

/** The two apps' versions, and what the updater is doing. */
data class Versions(val phone: String, val mac: String?, val update: UpdateState, val mayUpdate: Boolean)

interface HomeActions : SettingsActions {
    fun allowBluetooth()
    fun installUpdate()
    fun openSettings()
    fun setEnabled(on: Boolean)
    fun unlock(id: String)

    /** Brings the keyboard to that Mac. */
    fun connect(id: String)

    /** Leads to where the link code or password of that computer can be entered again. */
    fun fix(id: String, fix: Problem.Fix)
    fun connectAgain()
    fun turnBluetoothOn()
    fun openBluetoothSettings()
}

/** With one computer, all about that one. With several, the one that matters most now, and a line for each. */
@Composable
fun HomeScreen(setups: List<Setup>, states: Map<String, ComputerState>, lastUnlocked: String?, versions: Versions, actions: HomeActions) {
    val several = setups.size > 1
    val ready = setups.filter { it.complete }
    val severalMacs = ready.count { it.platform == Platform.MAC } > 1
    Page("Unlatch", action = { if (several || ready.isNotEmpty()) BarButton(R.drawable.ic_settings, "Settings", actions::openSettings) }) {
        if (!several && ready.isEmpty()) {
            FirstSetup(setups.first(), states, versions, actions)
            return@Page
        }
        val frontId = ComputerState.front(states.filterKeys { id -> ready.any { it.id == id } }, lastUnlocked)
        val front = ready.firstOrNull { it.id == frontId } ?: ready.firstOrNull()
        val state = front?.let { states[it.id] } ?: ComputerState.OFF
        if (front == null) Panel("Set up Unlatch", "Choose a computer below to finish setting it up.", 0f)
        else StatePanel(front, state, front.computer.takeIf { several }, versions.copy(mac = state.version), actions)
        // In the panel above when nothing works without it.
        if (front == null || state.status != Status.PHONE_TOO_OLD) UpdateCard(versions, actions::installUpdate)
        when {
            front == null -> {}
            front.firstTry -> if (state.status == Status.READY) {
                Card(
                    "Try it now",
                    "Lock ${front.computer.takeIf { several } ?: "your computer"} with " +
                        "${if (front.platform == Platform.MAC) "Control + Command + Q" else "Super + L"}. Then unlock it here.",
                )
            }
            front.offerTile -> Card("Unlock from any app", "Add Unlatch to Quick Settings") { SmallButton("Add tile", actions::addTile) }
        }
        if (several) {
            Spacer(Modifier.height(16.dp))
            Group {
                setups.forEachIndexed { i, setup ->
                    if (i > 0) Rule()
                    ComputerLine(setup, states[setup.id] ?: ComputerState.OFF, severalMacs, actions)
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Group { SwitchLine("Use Unlatch", setups.first().enabled, actions::setEnabled) }
        Text(
            if (versions.update.step == Step.NEWEST) "Version ${versions.phone}, the newest" else "Version ${versions.phone}",
            Modifier.fillMaxWidth().padding(top = 20.dp),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun FirstSetup(setup: Setup, states: Map<String, ComputerState>, versions: Versions, actions: HomeActions) {
    SetupSteps("Set up Unlatch", setup, states[setup.id]?.problem, versions, actions)
    Spacer(Modifier.height(16.dp))
    Group {
        LinkLine("Activity", "What Unlatch did recently", actions::showActivity)
        Rule()
        UpdateLine(versions.update, versions.phone, actions::checkForUpdates)
    }
}

@Composable
private fun ComputerLine(setup: Setup, state: ComputerState, severalMacs: Boolean, actions: HomeActions) {
    val name = setup.computer ?: "New computer"
    val open = { actions.openComputer(setup.id) }
    if (!setup.complete) LinkLine(name, state.problem?.title ?: "Finish setting it up", open, setup.platform.icon)
    else if (state.status == Status.LOCKED) {
        Line(name, state.problem?.title ?: "Locked", open, setup.platform.icon) { SmallButton("Unlock") { actions.unlock(setup.id) } }
    } else if (state.status == Status.MAC_AWAY && severalMacs) {
        // The keyboard may be with another Mac.
        Line(name, "Not connected", open, setup.platform.icon) { SmallButton("Connect") { actions.connect(setup.id) } }
    } else LinkLine(
        name,
        when (state.status) {
            Status.READY -> "Unlocked"
            Status.MAC_AWAY, Status.LINUX_AWAY -> "Not connected"
            Status.HELPER_AWAY -> "Open Unlatch on it"
            Status.MAC_TOO_OLD -> "Needs a newer Unlatch"
            else -> state.status.title
        },
        open,
        setup.platform.icon,
    )
}

/** The [name] is given only if there are several computers. */
@Composable
private fun StatePanel(setup: Setup, state: ComputerState, name: String?, versions: Versions, actions: HomeActions) {
    val status = state.status
    if (state.problem != null && status == Status.LOCKED) ProblemPanel(setup.id, state.problem, name, actions)
    else StatusPanel(setup, status, name, versions, actions)
}

@Composable
private fun StatusPanel(setup: Setup, status: Status, name: String?, versions: Versions, actions: HomeActions) = when (status) {
    Status.LOCKED -> Panel(status.title, status.detail, 3f, name) {
        PanelButton("Unlock ${name ?: "my computer"}", onClick = { actions.unlock(setup.id) })
    }
    Status.UNLOCKING -> Panel(status.title, status.detail, 2f, name)
    Status.READY -> Panel(status.title, status.detail, 3f, name)
    Status.OFF -> Panel(status.title, status.detail, 0f)
    Status.BLUETOOTH_OFF -> Panel(status.title, status.detail, 1f) { PanelButton("Turn on Bluetooth", onClick = actions::turnBluetoothOn) }
    Status.BLUETOOTH_STUCK -> Panel(status.title, status.detail, 1f) {
        PanelButton("Open Bluetooth settings", onClick = actions::openBluetoothSettings)
    }
    Status.MAC_AWAY, Status.LINUX_AWAY, Status.HELPER_AWAY -> Panel(status.title, status.detail, 1f, name) { ConnectButton(actions::connectAgain) }
    Status.PHONE_TOO_OLD -> Panel(status.title, phoneTooOld(versions), 1f, name) {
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
        name,
    )
    Status.UPDATING, Status.NOT_LINKED, Status.NO_PASSWORD -> Panel(status.title, status.detail, 1f, name.takeIf { status != Status.UPDATING })
}

private fun phoneTooOld(versions: Versions) = when (versions.update.step) {
    Step.CHECK_FAILED -> "Could not reach GitHub. Check this phone's internet connection."
    Step.INSTALL_FAILED -> "The update was not installed. Try again."
    Step.NEWEST -> "Your computer has Unlatch ${versions.mac}, but GitHub does not offer it to this phone yet. Try again later."
    else -> "Your computer has Unlatch ${versions.mac}. This phone needs it too before it can unlock it."
}

@Composable
private fun ProblemPanel(id: String, problem: Problem, name: String?, actions: HomeActions) = Panel(problem.title, problem.detail, 1f, name) {
    when (problem.fix) {
        Problem.Fix.TRY_AGAIN -> PanelButton("Try again", onClick = { actions.unlock(id) })
        Problem.Fix.LINK -> PanelButton("Link your computer", onClick = { actions.fix(id, problem.fix) })
        Problem.Fix.PASSWORD -> PanelButton("Save password", onClick = { actions.fix(id, problem.fix) })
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
internal fun UpdateCard(versions: Versions, onInstall: () -> Unit) {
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
internal fun Panel(title: String, detail: String, lit: Float, name: String? = null, action: @Composable () -> Unit = {}) {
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
                if (name != null) Text(name, textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium, color = Brass)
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

private val PanelColor = Color(0xFF0B3D3A)
private val Brass = Color(0xFFFFD166)
