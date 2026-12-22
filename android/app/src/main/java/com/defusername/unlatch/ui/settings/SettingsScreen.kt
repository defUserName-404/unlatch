package com.defusername.unlatch.ui.settings

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.defusername.unlatch.core.Platform
import com.defusername.unlatch.core.UpdateState
import com.defusername.unlatch.core.UpdateState.Step
import com.defusername.unlatch.ui.components.Group
import com.defusername.unlatch.ui.components.Line
import com.defusername.unlatch.ui.components.LinkLine
import com.defusername.unlatch.ui.components.Page
import com.defusername.unlatch.ui.components.Rule
import com.defusername.unlatch.ui.components.SmallButton

interface SettingsActions {
    fun getMacApp()
    fun chooseComputer()
    fun savePassword()
    fun enterCode()
    fun addTile()
    fun showActivity()
    fun checkForUpdates()
    fun allowUpdates()
}

/** The "Unlock computer" tile. Before Android 13, an app cannot ask to add it. */
enum class TileState { ADDED, CAN_ADD, ADD_BY_HAND }

/** [mayUpdate] is false until the user lets this app install its own updates. */
@Composable
fun SettingsScreen(
    platform: Platform, computer: String?, tile: TileState, update: UpdateState, version: String, mayUpdate: Boolean, actions: SettingsActions, onBack: () -> Unit,
) = Page("Settings", onBack) {
    Group {
        LinkLine("Computer", computer, actions::chooseComputer)
        Rule()
        LinkLine("Kind of computer", if (platform == Platform.MAC) "Mac" else "Linux", actions::getMacApp)
        Rule()
        if (platform == Platform.MAC) {
            LinkLine("Mac password", "Saved", actions::savePassword)
            Rule()
        }
        LinkLine("Link code", "Saved", actions::enterCode)
    }
    Spacer(Modifier.height(16.dp))
    Group {
        Line(
            "Quick Settings tile",
            when (tile) {
                TileState.ADDED -> "Added"
                TileState.CAN_ADD -> "Unlock from any app"
                TileState.ADD_BY_HAND -> "Edit your tiles and add Unlock computer"
            },
        ) { if (tile == TileState.CAN_ADD) SmallButton("Add tile", actions::addTile) }
        Rule()
        LinkLine("Activity", "What Unlatch did recently", actions::showActivity)
    }
    Spacer(Modifier.height(16.dp))
    Group {
        UpdateLine(update, version, actions::checkForUpdates)
        if (!mayUpdate) {
            Rule()
            LinkLine("Automatic updates", "Off. Android needs your permission", actions::allowUpdates)
        }
    }
}

@Composable
fun UpdateLine(update: UpdateState, version: String, onCheck: () -> Unit) = Line(
    "Check for updates",
    when (update.step) {
        Step.IDLE -> "Version $version"
        Step.DEVELOPMENT -> "Development build. It does not update itself"
        Step.CHECKING -> "Checking…"
        Step.DOWNLOADING -> "Downloading version ${update.version}…"
        Step.READY -> "Version ${update.version} is ready to install"
        Step.INSTALLING -> "Installing…"
        Step.NEWEST -> "Version $version, the newest"
        Step.CHECK_FAILED -> "Could not reach GitHub. Try again"
        Step.INSTALL_FAILED -> "The update was not installed"
    },
    onCheck.takeIf { !update.busy && update.step != Step.DEVELOPMENT },
)
