package com.defusername.unlatch.ui.activity

import androidx.annotation.DrawableRes
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.defusername.unlatch.R
import com.defusername.unlatch.core.EventLog
import com.defusername.unlatch.core.EventType
import com.defusername.unlatch.ui.components.Group
import com.defusername.unlatch.ui.components.PAGE_MARGIN
import com.defusername.unlatch.ui.components.Rule
import com.defusername.unlatch.ui.components.TaskPage

@Composable
fun ActivityScreen(events: List<EventLog.Event>, onBack: () -> Unit) = TaskPage(
    "Activity", "The latest first. Kept only on this phone.", onBack,
) {
    var filter by rememberSaveable { mutableStateOf<EventType?>(null) } // Null shows all.
    val shown = events.asReversed().filter { filter == null || it.type == filter }

    if (events.isNotEmpty()) Filters(filter) { filter = it }
    if (shown.isEmpty()) Text(filter?.none ?: "Nothing yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
    else Group {
        shown.forEachIndexed { i, event ->
            if (i > 0) Rule()
            EventLine(event)
        }
    }
}

/** One row that scrolls sideways, up to the edges of the screen. */
@Composable
private fun Filters(chosen: EventType?, onChoose: (EventType?) -> Unit) = Row(
    Modifier
        .layout { measurable, constraints ->
            val margin = PAGE_MARGIN.roundToPx()
            val width = constraints.maxWidth + 2 * margin
            val row = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
            layout(constraints.maxWidth, row.height) { row.place(-margin, 0) }
        }
        .horizontalScroll(rememberScrollState())
        .padding(start = PAGE_MARGIN, end = PAGE_MARGIN, bottom = 12.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
) {
    Filter("All", chosen == null) { onChoose(null) }
    EventType.entries.forEach { Filter(it.filterLabel, chosen == it) { onChoose(it) } }
}

@Composable
private fun Filter(label: String, chosen: Boolean, onClick: () -> Unit) {
    val place = remember { BringIntoViewRequester() }
    var size by remember { mutableStateOf(IntSize.Zero) }
    val margin = with(LocalDensity.current) { PAGE_MARGIN.toPx() }
    LaunchedEffect(chosen) { // It may be cut off at the edge when tapped.
        if (chosen) place.bringIntoView(Rect(-margin, 0f, size.width + margin, size.height.toFloat()))
    }
    FilterChip(
        selected = chosen,
        onClick = onClick,
        label = { Text(label, style = MaterialTheme.typography.bodyMedium) },
        modifier = Modifier.bringIntoViewRequester(place).onSizeChanged { size = it },
        shape = RoundedCornerShape(10.dp),
        colors = FilterChipDefaults.filterChipColors(
            labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
            selectedContainerColor = MaterialTheme.colorScheme.primary,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
        ),
        border = FilterChipDefaults.filterChipBorder(enabled = true, selected = chosen, borderColor = MaterialTheme.colorScheme.outline),
    )
}

@Composable
private fun EventLine(event: EventLog.Event) = Row(
    Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 20.dp, vertical = 12.dp),
    horizontalArrangement = Arrangement.spacedBy(16.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    val color = if (event.type == EventType.PROBLEM) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
    Box(Modifier.size(24.dp)) { // Stays empty without a type, so that all texts line up.
        if (event.type != null) Icon(painterResource(event.type.icon), contentDescription = null, tint = color)
    }
    Column(Modifier.weight(1f)) {
        Text(event.text, style = MaterialTheme.typography.titleMedium)
        Text(
            buildAnnotatedString {
                if (event.type == EventType.PROBLEM) withStyle(SpanStyle(color)) { append(event.type.label) }
                else if (event.type != null) append(event.type.label)
                if (event.type != null) append(" · ")
                append(event.time)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@get:DrawableRes
private val EventType.icon: Int
    get() = when (this) {
        EventType.UNLOCK -> R.drawable.ic_event_unlock
        EventType.PROBLEM -> R.drawable.ic_event_problem
        EventType.CONNECTION -> R.drawable.ic_event_connection
        EventType.APP -> R.drawable.ic_event_app
    }

/** The space that every page keeps at its sides. */
