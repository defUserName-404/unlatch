package com.defusername.unlatch.ui.setup

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.defusername.unlatch.R
import com.defusername.unlatch.core.Platform
import com.defusername.unlatch.ui.components.Brass
import com.defusername.unlatch.ui.components.DarkCard
import com.defusername.unlatch.ui.components.Group
import com.defusername.unlatch.ui.components.LinkLine
import com.defusername.unlatch.ui.components.MainButton
import com.defusername.unlatch.ui.components.SecondButton
import com.defusername.unlatch.ui.components.StepBar
import com.defusername.unlatch.ui.components.StepPage
import kotlinx.coroutines.delay

data class PairedComputer(val address: String, val name: String, @DrawableRes val icon: Int)

/** Pairing, and choosing the computer among those that are paired. Asks for Bluetooth first, if it is not [allowed] yet. */
@Composable
fun ComputerScreen(
    bar: StepBar, platform: Platform, allowed: Boolean, load: () -> List<PairedComputer>, onAllow: () -> Unit, onChoose: (PairedComputer) -> Unit, onPair: () -> Unit,
) {
    var computers by remember { mutableStateOf(load()) }
    LaunchedEffect(allowed) {
        while (true) {
            computers = load()
            delay(1_500) // Shows a computer as soon as it finishes pairing.
        }
    }
    StepPage(
        bar, "Connect them",
        when {
            !allowed -> "Unlatch reaches your computer over Bluetooth. Android calls this permission Nearby devices."
            platform == Platform.MAC -> "Make this phone visible. Then, on your Mac, open Bluetooth in System Settings and click Connect next to this phone."
            else -> "Make this phone visible. Then, on your computer, open Bluetooth in Settings and click this phone."
        },
        foot = {
            if (!allowed) MainButton("Allow Bluetooth", icon = R.drawable.ic_bluetooth, onClick = onAllow)
            else if (computers.isEmpty()) MainButton("Make this phone visible", icon = R.drawable.ic_bluetooth, onClick = onPair)
            else SecondButton("Make this phone visible", icon = R.drawable.ic_bluetooth, onClick = onPair)
        },
    ) {
        Box(
            Modifier.align(Alignment.CenterHorizontally).size(170.dp).background(MaterialTheme.colorScheme.secondaryContainer, CircleShape),
            Alignment.Center,
        ) {
            Box(Modifier.size(108.dp).background(DarkCard, CircleShape), Alignment.Center) {
                Icon(painterResource(R.drawable.ic_bluetooth), contentDescription = null, Modifier.size(50.dp), tint = Brass)
            }
        }
        if (allowed && computers.isNotEmpty()) {
            Text(
                "Paired with this phone. Tap yours",
                Modifier.padding(start = 4.dp, top = 8.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Group { computers.forEach { LinkLine(it.name, null, { onChoose(it) }, it.icon) } }
        }
    }
}
