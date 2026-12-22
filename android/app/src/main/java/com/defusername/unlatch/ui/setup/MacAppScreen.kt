package com.defusername.unlatch.ui.setup

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.defusername.unlatch.core.Platform
import com.defusername.unlatch.ui.components.ChoiceLine
import com.defusername.unlatch.ui.components.Group
import com.defusername.unlatch.ui.components.Line
import com.defusername.unlatch.ui.components.MainButton
import com.defusername.unlatch.ui.components.Rule
import com.defusername.unlatch.ui.components.SecondButton
import com.defusername.unlatch.ui.components.TaskPage

/**
 * The phone cannot see whether the app is there before the two are linked, so the user says so, and also
 * which kind of computer it is. [chosen] is the kind that is set up now.
 */
@Composable
fun MacAppScreen(
    chosen: Platform, computer: String?, otherMac: String?, address: String, onShare: () -> Unit, onDone: (Platform) -> Unit, onBack: () -> Unit,
) = TaskPage(
    "Get the computer app", "Unlatch needs its own app on your computer. It tells this phone when the computer is locked.", onBack,
) {
    var platform by rememberSaveable { mutableStateOf(chosen) }
    Group {
        if (otherMac == null) {
            ChoiceLine("Mac", platform == Platform.MAC) { platform = Platform.MAC }
            Rule()
        }
        ChoiceLine("Linux", platform == Platform.LINUX) { platform = Platform.LINUX }
    }
    Spacer(Modifier.height(16.dp))
    Group {
        if (platform == Platform.MAC) {
            Line("1. Download Unlatch-mac.zip", "On your Mac, open $address")
            Rule()
            Line("2. Open it", "Unzip it, move Unlatch to your Applications folder, and open it from there.")
            Rule()
            Line("3. Allow it", "macOS blocks it the first time. Go to System Settings > Privacy & Security and choose Open Anyway.")
            Rule()
            Line("4. Keep it running", "Click Unlatch in the menu bar and turn on Open at Login.")
        } else {
            Line("1. Download Unlatch-linux.tar.gz", "On your computer, open $address")
            Rule()
            Line("2. Install it", "Unpack it, open a terminal in its folder, and run sh install.sh")
            Rule()
            Line("3. Keep its window open", "It shows the link code for a later step. It is also in your apps, under Unlatch.")
        }
    }
    val note = when {
        platform != chosen && computer != null -> "This replaces $computer. To use both, go back and choose Add another computer in Settings."
        otherMac != null -> "This phone can unlock one Mac, and that is $otherMac."
        else -> null
    }
    if (note != null) {
        Text(
            note,
            Modifier.padding(top = 16.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    Spacer(Modifier.height(24.dp))
    MainButton("It's on my computer") { onDone(platform) }
    Spacer(Modifier.height(8.dp))
    SecondButton("Send the link to my computer", onClick = onShare)
}
