package com.defusername.unlatch.ui.setup

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.defusername.unlatch.R
import com.defusername.unlatch.core.LinkTest
import com.defusername.unlatch.core.Platform
import com.defusername.unlatch.protocol.LinkCode
import com.defusername.unlatch.protocol.LinkKeys
import com.defusername.unlatch.ui.components.MainButton
import com.defusername.unlatch.ui.components.SecondButton
import com.defusername.unlatch.ui.components.StepBar
import com.defusername.unlatch.ui.components.StepPage

private val CodeInput = InputTransformation {
    val typed = toString()
    val clean = typed.uppercase().filter(Char::isLetterOrDigit).take(LinkCode.LENGTH)
    if (clean != typed) replace(0, length, clean)
}
private val CodeGroups = OutputTransformation {
    for (i in intArrayOf(12, 8, 4)) if (length > i) insert(i, "-")
}

/**
 * Typing the code. [onSave] gets the keys made from a complete one, and [test] then says what the computer thinks of it.
 * [scanned] is a code from the QR picture, which is tried by itself.
 */
@Composable
fun CodeScreen(
    bar: StepBar, platform: Platform, scanned: String?, test: LinkTest, onSave: (LinkKeys) -> Unit, onSaveUnchecked: (LinkKeys) -> Unit, onScan: () -> Unit,
) {
    val code = remember { TextFieldState(scanned.orEmpty()) }
    var tried by remember { mutableStateOf<String?>(null) }
    var unknownLetter by remember { mutableStateOf(false) }
    val checking = test == LinkTest.CHECKING
    val result = if (code.text.toString() == tried) test else LinkTest.NONE // Not about a code that was changed since.

    fun use(save: (LinkKeys) -> Unit) {
        val keys = LinkCode.keysFrom(code.text)
        unknownLetter = keys == null
        tried = code.text.toString()
        if (keys != null) save(keys)
    }
    LaunchedEffect(Unit) { if (scanned != null) use(onSave) }
    DisposableEffect(Unit) { onDispose { code.clearText() } }

    val problem = when {
        unknownLetter && code.text.toString() == tried -> "That code has a letter Unlatch never uses. Check it again."
        result == LinkTest.WRONG && platform == Platform.LINUX -> "Your computer refused this code. Each one works once, for 10 minutes. Use the one it shows now."
        result == LinkTest.WRONG -> "Your computer has a different code. Check it again."
        result == LinkTest.NO_ANSWER -> "Your computer did not answer. Check that Unlatch is open on it, and that it is near and awake."
        result == LinkTest.NOT_SAVED -> "This phone could not save the code. Add a fingerprint in its settings, then try again."
        else -> null
    }
    StepPage(
        bar, if (checking) "Checking the code" else "Type the code", whereIsTheCode(platform), centered = false,
        foot = {
            if (result == LinkTest.NO_ANSWER && platform == Platform.MAC) SecondButton("Use it without checking") { use(onSaveUnchecked) }
            else SecondButton("Scan it instead", !checking, R.drawable.ic_qr, onScan)
            MainButton(
                if (checking) "Checking with your computer…" else if (result == LinkTest.NO_ANSWER || result == LinkTest.NOT_SAVED) "Try again" else "Link",
                !checking && code.text.length == LinkCode.LENGTH,
            ) { use(onSave) }
        },
    ) {
        OutlinedTextField(
            code,
            Modifier.fillMaxWidth(),
            enabled = !checking,
            label = { Text("Link code") },
            textStyle = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace),
            inputTransformation = CodeInput,
            outputTransformation = CodeGroups,
            isError = problem != null,
            supportingText = { Text(problem ?: "16 letters and numbers", Modifier.semantics { liveRegion = LiveRegionMode.Polite }) },
            keyboardOptions = KeyboardOptions(KeyboardCapitalization.Characters, autoCorrectEnabled = false, keyboardType = KeyboardType.Password),
            shape = RoundedCornerShape(24.dp),
        )
    }
}
