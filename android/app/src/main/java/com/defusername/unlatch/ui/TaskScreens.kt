package com.defusername.unlatch.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.insert
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.defusername.unlatch.EventLog
import com.defusername.unlatch.bluetooth.Keyboard
import com.defusername.unlatch.security.LinkCode
import kotlinx.coroutines.delay

data class Computer(val address: String, val name: String)

@Composable
fun ComputerScreen(load: () -> List<Computer>, onChoose: (Computer) -> Unit, onPair: () -> Unit, onBack: () -> Unit) =
    TaskPage("Which Mac?", "This phone will type your password on this computer and no other.", onBack) {
        var computers by remember { mutableStateOf(load()) }
        LaunchedEffect(Unit) {
            while (true) {
                delay(1_500) // Shows a Mac as soon as it finishes pairing.
                computers = load()
            }
        }
        if (computers.isNotEmpty()) {
            Group { computers.forEach { Line(it.name, "Paired", { onChoose(it) }) } }
            Spacer(Modifier.height(28.dp))
        }
        Text(if (computers.isEmpty()) "Pair your Mac first" else "Not listed?", style = MaterialTheme.typography.titleMedium)
        Text(
            "Make this phone visible. Then, on your Mac, open System Settings, choose Bluetooth, and click Connect next to this phone.",
            Modifier.padding(top = 4.dp, bottom = 16.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        MainButton("Make this phone visible", onClick = onPair)
    }

private val CodeInput = InputTransformation {
    val typed = toString()
    val clean = typed.uppercase().filter(Char::isLetterOrDigit).take(LinkCode.LENGTH)
    if (clean != typed) replace(0, length, clean)
}
private val CodeGroups = OutputTransformation {
    for (i in intArrayOf(12, 8, 4)) if (length > i) insert(i, "-")
}

/** [onSave] gets the key made from a complete code. */
@Composable
fun CodeScreen(onSave: (ByteArray) -> Unit, onScan: () -> Unit, onBack: () -> Unit) = TaskPage(
    "Link to your Mac",
    "On your Mac, click Unlatch in the menu bar, then Show Link Code. It proves that messages come from your Mac.",
    onBack,
) {
    val code = remember { TextFieldState() }
    var problem by remember { mutableStateOf<String?>(null) }
    DisposableEffect(Unit) { onDispose { code.clearText() } }
    MainButton("Scan the QR code", onClick = onScan)
    Text(
        "Or type the code",
        Modifier.padding(top = 28.dp, bottom = 8.dp),
        style = MaterialTheme.typography.titleMedium,
    )
    OutlinedTextField(
        code,
        Modifier.fillMaxWidth().padding(bottom = 16.dp),
        label = { Text("Link code") },
        textStyle = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace),
        inputTransformation = CodeInput,
        outputTransformation = CodeGroups,
        isError = problem != null,
        supportingText = { Text(problem ?: "16 letters and numbers") },
        keyboardOptions = KeyboardOptions(KeyboardCapitalization.Characters, autoCorrectEnabled = false, keyboardType = KeyboardType.Password),
    )
    SecondButton("Link", code.text.length == LinkCode.LENGTH) {
        val key = LinkCode.keyFrom(code.text)
        if (key == null) problem = "That code has a letter Unlatch never uses. Check it again." else onSave(key)
    }
}

/** [onSave] owns the characters it is given and must wipe them. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PasswordScreen(saved: Boolean, onSave: (CharArray) -> Unit, onDelete: () -> Unit, onBack: () -> Unit) = TaskPage(
    if (saved) "Replace your Mac password" else "Save your Mac password",
    "Use the password you log in to your Mac with. It is encrypted on this phone, and only your fingerprint can open it.",
    onBack,
) {
    val first = remember { TextFieldState() }
    val second = remember { TextFieldState() }
    var problem by remember { mutableStateOf<String?>(null) }
    DisposableEffect(Unit) { onDispose { first.clearText(); second.clearText() } }
    OutlinedSecureTextField(first, Modifier.fillMaxWidth().padding(bottom = 12.dp), label = { Text("Mac password") })
    OutlinedSecureTextField(
        second,
        Modifier.fillMaxWidth().padding(bottom = 16.dp),
        label = { Text("Type it again") },
        isError = problem != null,
        supportingText = problem?.let { { Text(it) } },
    )
    MainButton("Save with fingerprint", first.text.isNotEmpty() && second.text.isNotEmpty()) {
        problem = when {
            !first.text.contentEquals(second.text) -> "These do not match. Type both again."
            !first.text.all(Keyboard::canType) -> "It has a character that is not on a US keyboard, so it cannot be typed."
            else -> null
        }
        if (problem == null) onSave(CharArray(first.text.length) { first.text[it] })
        first.clearText()
        second.clearText()
    }
    if (saved) TextButton(onDelete, Modifier.padding(top = 8.dp)) { Text("Delete saved password", color = MaterialTheme.colorScheme.error) }
}

@Composable
fun ActivityScreen(events: List<EventLog.Event>, onBack: () -> Unit) = TaskPage(
    "Activity", "The latest first. Kept only on this phone.", onBack,
) {
    if (events.isEmpty()) Text("Nothing yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
    events.asReversed().forEach {
        Text(it.text, style = MaterialTheme.typography.bodyLarge)
        Text(it.time, Modifier.padding(bottom = 14.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
