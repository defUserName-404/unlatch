package com.defusername.unlatch.ui.setup

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.defusername.unlatch.bluetooth.Keyboard
import com.defusername.unlatch.ui.components.MainButton
import com.defusername.unlatch.ui.components.TaskPage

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
