package com.defusername.unlatch.ui.activity

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.defusername.unlatch.core.EventLog
import com.defusername.unlatch.ui.components.TaskPage

@Composable
fun ActivityScreen(events: List<EventLog.Event>, onBack: () -> Unit) = TaskPage(
    "Activity", "The latest first. Kept only on this phone.", onBack,
) {
    if (events.isEmpty()) Text("Nothing yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
    events.asReversed().forEach {
        Text(it.text, style = MaterialTheme.typography.bodyLarge)
        Text(it.time, Modifier.padding(bottom = 14.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
