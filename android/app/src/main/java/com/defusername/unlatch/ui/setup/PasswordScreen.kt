package com.defusername.unlatch.ui.setup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.defusername.unlatch.R
import com.defusername.unlatch.bluetooth.Keyboard
import com.defusername.unlatch.ui.components.DeleteButton
import com.defusername.unlatch.ui.components.DeleteDialog
import com.defusername.unlatch.ui.components.MainButton
import com.defusername.unlatch.ui.components.StepBar
import com.defusername.unlatch.ui.components.StepPage

/** [onSave] owns the characters it is given and must wipe them. [onDelete] is null if none is saved. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PasswordScreen(bar: StepBar, onSave: (CharArray) -> Unit, onDelete: (() -> Unit)?) {
    val password = remember { TextFieldState() }
    val retyped = remember { TextFieldState() }
    var shown by remember { mutableStateOf(false) }
    var asking by remember { mutableStateOf(false) }
    val canType = password.text.all(Keyboard::canType)
    // Compared as they are, without making Strings, which could not be wiped.
    val matches = password.text.contentEquals(retyped.text)
    // Not while the second one is still on the way to being right.
    val differs = !password.text.startsWith(retyped.text)
    val mode = if (shown) TextObfuscationMode.Visible else TextObfuscationMode.RevealLastTyped
    DisposableEffect(Unit) {
        onDispose {
            password.clearText()
            retyped.clearText()
        }
    }
    StepPage(
        bar, "Your Mac password", "The one you log in to your Mac with.", centered = false,
        foot = {
            if (onDelete != null) DeleteButton("Delete saved password") { asking = true }
            MainButton("Save with fingerprint", password.text.isNotEmpty() && canType && matches, R.drawable.ic_fingerprint) {
                // Kept in the fields, in case the fingerprint is cancelled. Leaving this screen clears it.
                onSave(CharArray(password.text.length) { password.text[it] })
            }
        },
    ) {
        OutlinedSecureTextField(
            password,
            Modifier.fillMaxWidth(),
            label = { Text("Mac password") },
            textObfuscationMode = mode,
            trailingIcon = {
                IconToggleButton(shown, { shown = it }) {
                    Icon(painterResource(R.drawable.ic_eye), contentDescription = "Show password")
                }
            },
            isError = !canType,
            supportingText = if (canType) null else { { Text("It has a character that is not on a US keyboard, so it cannot be typed.") } },
            shape = RoundedCornerShape(24.dp),
        )
        OutlinedSecureTextField(
            retyped,
            Modifier.fillMaxWidth(),
            label = { Text("Retype password") },
            textObfuscationMode = mode,
            isError = differs,
            supportingText = if (differs) { { Text("The passwords don't match.") } } else null,
            shape = RoundedCornerShape(24.dp),
        )
        Row(Modifier.padding(horizontal = 6.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.ic_shield), contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text(
                "Saved encrypted on this phone. Only your fingerprint opens it.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    if (asking) {
        DeleteDialog(
            "Delete saved password?",
            "This phone can't unlock your Mac until you save it again. The password on your Mac stays the same.",
            onDelete = { asking = false; onDelete?.invoke() },
            onCancel = { asking = false },
        )
    }
}
