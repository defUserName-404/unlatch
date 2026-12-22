package com.defusername.unlatch.ui.settings

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.defusername.unlatch.core.Platform
import com.defusername.unlatch.ui.components.DeleteButton
import com.defusername.unlatch.ui.components.DeleteDialog
import com.defusername.unlatch.ui.components.Group
import com.defusername.unlatch.ui.components.LinkLine
import com.defusername.unlatch.ui.components.Page
import com.defusername.unlatch.ui.components.Rule

/** One computer that is set up. */
@Composable
fun DetailsScreen(platform: Platform, computer: String?, actions: SettingsActions, onBack: () -> Unit) = Page(computer ?: "Computer", onBack) {
    Group {
        LinkLine("Computer", computer, actions::chooseComputer)
        Rule()
        LinkLine("Kind of computer", platform.label, actions::getMacApp)
        Rule()
        if (platform == Platform.MAC) {
            LinkLine("Mac password", "Saved", actions::savePassword)
            Rule()
        }
        LinkLine("Link code", "Saved", actions::enterCode)
    }
    RemoveButton(computer, actions::removeComputer)
}

@Composable
fun RemoveButton(computer: String?, onRemove: () -> Unit) {
    var asking by remember { mutableStateOf(false) }
    Spacer(Modifier.height(8.dp))
    DeleteButton("Remove this computer") { asking = true }
    if (asking) {
        DeleteDialog(
            "Remove ${computer ?: "this computer"}?",
            "Its link code and password are deleted from this phone. Nothing changes on the computer.",
            delete = "Remove",
            onDelete = { asking = false; onRemove() },
            onCancel = { asking = false },
        )
    }
}
