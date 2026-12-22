package com.defusername.unlatch.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.defusername.unlatch.R

/** The top of a [StepPage]. No [steps] if the page is opened by itself, to change one thing. */
class StepBar(val step: Int, val steps: Int, val onBack: () -> Unit, val onRemove: (() -> Unit)? = null)

/** One thing to do, with its buttons in [foot], which stays in place. The rest scrolls if it does not fit. */
@Composable
fun StepPage(
    bar: StepBar, title: String, detail: String, foot: @Composable ColumnScope.() -> Unit = {}, centered: Boolean = true, content: @Composable ColumnScope.() -> Unit,
) = Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
    Column(Modifier.safeDrawingPadding().imePadding().padding(horizontal = PAGE_MARGIN)) {
        Row(
            Modifier.fillMaxWidth().padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BarButton(R.drawable.ic_back, "Back", bar.onBack)
            Row(
                if (bar.steps == 0) Modifier.weight(1f)
                else Modifier.weight(1f).clearAndSetSemantics { contentDescription = "Step ${bar.step} of ${bar.steps}" },
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                repeat(bar.steps) { i ->
                    val color = if (i < bar.step) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                    Box(Modifier.weight(1f).height(5.dp).background(color, CircleShape))
                }
            }
            if (bar.onRemove != null) BarButton(R.drawable.ic_trash, "Remove this computer", bar.onRemove) else Spacer(Modifier.size(48.dp))
        }
        BoxWithConstraints(Modifier.weight(1f)) {
            Column(
                Modifier.verticalScroll(rememberScrollState()).heightIn(min = maxHeight).fillMaxWidth(),
                verticalArrangement = if (centered) Arrangement.SpaceBetween else Arrangement.Top,
            ) {
                Column(Modifier.padding(top = 20.dp, bottom = 24.dp)) {
                    Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
                    Text(
                        detail,
                        Modifier.padding(top = 8.dp),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), content = content)
                Spacer(Modifier.height(20.dp))
            }
        }
        Column(Modifier.padding(top = 12.dp, bottom = 20.dp), Arrangement.spacedBy(10.dp), content = foot)
    }
}
