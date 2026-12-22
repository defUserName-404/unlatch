package com.defusername.unlatch.ui.activity

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.defusername.unlatch.core.EventLog
import com.defusername.unlatch.ui.components.Group
import com.defusername.unlatch.ui.components.Line
import com.defusername.unlatch.ui.components.Rule
import com.defusername.unlatch.ui.components.TaskPage

@Composable
fun ActivityScreen(events: List<EventLog.Event>, onBack: () -> Unit) = TaskPage(
    "Activity", "The latest first. Kept only on this phone.", onBack,
) {
    if (events.isEmpty()) Text("Nothing yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
    else Group {
        events.asReversed().forEachIndexed { i, event ->
            if (i > 0) Rule()
            Line(event.text, event.time)
        }
    }
}
