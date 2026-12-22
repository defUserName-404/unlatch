package com.defusername.unlatch.ui.home

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.defusername.unlatch.R
import com.defusername.unlatch.core.ComputerState
import com.defusername.unlatch.core.Problem
import com.defusername.unlatch.core.Status
import com.defusername.unlatch.core.UpdateState
import com.defusername.unlatch.core.UpdateState.Step
import com.defusername.unlatch.ui.components.BarButton
import com.defusername.unlatch.ui.components.Brass
import com.defusername.unlatch.ui.components.DarkCard
import com.defusername.unlatch.ui.components.Group
import com.defusername.unlatch.ui.components.LatchMark
import com.defusername.unlatch.ui.components.Line
import com.defusername.unlatch.ui.components.MainButton
import com.defusername.unlatch.ui.components.MarkCircle
import com.defusername.unlatch.ui.components.OnBrass
import com.defusername.unlatch.ui.components.PAGE_MARGIN
import com.defusername.unlatch.ui.components.Page
import com.defusername.unlatch.ui.components.SmallButton
import kotlinx.coroutines.delay

/** The two apps' versions, and what the updater is doing. */
data class Versions(val phone: String, val mac: String?, val update: UpdateState, val mayUpdate: Boolean)

interface HomeActions {
    fun openSettings()
    fun setEnabled(on: Boolean)
    fun installUpdate()
    fun allowBluetooth()
    fun turnBluetoothOn()
    fun openBluetoothSettings()

    /** Starts setting up a new one. */
    fun addComputer()

    /** Goes on with setting up a computer, at the first step that is still to do. */
    fun continueSetup(id: String)
    fun openComputer(id: String)

    /** Shows it on the card. Nothing else. */
    fun pick(id: String)
    fun unlock(id: String)
    fun connect(id: String)

    /** Leads to where the link code or password of that computer can be entered again. */
    fun fix(id: String, fix: Problem.Fix)
}

/** One computer on the card, and a tile for each. [picked] is the one whose tile the user tapped. */
@Composable
fun HomeScreen(setups: List<Setup>, states: Map<String, ComputerState>, lastUnlocked: String?, picked: String?, versions: Versions, actions: HomeActions) =
    Page("Unlatch", action = { BarButton(R.drawable.ic_settings, "Settings", actions::openSettings) }) {
        val front = onCard(setups, states, lastUnlocked, picked)
        if (front == null) {
            UpdateCard(versions, actions::installUpdate)
            Welcome(actions::addComputer)
            return@Page
        }
        val state = states[front.id] ?: ComputerState.OFF
        ComputerCard(front, state, versions.copy(mac = state.version), actions)
        if (state.status != Status.PHONE_TOO_OLD) UpdateCard(versions, actions::installUpdate) // The card offers it then.
        ComputersTitle(actions::addComputer)
        Tiles(setups, states, front.id, actions::pick)
    }

