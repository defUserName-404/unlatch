package com.defusername.unlatch.ui.setup

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.defusername.unlatch.R
import com.defusername.unlatch.ui.components.MainButton
import com.defusername.unlatch.ui.components.MarkCircle
import com.defusername.unlatch.ui.components.SecondButton
import com.defusername.unlatch.ui.components.StepBar
import com.defusername.unlatch.ui.components.StepPage
import com.defusername.unlatch.ui.home.Setup
import com.defusername.unlatch.ui.home.lockKeys

/** The end of setup. [onAddTile] is null if the tile is there already, or if Android has no way to ask. */
@Composable
fun ReadyScreen(bar: StepBar, setup: Setup, onAddTile: (() -> Unit)?, onDone: () -> Unit) = StepPage(
    bar, "${setup.name} is ready", "Lock it with ${lockKeys(setup.platform)}, then unlock it from here.",
    foot = {
        if (onAddTile != null) SecondButton("Add to Quick Settings", icon = R.drawable.ic_tile, onClick = onAddTile)
        MainButton("Done", onClick = onDone)
    },
) { Picture() }

@Composable
private fun ColumnScope.Picture() = MarkCircle(210.dp, Modifier.align(Alignment.CenterHorizontally))
