package com.defusername.unlatch.ui.setup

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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.defusername.unlatch.core.LinkTest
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

/**
 * [onSave] gets the key made from a complete code, and [test] then says what the Mac thinks of it.
 * [scanned] is a code from the QR picture, which is tried by itself.
 */
@Composable
fun CodeScreen(
    scanned: String?, test: LinkTest, onSave: (ByteArray) -> Unit, onSaveUnchecked: (ByteArray) -> Unit, onScan: () -> Unit, onBack: () -> Unit,
) = TaskPage(
    "Link your Mac",
    "On your Mac, click Unlatch in the menu bar, then Show Link Code. It proves that messages come from your Mac.",
    onBack,
) {
    val code = remember { TextFieldState(scanned.orEmpty()) }
    var tried by remember { mutableStateOf<String?>(null) }
    var unknownLetter by remember { mutableStateOf(false) }
    val checking = test == LinkTest.CHECKING
    val result = if (code.text.toString() == tried) test else LinkTest.NONE // Not about a code that was changed since.

    fun use(save: (ByteArray) -> Unit) {
        val key = LinkCode.keyFrom(code.text)
        unknownLetter = key == null
        tried = code.text.toString()
        if (key != null) save(key)
    }
    LaunchedEffect(Unit) { if (scanned != null) use(onSave) }
    DisposableEffect(Unit) { onDispose { code.clearText() } }

    MainButton("Scan the QR code", !checking, onScan)
    Text(
        "Or type the code",
        Modifier.padding(top = 28.dp, bottom = 8.dp),
        style = MaterialTheme.typography.titleMedium,
    )
    val problem = when {
        unknownLetter && code.text.toString() == tried -> "That code has a letter Unlatch never uses. Check it again."
        result == LinkTest.WRONG -> "Your Mac has a different code. Check it again."
        result == LinkTest.NO_ANSWER -> "Your Mac did not answer. Check that Unlatch is open on it, and that it is near and awake."
        else -> null
    }
    OutlinedTextField(
        code,
        Modifier.fillMaxWidth().padding(bottom = 16.dp),
        enabled = !checking,
        label = { Text("Link code") },
        textStyle = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace),
        inputTransformation = CodeInput,
        outputTransformation = CodeGroups,
        isError = problem != null,
        supportingText = { Text(problem ?: "16 letters and numbers", Modifier.semantics { liveRegion = LiveRegionMode.Polite }) },
        keyboardOptions = KeyboardOptions(KeyboardCapitalization.Characters, autoCorrectEnabled = false, keyboardType = KeyboardType.Password),
    )
    SecondButton(
        if (checking) "Checking with your Mac…" else if (result == LinkTest.NO_ANSWER) "Try again" else "Link",
        !checking && code.text.length == LinkCode.LENGTH,
    ) { use(onSave) }
    if (result == LinkTest.NO_ANSWER) {
        Spacer(Modifier.height(8.dp))
        SecondButton("Use it without checking") { use(onSaveUnchecked) }
    }
}
