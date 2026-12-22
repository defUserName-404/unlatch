package com.defusername.unlatch.ui.setup

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.defusername.unlatch.ui.components.Group
import com.defusername.unlatch.ui.components.Line
import com.defusername.unlatch.ui.components.MainButton
import com.defusername.unlatch.ui.components.Rule
import com.defusername.unlatch.ui.components.SecondButton
import com.defusername.unlatch.ui.components.TaskPage

/** The phone cannot see whether the Mac app is there before the two are linked, so the user says so. */
@Composable
fun MacAppScreen(address: String, onShare: () -> Unit, onDone: () -> Unit, onBack: () -> Unit) = TaskPage(
    "Get the Mac app", "Unlatch needs its own app on your Mac. It tells this phone when your Mac is locked.", onBack,
) {
    Group {
        Line("1. Download Unlatch-mac.zip", "On your Mac, open $address")
        Rule()
        Line("2. Open it", "Unzip it, move Unlatch to your Applications folder, and open it from there.")
        Rule()
        Line("3. Allow it", "macOS blocks it the first time. Go to System Settings > Privacy & Security and choose Open Anyway.")
        Rule()
        Line("4. Keep it running", "Click Unlatch in the menu bar and turn on Open at Login.")
    }
    Spacer(Modifier.height(24.dp))
    MainButton("It's open on my Mac", onClick = onDone)
    Spacer(Modifier.height(8.dp))
    SecondButton("Send the link to my Mac", onClick = onShare)
}
