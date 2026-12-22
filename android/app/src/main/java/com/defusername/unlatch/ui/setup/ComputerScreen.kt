package com.defusername.unlatch.ui.setup

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.defusername.unlatch.core.Platform
import com.defusername.unlatch.ui.components.Group
import com.defusername.unlatch.ui.components.Line
import com.defusername.unlatch.ui.components.MainButton
import com.defusername.unlatch.ui.components.Rule
import com.defusername.unlatch.ui.components.TaskPage
import kotlinx.coroutines.delay

data class PairedComputer(val address: String, val name: String, @DrawableRes val icon: Int)

@Composable
fun ComputerScreen(platform: Platform, load: () -> List<PairedComputer>, onChoose: (PairedComputer) -> Unit, onPair: () -> Unit, onBack: () -> Unit) =
    TaskPage("Choose your computer", "Unlatch only ever unlocks the computers you choose.", onBack) {
        var computers by remember { mutableStateOf(load()) }
        LaunchedEffect(Unit) {
            while (true) {
                delay(1_500) // Shows a computer as soon as it finishes pairing.
                computers = load()
            }
        }
        if (computers.isNotEmpty()) {
            Group {
                computers.forEachIndexed { i, computer ->
                    if (i > 0) Rule()
                    Line(computer.name, "Paired", { onChoose(computer) }, computer.icon)
                }
            }
            Spacer(Modifier.height(28.dp))
        }
        Text(if (computers.isEmpty()) "Pair your computer first" else "Not listed?", style = MaterialTheme.typography.titleMedium)
        Text(
            "Make this phone visible. Then, on your " +
                if (platform == Platform.MAC) "Mac, open System Settings, choose Bluetooth, and click Connect next to this phone."
                else "computer, open Settings, choose Bluetooth, and click this phone in the list.",
            Modifier.padding(top = 4.dp, bottom = 16.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        MainButton("Make this phone visible", onClick = onPair)
    }
