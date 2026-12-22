package com.defusername.unlatch.ui.setup

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.defusername.unlatch.bluetooth.Keyboard
import com.defusername.unlatch.ui.components.DeleteButton
import com.defusername.unlatch.ui.components.DeleteDialog
import com.defusername.unlatch.ui.components.MainButton
import com.defusername.unlatch.ui.components.TaskPage

/** [onSave] owns the characters it is given and must wipe them. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PasswordScreen(saved: Boolean, onSave: (CharArray) -> Unit, onDelete: () -> Unit, onBack: () -> Unit) = TaskPage(
    "Mac password",
    (if (saved) "One is saved. Type a new one to replace it. " else "") +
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
        if (problem == null) {
            // Kept in the fields, in case the fingerprint is cancelled. Leaving this screen clears them.
            onSave(CharArray(first.text.length) { first.text[it] })
        } else {
            first.clearText()
            second.clearText()
        }
    }
    if (saved) {
        var asking by remember { mutableStateOf(false) }
        Spacer(Modifier.height(8.dp))
        DeleteButton("Delete saved password") { asking = true }
        if (asking) {
            DeleteDialog(
                "Delete saved password?",
                "This phone can't unlock your Mac until you save it again. The password on your Mac stays the same.",
                onDelete = { asking = false; onDelete() },
                onCancel = { asking = false },
            )
        }
    }
}
