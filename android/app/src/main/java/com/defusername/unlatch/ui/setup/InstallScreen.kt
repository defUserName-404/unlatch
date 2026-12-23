package com.defusername.unlatch.ui.setup

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.defusername.unlatch.R
import com.defusername.unlatch.core.Platform
import com.defusername.unlatch.ui.components.Group
import com.defusername.unlatch.ui.components.MainButton
import com.defusername.unlatch.ui.components.SecondButton
import com.defusername.unlatch.ui.components.StepBar
import com.defusername.unlatch.ui.components.StepPage

/** Which kind of computer it is. The phone cannot tell before the two are linked. */
@Composable
fun KindScreen(bar: StepBar, onChoose: (Platform) -> Unit) = StepPage(bar, "Add a computer", "Which one is it?") {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Platform.entries.forEach { platform ->
            Surface(
                { onChoose(platform) },
                Modifier.weight(1f).heightIn(min = 210.dp),
                shape = RoundedCornerShape(32.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                Column(verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(painterResource(platform.icon), contentDescription = null, Modifier.size(72.dp))
                    Text(platform.label, Modifier.padding(top = 16.dp), style = MaterialTheme.typography.titleLarge)
                }
            }
        }
    }
}

/** The phone cannot see whether the app is there, so the user says so. [address] is where to get it, and [onOpen] goes there. */
@Composable
fun InstallScreen(bar: StepBar, platform: Platform, address: String, onOpen: () -> Unit, onShare: () -> Unit, onDone: () -> Unit) = StepPage(
    bar, "Install Unlatch on it", "It tells this phone when the computer is locked.",
    foot = {
        SecondButton("Send the download link", icon = R.drawable.ic_share, onClick = onShare)
        MainButton("It's installed", onClick = onDone)
    },
) {
    Group {
        if (platform == Platform.MAC) {
            Todo(R.drawable.ic_download, "Download Unlatch-mac.zip", "From $address", onOpen)
            Todo(R.drawable.ic_box, "Move it to Applications and open it", "Then turn on Open at Login in its menu.")
            Todo(R.drawable.ic_shield, "Blocked by macOS?", "In System Settings, open Privacy & Security and choose Open Anyway.")
        } else {
            Todo(R.drawable.ic_download, "Download Unlatch-linux.tar.gz", "From $address", onOpen)
            Todo(R.drawable.ic_terminal, "Unpack it and run sh install.sh", "In a terminal, in its folder.")
            Todo(R.drawable.ic_qr, "Keep its window open", "It shows the code to scan. Find it later under Unlatch in your apps.")
        }
    }
}

@Composable
private fun Todo(@DrawableRes icon: Int, title: String, detail: String, onOpen: (() -> Unit)? = null) = Row(
    Modifier
        .fillMaxWidth()
        .then(if (onOpen == null) Modifier else Modifier.clickable(onClickLabel = "Open the download page", onClick = onOpen))
        .padding(horizontal = 18.dp, vertical = 12.dp),
    horizontalArrangement = Arrangement.spacedBy(16.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Box(Modifier.size(44.dp).background(MaterialTheme.colorScheme.secondaryContainer, CircleShape), Alignment.Center) {
        Icon(painterResource(icon), contentDescription = null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
    }
    Column {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(
            detail,
            style = MaterialTheme.typography.bodyMedium,
            color = if (onOpen == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
            textDecoration = TextDecoration.Underline.takeIf { onOpen != null },
        )
    }
}
