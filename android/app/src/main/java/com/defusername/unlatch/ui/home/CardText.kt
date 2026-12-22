package com.defusername.unlatch.ui.home

import com.defusername.unlatch.core.ComputerState
import com.defusername.unlatch.core.Platform
import com.defusername.unlatch.core.Problem
import com.defusername.unlatch.core.Status
import com.defusername.unlatch.core.UpdateState.Step

/** What a tap on the card does. */
enum class CardTap { UNLOCK, CONNECT, TURN_ON, BLUETOOTH_ON, BLUETOOTH_SETTINGS, ALLOW_BLUETOOTH, UPDATE, SET_UP, LINK, PASSWORD }

/** Whether the user has just asked to connect. A try that fails gives no answer. */
enum class Looking { NO, NOW, FAILED }

/** What the card on the home screen says. It has a [button] where the [detail] does not already say what a tap does. */
data class CardText(val title: String, val detail: String, val tap: CardTap? = null, val button: String? = null)

fun cardText(setup: Setup, state: ComputerState, versions: Versions, looking: Looking = Looking.NO): CardText {
    val status = state.status
    val mac = setup.platform == Platform.MAC
    val problem = state.problem
    return when {
        !setup.complete && problem != null && problem.fix != Problem.Fix.TRY_AGAIN ->
            CardText(problem.title, problem.detail, CardTap.SET_UP, if (problem.fix == Problem.Fix.LINK) "Link again" else "Save password")
        !setup.complete -> CardText("Almost ready", "Tap to finish setup", CardTap.SET_UP)
        !setup.bluetoothAllowed -> CardText("Bluetooth not allowed", "Tap to allow it", CardTap.ALLOW_BLUETOOTH)
        !setup.enabled -> CardText("Off", "Tap to turn on", CardTap.TURN_ON)
        status == Status.LOCKED && problem != null -> when (problem.fix) {
            Problem.Fix.TRY_AGAIN -> CardText(problem.title, problem.detail, CardTap.UNLOCK, "Try again")
            Problem.Fix.LINK -> CardText(problem.title, problem.detail, CardTap.LINK, "Link again")
            Problem.Fix.PASSWORD -> CardText(problem.title, problem.detail, CardTap.PASSWORD, "Save password")
        }
        else -> when (status) {
            Status.LOCKED -> CardText("Locked", "Tap to unlock", CardTap.UNLOCK)
            Status.UNLOCKING -> CardText("Unlocking…", "One moment")
            Status.READY -> CardText(
                "Unlocked", if (setup.firstTry) "Try it: lock it with ${lockKeys(setup.platform)}" else "Ready when you lock it",
            )
            Status.OFF, Status.MAC_AWAY, Status.LINUX_AWAY -> when (looking) {
                Looking.NO -> CardText("Not connected", "Tap to connect", CardTap.CONNECT)
                Looking.NOW -> CardText("Connecting…", "One moment")
                Looking.FAILED -> CardText("Not connected", Status.away(setup.platform).detail, CardTap.CONNECT, "Try again")
            }
            Status.HELPER_AWAY ->
                if (looking == Looking.NOW) CardText("Connecting…", "One moment")
                else CardText("Open Unlatch on it", "It is near, but Unlatch does not answer.", CardTap.CONNECT, "Try again")
            Status.BLUETOOTH_OFF -> CardText(status.title, "Tap to turn it on", CardTap.BLUETOOTH_ON)
            Status.BLUETOOTH_STUCK -> CardText(status.title, status.detail, CardTap.BLUETOOTH_SETTINGS, "Open Bluetooth settings")
            Status.UPDATING -> CardText(status.title, status.detail)
            Status.NOT_LINKED -> CardText(status.title, status.detail, CardTap.LINK, "Link again")
            Status.NO_PASSWORD -> CardText(status.title, status.detail, CardTap.PASSWORD, "Save password")
            Status.PHONE_TOO_OLD -> CardText(
                status.title, phoneTooOld(versions), CardTap.UPDATE.takeIf { !versions.update.busy },
                when (versions.update.step) {
                    Step.CHECKING -> "Checking…"
                    Step.DOWNLOADING -> "Downloading…"
                    Step.INSTALLING -> "Installing…"
                    else -> "Update now"
                },
            )
            Status.MAC_TOO_OLD -> CardText(
                status.title,
                "It has version ${state.version} and this phone has ${versions.phone}. " +
                    if (mac) "On your Mac, click Unlatch in the menu bar, then Check for Updates."
                    else "On your computer, download the new Unlatch-linux.tar.gz and run install.sh again.",
            )
        }
    }
}

private fun phoneTooOld(versions: Versions) = when (versions.update.step) {
    Step.CHECK_FAILED -> "Could not reach GitHub. Check this phone's internet connection."
    Step.INSTALL_FAILED -> "The update was not installed. Try again."
    Step.NEWEST -> "Your computer has Unlatch ${versions.mac}, but GitHub does not offer it to this phone yet. Try again later."
    else -> "Your computer has Unlatch ${versions.mac}. This phone needs it too before it can unlock it."
}

fun lockKeys(platform: Platform) = if (platform == Platform.MAC) "Control + Command + Q" else "Super + L"

/** The state in a word or two, for a tile and for the page of a computer. */
fun shortState(setup: Setup, state: ComputerState): String = when {
    !setup.complete -> "Finish setup"
    !setup.bluetoothAllowed -> "Not allowed"
    !setup.enabled -> "Off"
    state.status == Status.LOCKED && state.problem != null -> "Did not unlock"
    else -> when (state.status) {
        Status.LOCKED -> "Locked"
        Status.UNLOCKING -> "Unlocking…"
        Status.READY -> "Unlocked"
        Status.OFF, Status.MAC_AWAY, Status.LINUX_AWAY, Status.BLUETOOTH_OFF, Status.BLUETOOTH_STUCK -> "Not connected"
        Status.HELPER_AWAY -> "Open Unlatch"
        Status.PHONE_TOO_OLD, Status.MAC_TOO_OLD -> "Needs update"
        Status.UPDATING -> "Updating"
        Status.NOT_LINKED -> "Link again"
        Status.NO_PASSWORD -> "No password"
    }
}

/** True only while the computer itself says so. Everything else has a closed padlock. */
fun isUnlocked(setup: Setup, state: ComputerState) =
    setup.complete && setup.bluetoothAllowed && setup.enabled && state.status == Status.READY

/** The computer on the card: the one the user [picked], or else the one that matters most now. Null without any. */
fun onCard(setups: List<Setup>, states: Map<String, ComputerState>, last: String?, picked: String?): Setup? {
    val ready = setups.filter { it.complete }
    val front = ComputerState.front(states.filterKeys { id -> ready.any { it.id == id } }, last)
    return setups.firstOrNull { it.id == picked } ?: ready.firstOrNull { it.id == front } ?: ready.firstOrNull() ?: setups.firstOrNull()
}
