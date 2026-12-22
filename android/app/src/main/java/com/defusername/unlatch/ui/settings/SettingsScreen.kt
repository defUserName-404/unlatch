package com.defusername.unlatch.ui.settings

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.defusername.unlatch.core.UpdateState
import com.defusername.unlatch.core.UpdateState.Step
import com.defusername.unlatch.ui.components.Group
import com.defusername.unlatch.ui.components.Line
import com.defusername.unlatch.ui.components.LinkLine
import com.defusername.unlatch.ui.components.Page
import com.defusername.unlatch.ui.components.Rule
import com.defusername.unlatch.ui.components.SmallButton

interface SettingsActions {
    fun openComputer(id: String)
    fun addComputer()

    /** The one that is open. */
    fun removeComputer()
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

/** A computer in the list: its [detail] says what kind it is, or that it is not ready. */
data class ComputerEntry(val id: String, val name: String, val detail: String, @DrawableRes val icon: Int)

/** [mayUpdate] is false until the user lets this app install its own updates. */
@Composable
fun SettingsScreen(
    computers: List<ComputerEntry>, tile: TileState, update: UpdateState, version: String, mayUpdate: Boolean, actions: SettingsActions, onBack: () -> Unit,
) = Page("Settings", onBack) {
    Group {
        computers.forEach {
            LinkLine(it.name, it.detail, { actions.openComputer(it.id) }, it.icon)
            Rule()
        }
        LinkLine("Add another computer", "Unlatch can unlock several", actions::addComputer)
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
