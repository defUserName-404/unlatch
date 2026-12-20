package com.defusername.unlatch.ui.setup

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.insert
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.defusername.unlatch.protocol.LinkCode
import com.defusername.unlatch.ui.components.MainButton
import com.defusername.unlatch.ui.components.SecondButton
import com.defusername.unlatch.ui.components.TaskPage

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
