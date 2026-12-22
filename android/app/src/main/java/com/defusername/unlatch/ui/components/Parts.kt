package com.defusername.unlatch.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.defusername.unlatch.R

/** Every screen: a bar with the title that stays in place, and the content scrolling below it. */
@Composable
fun Page(
    title: String,
    onBack: (() -> Unit)? = null,
    action: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) = Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
    Column(Modifier.safeDrawingPadding().imePadding()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(start = if (onBack == null) 24.dp else 12.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onBack != null) BarButton(R.drawable.ic_back, "Back", onBack)
            Text(
                title,
                Modifier.weight(1f).padding(start = if (onBack == null) 0.dp else 8.dp).semantics { heading() },
                style = MaterialTheme.typography.titleLarge,
            )
            action()
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 20.dp),
            content = content,
        )
    }
}

/** A page for one task: an explanation, then whatever the task needs. */
@Composable
fun TaskPage(title: String, detail: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) = Page(title, onBack) {
    Text(
        detail,
        Modifier.padding(bottom = 24.dp),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    content()
}

@Composable
fun BarButton(@DrawableRes icon: Int, label: String, onClick: () -> Unit) = IconButton(onClick) {
    Icon(painterResource(icon), contentDescription = label, tint = MaterialTheme.colorScheme.primary)
}

@Composable
fun Group(content: @Composable ColumnScope.() -> Unit) = Surface(
    Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(20.dp),
    color = MaterialTheme.colorScheme.surfaceContainer,
) { Column(Modifier.padding(vertical = 4.dp), content = content) }

/** Between two lines of a [Group]. */
@Composable
fun Rule() = HorizontalDivider(Modifier.padding(horizontal = 20.dp), color = MaterialTheme.colorScheme.outlineVariant)

@Composable
fun Line(title: String, detail: String?, onClick: (() -> Unit)? = null, @DrawableRes icon: Int? = null, end: @Composable () -> Unit = {}) =
    LineRow(title, detail, if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier, icon, end)

/** A line that opens another page. Only these have an arrow. */
@Composable
fun LinkLine(title: String, detail: String?, onClick: () -> Unit, @DrawableRes icon: Int? = null) = Line(title, detail, onClick, icon) {
    Icon(painterResource(R.drawable.ic_forward), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** The whole line reacts to a tap, not only the switch. */
@Composable
fun SwitchLine(title: String, on: Boolean, onChange: (Boolean) -> Unit) =
    LineRow(title, if (on) "On" else "Off", Modifier.toggleable(on, role = Role.Switch, onValueChange = onChange)) {
        Switch(on, onCheckedChange = null)
    }

/** One of a few choices in a [Group]. */
@Composable
fun ChoiceLine(title: String, chosen: Boolean, onClick: () -> Unit) =
    LineRow(title, null, Modifier.selectable(chosen, role = Role.RadioButton, onClick = onClick)) { RadioButton(chosen, onClick = null) }

@Composable
private fun LineRow(title: String, detail: String?, tap: Modifier, @DrawableRes icon: Int? = null, end: @Composable () -> Unit) = Row(
    Modifier.fillMaxWidth().then(tap).heightIn(min = 64.dp).padding(horizontal = 20.dp, vertical = 12.dp),
    horizontalArrangement = Arrangement.spacedBy(16.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    if (icon != null) Icon(painterResource(icon), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    Column(Modifier.weight(1f)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        if (detail != null) {
            Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    end()
}

/** The one main action of a page. */
@Composable
fun MainButton(label: String, enabled: Boolean = true, onClick: () -> Unit) = Button(
    onClick,
    Modifier.fillMaxWidth().heightIn(min = 56.dp),
    enabled = enabled,
    shape = RoundedCornerShape(16.dp),
) { Text(label) }

@Composable
fun SecondButton(label: String, enabled: Boolean = true, onClick: () -> Unit) = OutlinedButton(
    onClick,
    Modifier.fillMaxWidth().heightIn(min = 56.dp),
    enabled = enabled,
    shape = RoundedCornerShape(16.dp),
    border = BorderStroke(1.dp, if (enabled) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.outlineVariant),
) { Text(label) }

/** At the end of a [Line], for something that happens in place. */
@Composable
fun SmallButton(label: String, onClick: () -> Unit) = Button(onClick, shape = RoundedCornerShape(14.dp)) { Text(label) }

/** For deleting. Always ask with a [DeleteDialog] first. */
@Composable
fun DeleteButton(label: String, onClick: () -> Unit) = TextButton(
    onClick,
    Modifier.fillMaxWidth().heightIn(min = 56.dp),
    shape = RoundedCornerShape(16.dp),
    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
) { Text(label) }

@Composable
fun DeleteDialog(title: String, detail: String, delete: String = "Delete", onDelete: () -> Unit, onCancel: () -> Unit) = AlertDialog(
    onDismissRequest = onCancel,
    containerColor = MaterialTheme.colorScheme.surfaceContainer,
    title = { Text(title, style = MaterialTheme.typography.titleLarge) },
    text = { Text(detail, style = MaterialTheme.typography.bodyLarge) },
    confirmButton = {
        TextButton(onDelete, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) { Text(delete) }
    },
    dismissButton = { TextButton(onCancel) { Text("Cancel") } },
)

/** Offers something that the user can also leave. */
@Composable
fun OfferDialog(title: String, detail: String, yes: String, onYes: () -> Unit, onNo: () -> Unit) = AlertDialog(
    onDismissRequest = onNo,
    containerColor = MaterialTheme.colorScheme.surfaceContainer,
    title = { Text(title, style = MaterialTheme.typography.titleLarge) },
    text = { Text(detail, style = MaterialTheme.typography.bodyLarge) },
    confirmButton = { TextButton(onYes) { Text(yes) } },
    dismissButton = { TextButton(onNo) { Text("Not now") } },
)
