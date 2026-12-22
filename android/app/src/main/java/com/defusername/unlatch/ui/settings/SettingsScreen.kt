package com.defusername.unlatch.ui.settings

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.defusername.unlatch.R
import com.defusername.unlatch.core.UpdateState
import com.defusername.unlatch.core.UpdateState.Step
import com.defusername.unlatch.ui.components.Group
import com.defusername.unlatch.ui.components.Line
import com.defusername.unlatch.ui.components.LinkLine
import com.defusername.unlatch.ui.components.Page
import com.defusername.unlatch.ui.components.SmallButton
import com.defusername.unlatch.ui.components.SwitchLine

interface SettingsActions {
    fun setEnabled(on: Boolean)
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
    enabled: Boolean, tile: TileState, update: UpdateState, version: String, mayUpdate: Boolean, actions: SettingsActions, onBack: () -> Unit,
) = Page("Settings", onBack) {
    Group { SwitchLine("Use Unlatch", enabled, R.drawable.ic_power, actions::setEnabled) }
    Spacer(Modifier.height(14.dp))
    Group {
        Line(
            "Quick Settings tile",
            when (tile) {
                TileState.ADDED -> "Added"
                TileState.CAN_ADD -> "Unlock from any app"
                TileState.ADD_BY_HAND -> "Edit your tiles and add Unlock computer"
            },
            icon = R.drawable.ic_tile,
        ) { if (tile == TileState.CAN_ADD) SmallButton("Add", actions::addTile) }
        LinkLine("Activity", null, actions::showActivity, R.drawable.ic_activity)
    }
    Spacer(Modifier.height(14.dp))
    Group {
        UpdateLine(update, version, actions::checkForUpdates)
        if (!mayUpdate) LinkLine("Automatic updates", "Off. Android needs your permission", actions::allowUpdates, R.drawable.ic_download)
    }
}

@Composable
private fun UpdateLine(update: UpdateState, version: String, onCheck: () -> Unit) = Line(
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
    R.drawable.ic_refresh,
)
