package com.defusername.unlatch.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.defusername.unlatch.R
import com.defusername.unlatch.core.Platform
import com.defusername.unlatch.ui.components.DarkCard
import com.defusername.unlatch.ui.components.Group
import com.defusername.unlatch.ui.components.Line
import com.defusername.unlatch.ui.components.LinkLine
import com.defusername.unlatch.ui.components.Page
import com.defusername.unlatch.ui.home.Setup

interface DetailsActions {
    fun linkAgain()
    fun changePassword()
    fun askToRemove()
}

/** One computer that is set up. [state] is what it is doing, in a word or two. */
@Composable
fun DetailsScreen(setup: Setup, state: String, actions: DetailsActions, onBack: () -> Unit) = Page("", onBack) {
    Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(120.dp).background(DarkCard, CircleShape), Alignment.Center) {
            Icon(painterResource(setup.platform.icon), contentDescription = null, Modifier.size(60.dp), tint = Color.White)
        }
        Text(
            setup.name,
            Modifier.padding(top = 20.dp).semantics { heading() },
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.headlineMedium,
        )
        Text(
            "${setup.platform.label} · $state",
            Modifier.padding(top = 4.dp),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    Group {
        LinkLine("Link again", null, actions::linkAgain, R.drawable.ic_qr)
        if (setup.platform == Platform.MAC) LinkLine("Change saved password", null, actions::changePassword, R.drawable.ic_key)
    }
    Spacer(Modifier.height(14.dp))
    Group(MaterialTheme.colorScheme.error) { Line("Remove", null, actions::askToRemove, R.drawable.ic_trash) }
}

/** Asks before a computer is removed. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RemoveSheet(setup: Setup, onRemove: () -> Unit, onCancel: () -> Unit) = ModalBottomSheet(
    onCancel,
    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    containerColor = MaterialTheme.colorScheme.surfaceContainer,
) {
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, bottom = 20.dp),
        Arrangement.spacedBy(10.dp),
        Alignment.CenterHorizontally,
    ) {
        Text("Remove ${setup.name}?", Modifier.semantics { heading() }, textAlign = TextAlign.Center, style = MaterialTheme.typography.titleLarge)
        Text(
            if (setup.platform == Platform.MAC) "This phone forgets its link and password. Nothing changes on the Mac."
            else "This phone forgets its link. Nothing changes on the computer.",
            Modifier.padding(bottom = 10.dp),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(
            onRemove,
            Modifier.fillMaxWidth().heightIn(min = 56.dp),
            colors = ButtonDefaults.buttonColors(MaterialTheme.colorScheme.error, MaterialTheme.colorScheme.onError),
        ) { Text("Remove") }
        TextButton(onCancel, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Cancel") }
    }
}
