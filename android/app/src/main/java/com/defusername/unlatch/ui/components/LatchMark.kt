package com.defusername.unlatch.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp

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

/** The mark in a circle, as a picture. */
@Composable
fun MarkCircle(size: Dp, modifier: Modifier = Modifier) = Box(modifier.size(size).background(DarkCard, CircleShape), Alignment.Center) {
    LatchMark(3f, on = Brass, off = Color.Transparent, keyhole = Color.White, modifier = Modifier.size(size * 0.6f))
}