@Composable
private fun Welcome(onAdd: () -> Unit) = Column(
    Modifier.fillMaxWidth().padding(top = 72.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
) {
    MarkCircle(180.dp)
    Text("Unlock with a touch", Modifier.padding(top = 32.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.headlineMedium)
    Text(
        "Your fingerprint, for your Mac and Linux computers.",
        Modifier.padding(top = 10.dp, bottom = 56.dp, start = 24.dp, end = 24.dp),
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    MainButton("Add a computer", icon = R.drawable.ic_add, onClick = onAdd)
}

@Composable
private fun ComputerCard(setup: Setup, state: ComputerState, versions: Versions, actions: HomeActions) {
    var looking by remember(setup.id) { mutableStateOf(Looking.NO) }
    LaunchedEffect(setup.id, state.status) { looking = Looking.NO }
    LaunchedEffect(looking) {
        if (looking == Looking.NOW) {
            delay(8_000)
            looking = Looking.FAILED
        }
    }
    val text = cardText(setup, state, versions, looking)
    val tap: (() -> Unit)? = text.tap?.let { tap ->
        {
            when (tap) {
                CardTap.UNLOCK -> actions.unlock(setup.id)
                CardTap.CONNECT -> { looking = Looking.NOW; actions.connect(setup.id) }
                CardTap.TURN_ON -> actions.setEnabled(true)
                CardTap.BLUETOOTH_ON -> actions.turnBluetoothOn()
                CardTap.BLUETOOTH_SETTINGS -> actions.openBluetoothSettings()
                CardTap.ALLOW_BLUETOOTH -> actions.allowBluetooth()
                CardTap.UPDATE -> actions.installUpdate()
                CardTap.SET_UP -> actions.continueSetup(setup.id)
                CardTap.LINK -> actions.fix(setup.id, Problem.Fix.LINK)
                CardTap.PASSWORD -> actions.fix(setup.id, Problem.Fix.PASSWORD)
            }
        }
    }
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(36.dp), color = DarkCard, contentColor = Color.White) {
        Column {
            NameButton(setup) { if (setup.complete) actions.openComputer(setup.id) else actions.continueSetup(setup.id) }
            // All of the card below the name is one button.
            Column(
                Modifier.fillMaxWidth()
                    .then(if (tap == null) Modifier else Modifier.clickable(role = Role.Button, onClick = tap))
                    .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
                    .padding(start = 24.dp, end = 24.dp, bottom = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                MarkWithPadlock(
                    open = isUnlocked(setup, state),
                    busy = state.status == Status.UNLOCKING,
                    strong = state.status == Status.UNLOCKING || text.tap == CardTap.UNLOCK || isUnlocked(setup, state),
                )
                Text(text.title, textAlign = TextAlign.Center, style = MaterialTheme.typography.headlineMedium, fontStyle = FontStyle.Italic)
                Text(
                    text.detail,
                    Modifier.padding(top = 4.dp),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color.White.copy(alpha = 0.8f),
                )
                if (text.button != null) CardButton(text.button, tap)
            }
        }
    }
}

/** Which computer the card is about. Opens its page. */
@Composable
private fun NameButton(setup: Setup, onClick: () -> Unit) = Row(
    Modifier.padding(start = 14.dp, end = 14.dp, top = 14.dp).fillMaxWidth().clip(CircleShape).background(Color.White.copy(alpha = 0.09f)).clickable(role = Role.Button, onClick = onClick)
        .heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 8.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Icon(painterResource(setup.platform.icon), contentDescription = setup.platform.label, Modifier.size(22.dp))
    Text(setup.name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
    Icon(painterResource(R.drawable.ic_forward), contentDescription = null, Modifier.size(20.dp))
}

/**
 * The mark in two circles, with a padlock on it that is open only while the computer is unlocked. The ridges light up
 * one after the other during an unlock.
 */
@Composable
private fun MarkWithPadlock(open: Boolean, busy: Boolean, strong: Boolean) = Box(
    Modifier.padding(vertical = 20.dp).size(196.dp).background(Color.White.copy(alpha = 0.035f), CircleShape),
    contentAlignment = Alignment.Center,
) {
    val lit by animateFloatAsState(if (open) 3f else if (busy) 2f else 0f, tween(900), label = "ridges")
    Box(Modifier.size(168.dp).background(Color.White.copy(alpha = 0.07f), CircleShape), Alignment.Center) {
        LatchMark(
            lit, on = Brass, off = Color.White.copy(alpha = 0.26f), keyhole = Color.White.copy(alpha = if (strong) 1f else 0.45f),
            modifier = Modifier.size(92.dp),
        )
    }
    Box(
        Modifier.align(Alignment.BottomEnd).padding(18.dp).size(48.dp).background(DarkCard, CircleShape).padding(4.dp)
            .background(if (open) Brass else Color.White.copy(alpha = 0.2f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painterResource(if (open) R.drawable.ic_lock_open else R.drawable.ic_lock),
            contentDescription = null,
            Modifier.size(22.dp),
            tint = if (open) OnBrass else Color.White.copy(alpha = if (strong) 1f else 0.6f),
        )
    }
}

@Composable
private fun CardButton(label: String, onClick: (() -> Unit)?) = Button(
    onClick ?: {},
    Modifier.padding(top = 20.dp).heightIn(min = 52.dp),
    enabled = onClick != null,
    colors = ButtonDefaults.buttonColors(
        containerColor = Brass,
        contentColor = OnBrass,
        disabledContainerColor = Color.White.copy(alpha = 0.16f),
        disabledContentColor = Color.White,
    ),
) { Text(label) }

@Composable
private fun ComputersTitle(onAdd: () -> Unit) = Row(
    Modifier.fillMaxWidth().padding(start = 4.dp, top = 16.dp, bottom = 4.dp),
    Arrangement.SpaceBetween,
    Alignment.CenterVertically,
) {
    Text("Computers", Modifier.semantics { heading() }, style = MaterialTheme.typography.labelLarge)
    TextButton(onAdd, Modifier.semantics { contentDescription = "Add a computer" }) {
        Icon(painterResource(R.drawable.ic_add), contentDescription = null, Modifier.size(20.dp))
        Text("Add", Modifier.padding(start = 6.dp), style = MaterialTheme.typography.labelLarge)
    }
}

/** All tiles have the same width, however many there are. They scroll sideways, up to the edges of the screen. */
@Composable
private fun Tiles(setups: List<Setup>, states: Map<String, ComputerState>, shown: String, onPick: (String) -> Unit) = BoxWithConstraints {
    val density = LocalDensity.current
    val fitting = if (density.fontScale > 1.3f) 2 else 3
    val width = (maxWidth + TILE_GAP) / fitting - TILE_GAP
    val visible = maxWidth
    val scroll = rememberScrollState()
    val index = setups.indexOfFirst { it.id == shown }
    LaunchedEffect(index, setups.size, width) {
        val start = with(density) { ((width + TILE_GAP) * index).roundToPx() }
        val hidden = start + with(density) { (width - visible).roundToPx() }
        if (start < scroll.value) scroll.animateScrollTo(start) else if (hidden > scroll.value) scroll.animateScrollTo(hidden)
    }
    Row(
        Modifier.requiredWidth(visible + PAGE_MARGIN * 2).horizontalScroll(scroll).padding(horizontal = PAGE_MARGIN).height(IntrinsicSize.Min),
        Arrangement.spacedBy(TILE_GAP),
    ) {
        setups.forEach { setup ->
            Tile(setup, states[setup.id] ?: ComputerState.OFF, setup.id == shown, Modifier.width(width)) { onPick(setup.id) }
        }
    }
}

/** The padlock says locked or unlocked. Only anything else is written out. */
@Composable
private fun Tile(setup: Setup, state: ComputerState, shown: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val open = isUnlocked(setup, state)
    val text = shortState(setup, state)
    val padlockSaysIt = open || text == "Locked"
    Surface(
        modifier.fillMaxHeight().heightIn(min = 120.dp),
        shape = TileShape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(2.dp, if (shown) MaterialTheme.colorScheme.primary else Color.Transparent),
    ) {
        Column(
            Modifier.selectable(shown, role = Role.RadioButton, onClick = onClick).padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Icon(painterResource(setup.platform.icon), contentDescription = setup.platform.label, Modifier.size(26.dp))
                StateIcon(if (open) R.drawable.ic_lock_open else R.drawable.ic_lock, text.takeIf { padlockSaysIt }, strong = open || state.status == Status.LOCKED)
            }
            Column(Modifier.padding(top = 16.dp), Arrangement.spacedBy(4.dp)) {
                Text(setup.name, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium)
                if (!padlockSaysIt) {
                    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun StateIcon(@DrawableRes icon: Int, description: String?, strong: Boolean) = Icon(
    painterResource(icon), description, Modifier.size(20.dp),
    tint = if (strong) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline,
)

private val TileShape = RoundedCornerShape(24.dp)
private val TILE_GAP = 8.dp

/** An update that can wait. Unlocking keeps working. */
@Composable
private fun UpdateCard(versions: Versions, onInstall: () -> Unit) {
    val update = versions.update
    if (update.step != Step.READY && update.step != Step.INSTALLING && update.step != Step.INSTALL_FAILED) return
    val name = update.version?.let { "Version $it" } ?: "An update"
    Spacer(Modifier.height(14.dp))
    Group {
        Line(
            when (update.step) {
                Step.INSTALLING -> "Installing…"
                Step.INSTALL_FAILED -> "Update not installed"
                else -> "$name is ready"
            },
            when {
                update.step == Step.INSTALLING -> "Unlatch closes for a moment"
                update.step == Step.INSTALL_FAILED -> "$name is still waiting"
                !versions.mayUpdate -> "Android first asks you to allow it"
                else -> "Takes a few seconds"
            },
        ) { if (!update.busy) SmallButton(if (update.step == Step.READY) "Install" else "Try again", onInstall) }
    }
}
