package com.defusername.unlatch.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.defusername.unlatch.core.Computer
import com.defusername.unlatch.core.Platform
import com.defusername.unlatch.core.Problem
import com.defusername.unlatch.core.UpdateState.Step
import com.defusername.unlatch.ui.components.Group
import com.defusername.unlatch.ui.components.Line
import com.defusername.unlatch.ui.components.Page
import com.defusername.unlatch.ui.components.Rule
import com.defusername.unlatch.ui.settings.RemoveButton

/** How far one computer is set up, and what else the home screen needs to know. */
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
    /** Of the computer. */
    val id: String = Computer.FIRST,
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

/** Setting up one more computer, or one that lost its link or password. */
@Composable
fun SetupScreen(setup: Setup, problem: Problem?, versions: Versions, saved: Boolean, actions: HomeActions, onBack: () -> Unit) =
    Page(setup.computer ?: "Add a computer", onBack) {
        SetupSteps("Set up this computer", setup, problem, versions, actions)
        if (saved) RemoveButton(setup.computer, actions::removeComputer)
    }

@Composable
internal fun SetupSteps(title: String, setup: Setup, problem: Problem?, versions: Versions, actions: HomeActions) {
    val mac = setup.platform == Platform.MAC
    if (problem != null && problem.fix != Problem.Fix.TRY_AGAIN) Panel(problem.title, problem.detail, setup.ridges)
    else Panel(
        title,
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
        Step(3, setup, "Choose your computer", setup.computer ?: "One that is paired with this phone", setup.computer != null, actions::chooseComputer)
        Rule()
        Step(4, setup, "Link your computer", "Scan or type the code it shows", setup.linked, actions::enterCode)
        if (mac) {
            Rule()
            Step(5, setup, "Save your Mac password", "Locked behind your fingerprint", setup.passwordSaved, actions::savePassword)
        }
    }
}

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
