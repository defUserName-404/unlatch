package com.defusername.unlatch.ui

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.defusername.unlatch.R

// The app icon's shapes, on its 108-unit grid. Keep in step with ic_launcher_foreground.xml.
private val Ridges = listOf(
    "M44,62 V49 A10,10 0 0 1 64,49 V62",
    "M36.5,67 V49 A17.5,17.5 0 0 1 71.5,49 V69",
    "M29,57 V49 A25,25 0 0 1 79,49 V60",
).map { PathParser().parsePathString(it).toPath() }
private val Keyhole = PathParser().parsePathString(
    "M54,46.5 A4.8,4.8 0 0 1 56.3,55.5 L58.2,72 H49.8 L51.7,55.5 A4.8,4.8 0 0 1 54,46.5 Z",
).toPath()

/** The Unlatch mark. [lit] ridges, counted from the inside, use [on]; the rest use [off]. */
@Composable
fun LatchMark(lit: Float, on: Color, off: Color, keyhole: Color, modifier: Modifier = Modifier) = Canvas(modifier) {
    val unit = size.minDimension / 60f
    scale(unit, pivot = Offset.Zero) {
        translate(-24f, -18f) {
            val stroke = Stroke(width = 3.8f, cap = StrokeCap.Round)
            Ridges.forEachIndexed { i, ridge ->
                drawPath(ridge, off, style = stroke)
                drawPath(ridge, on, alpha = (lit - i).coerceIn(0f, 1f), style = stroke)
            }
            drawPath(Keyhole, keyhole)
        }
    }
}

@Composable
fun Page(content: @Composable ColumnScope.() -> Unit) = Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
    Column(
        Modifier.safeDrawingPadding().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 20.dp),
        content = content,
    )
}

/** A page for one task: back, a question, an explanation, then whatever the task needs. */
@Composable
fun TaskPage(title: String, detail: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) = Page {
    BackButton(onBack)
    Text(title, style = MaterialTheme.typography.headlineSmall)
    Text(
        detail,
        Modifier.padding(top = 8.dp, bottom = 24.dp),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    content()
}

@Composable
private fun BackButton(onClick: () -> Unit) = Surface(
    onClick,
    Modifier.padding(bottom = 20.dp).size(48.dp),
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.surfaceContainer,
    contentColor = MaterialTheme.colorScheme.primary,
) { Icon(painterResource(R.drawable.ic_back), contentDescription = "Back", Modifier.padding(12.dp)) }

@Composable
fun Group(content: @Composable ColumnScope.() -> Unit) = Surface(
    Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(20.dp),
    color = MaterialTheme.colorScheme.surfaceContainer,
) { Column(Modifier.padding(vertical = 4.dp), content = content) }

@Composable
fun Line(title: String, detail: String?, onClick: (() -> Unit)? = null, end: @Composable () -> Unit = {}) = Row(
    Modifier
        .fillMaxWidth()
        .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
        .heightIn(min = 64.dp)
        .padding(horizontal = 20.dp, vertical = 12.dp),
    horizontalArrangement = Arrangement.spacedBy(16.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        if (detail != null) {
            Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    end()
}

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
) { Text(label) }
