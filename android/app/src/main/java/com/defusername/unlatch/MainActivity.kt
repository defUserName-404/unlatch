package com.defusername.unlatch

import android.Manifest
import android.annotation.SuppressLint
import android.app.StatusBarManager
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.SystemClock
import android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS
import android.provider.Settings.ACTION_BLUETOOTH_SETTINGS
import android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.defusername.unlatch.bluetooth.BLUETOOTH_PERMISSIONS
import com.defusername.unlatch.bluetooth.bluetoothAllowed
import com.defusername.unlatch.bluetooth.computerIcon
import com.defusername.unlatch.core.Computer
import com.defusername.unlatch.core.ComputerState
import com.defusername.unlatch.core.EventLog
import com.defusername.unlatch.core.EventType
import com.defusername.unlatch.core.LinkTest
import com.defusername.unlatch.core.Platform
import com.defusername.unlatch.core.Problem
import com.defusername.unlatch.core.Settings
import com.defusername.unlatch.core.UpdateState
import com.defusername.unlatch.protocol.LinkKeys
import com.defusername.unlatch.security.Fingerprint
import com.defusername.unlatch.security.HelperAuth
import com.defusername.unlatch.security.PasswordVault
import com.defusername.unlatch.ui.activity.ActivityScreen
import com.defusername.unlatch.ui.components.OfferDialog
import com.defusername.unlatch.ui.components.StepBar
import com.defusername.unlatch.ui.components.UnlatchTheme
import com.defusername.unlatch.ui.home.HomeActions
import com.defusername.unlatch.ui.home.HomeScreen
import com.defusername.unlatch.ui.home.Setup
import com.defusername.unlatch.ui.home.SetupStep
import com.defusername.unlatch.ui.home.Versions
import com.defusername.unlatch.ui.home.shortState
import com.defusername.unlatch.ui.settings.DetailsActions
import com.defusername.unlatch.ui.settings.DetailsScreen
import com.defusername.unlatch.ui.settings.RemoveSheet
import com.defusername.unlatch.ui.settings.SettingsActions
import com.defusername.unlatch.ui.settings.SettingsScreen
import com.defusername.unlatch.ui.settings.TileState
import com.defusername.unlatch.ui.setup.CodeScreen
import com.defusername.unlatch.ui.setup.ComputerScreen
import com.defusername.unlatch.ui.setup.InstallScreen
import com.defusername.unlatch.ui.setup.KindScreen
import com.defusername.unlatch.ui.setup.PairedComputer
import com.defusername.unlatch.ui.setup.PasswordScreen
import com.defusername.unlatch.ui.setup.ReadyScreen
import com.defusername.unlatch.ui.setup.ScanScreen
import com.defusername.unlatch.unlock.PromptActivity
import com.defusername.unlatch.unlock.UnlockService
import com.defusername.unlatch.update.Updater

@SuppressLint("MissingPermission") // Every Bluetooth call is behind bluetoothAllowed().
class MainActivity : ComponentActivity(), HomeActions, SettingsActions, DetailsActions {
    private enum class Screen(val step: SetupStep? = null, val secret: Boolean = false) {
        HOME, SETTINGS, ACTIVITY, DETAILS,
        KIND(SetupStep.KIND), INSTALL(SetupStep.INSTALL), COMPUTER(SetupStep.CONNECT),
        SCAN(SetupStep.LINK, true), CODE(SetupStep.LINK, true), PASSWORD(SetupStep.PASSWORD, true), READY,
    }

    private val settings by lazy { Settings(this) }
    private val adapter by lazy { getSystemService(BluetoothManager::class.java).adapter }

    /** From Home to the open screen. Back leads one step to the left. */
    private var path by mutableStateOf(listOf(Screen.HOME))
    private val screen get() = path.last()

    /** The computer that the pages after Home are about. May be a new one, which is not saved yet. */
    private var selected by mutableStateOf(Computer.FIRST)

    /** Setting up the selected computer, one page after the other. Otherwise a page is there to change one thing. */
    private var adding by mutableStateOf(false)

    /** What the user said the new computer is. Saved only once Unlatch is installed on it. */
    private var kind by mutableStateOf(Platform.MAC)

    /** The computer on the card of the home screen, if the user chose one. */
    private var picked by mutableStateOf<String?>(null)
    private var leftAt = 0L

    private var setups by mutableStateOf(emptyList<Setup>())

    /** Of the [target]. */
    private var setup by mutableStateOf(Setup())
    private var askingToRemove by mutableStateOf(false)

    /** The name of a computer that was just removed. */
    private var removed by mutableStateOf<String?>(null)
    private var mayUpdate by mutableStateOf(true)
    private var tile by mutableStateOf(TileState.ADDED)
    private var settingsEnabled by mutableStateOf(true)
    private var scanned: String? = null

    private val askPermission = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        refresh()
        // Android stops asking after two refusals, and then a tap would seem to do nothing.
        if (!bluetoothAllowed() && !couldAskBefore && !canAskAgain()) {
            toast("Allow Nearby devices for Unlatch here.")
            startSystemScreen.launch(Intent(ACTION_APPLICATION_DETAILS_SETTINGS, packageUri()))
        }
    }
    private var couldAskBefore = false
    private val askCamera = registerForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        show(if (allowed) Screen.SCAN else Screen.CODE)
        if (!allowed) toast("Without the camera, type the code instead.")
    }
    private val startSystemScreen = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { refresh() }
    private val askToUpdate = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        refresh()
        if (mayUpdate) installUpdate()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        EventLog.open(this)
        savedInstanceState?.run {
            path = getStringArray("path").orEmpty().mapNotNull { name -> Screen.entries.firstOrNull { it.name == name } }.ifEmpty { listOf(Screen.HOME) }
            selected = getString("selected") ?: Computer.FIRST
            adding = getBoolean("adding")
            kind = Platform.entries.firstOrNull { it.name == getString("kind") } ?: Platform.MAC
            picked = getString("picked")
        }
        readSetup()
        window.decorView.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        setContent {
            UnlatchTheme {
                val states by ComputerState.all.collectAsState()
                val state = states[setup.id] ?: ComputerState.OFF
                val update by Updater.state.collectAsState()
                val versions = Versions(BuildConfig.VERSION_NAME, state.version, update, mayUpdate)
                val linkTest by LinkTest.current.collectAsState()
                val events by EventLog.events.collectAsState()
                BackHandler(screen != Screen.HOME) { goBack() }
                LaunchedEffect(screen) { hideFromScreenshots(screen.secret) }
                LaunchedEffect(states.mapValues { it.value.status }) { readSetup() } // The service can find that the password is gone.
                LaunchedEffect(linkTest) { if (linkTest == LinkTest.RIGHT) onLinked() }
                when (screen) {
                    Screen.HOME -> HomeScreen(setups, states, settings.lastUnlocked, picked, versions, this)
                    Screen.SETTINGS -> SettingsScreen(settingsEnabled, tile, update, BuildConfig.VERSION_NAME, mayUpdate, this, ::goBack)
                    Screen.ACTIVITY -> ActivityScreen(events, ::goBack)
                    Screen.DETAILS -> DetailsScreen(setup, shortState(setup, state), this, ::goBack)
                    Screen.KIND -> KindScreen(bar(), ::onKindChosen)
                    Screen.INSTALL -> InstallScreen(bar(), kind, downloadPage.removePrefix("https://"), ::openDownloadPage, ::shareDownloadPage, ::onInstalled)
                    Screen.COMPUTER -> ComputerScreen(bar(), setup.platform, setup.bluetoothAllowed, ::pairedComputers, ::allowBluetooth, ::onComputerChosen, ::makeVisible)
                    Screen.SCAN -> ScanScreen(bar(), setup.platform, ::onCodeScanned) { show(Screen.CODE) }
                    Screen.CODE -> CodeScreen(bar(), setup.platform, scanned, linkTest, ::onCodeEntered, ::saveUnchecked, ::scanCode)
                    Screen.PASSWORD -> PasswordScreen(bar(), ::onPasswordEntered, ::onPasswordDeleted.takeIf { setup.passwordSaved && !adding })
                    Screen.READY -> ReadyScreen(bar(), setup, ::addTile.takeIf { tile == TileState.CAN_ADD }, ::goBack)
                }
                if (askingToRemove) RemoveSheet(setup, onRemove = { askingToRemove = false; removeComputer() }, onCancel = { askingToRemove = false })
                removed?.let { name ->
                    OfferDialog(
                        "$name removed", "It is still paired with this phone. You can unpair it in Bluetooth settings.", "Open Bluetooth settings",
                        onYes = { removed = null; openBluetoothSettings() }, onNo = { removed = null },
                    )
                }
            }
        }
    }

    /** After a while away, the card again shows the computer that matters most. Not after a fingerprint prompt. */
    override fun onStart() {
        super.onStart()
        if (leftAt > 0 && SystemClock.elapsedRealtime() - leftAt > 30_000) picked = null
    }

    override fun onStop() {
        super.onStop()
        leftAt = SystemClock.elapsedRealtime()
    }

    override fun onResume() {
        super.onResume()
        refresh()
        Updater.appOpened(applicationContext)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putStringArray("path", path.map { it.name }.toTypedArray())
        outState.putString("selected", selected)
        outState.putBoolean("adding", adding)
        outState.putString("kind", kind.name)
        outState.putString("picked", picked)
    }

    /** Reads setup again, and makes sure the service is running whenever it should be. */
    private fun refresh() {
        mayUpdate = Updater.canInstall(this)
        readSetup()
        if (setup.bluetoothAllowed && setup.enabled) UnlockService.start(this, UnlockService.ACTION_REFRESH)
    }

    private val target: Computer get() = settings.find(selected) ?: Computer(selected)

    /** What a page of setup has on top. */
    private fun bar(): StepBar {
        if (!adding) return StepBar(0, 0, ::goBack)
        val steps = Setup.steps(if (screen.step == SetupStep.INSTALL) kind else setup.platform)
        val step = screen.step?.let { steps.indexOf(it) + 1 } ?: steps.size
        val saved = screen != Screen.READY && settings.find(selected) != null
        return StepBar(step, steps.size, ::goBack, ::askToRemove.takeIf { saved })
    }

    private fun readSetup() {
        tile = if (settings.tileAdded) TileState.ADDED else if (Build.VERSION.SDK_INT >= 33) TileState.CAN_ADD else TileState.ADD_BY_HAND
        settingsEnabled = settings.enabled
        setups = settings.computers.map(::setupOf)
        setup = setupOf(target)
    }

    private fun setupOf(computer: Computer): Setup {
        val linked = HelperAuth(computer).isLinked(computer.platform)
        return Setup(
            computer.platform, computer.appReady || linked, bluetoothAllowed(), computer.name, linked, PasswordVault(this, computer).hasPassword(),
            settings.enabled, computer.firstTry, computer.id,
        )
    }

    private fun offerFirstTry() = settings.change(target) { it.copy(firstTry = true) }

    /** Tells the service that this computer was added, changed or removed. Not if Unlatch is off: that would turn it on. */
    private fun reconnect(id: String) {
        if (settings.enabled && bluetoothAllowed()) UnlockService.start(this, UnlockService.ACTION_RECONNECT, id)
    }

    private fun goBack() {
        scanned = null
        LinkTest.current.value = LinkTest.NONE // Leaving the code screen gives up its check.
        if (path.size > 1) path = path.dropLast(1)
        refresh()
    }

    private fun open(next: Screen) {
        scanned = null
        path = path + next
    }

    /** The two ways to enter the code take each other's place, so Back leads to what was before both. */
    private fun show(way: Screen) {
        scanned = null
        LinkTest.current.value = LinkTest.NONE
        path = path - setOf(Screen.SCAN, Screen.CODE) + way
    }

    /** After a page of setup, on to the next step that is still to do. After changing one thing, back to where that began. */
    private fun advance() {
        scanned = null
        LinkTest.current.value = LinkTest.NONE
        refresh()
        path = path - setOf(Screen.SCAN, Screen.CODE)
        if (!adding) {
            path = path - setOf(Screen.PASSWORD)
            return
        }
        when (setup.next) {
            SetupStep.KIND, SetupStep.INSTALL -> open(Screen.KIND)
            SetupStep.CONNECT -> open(Screen.COMPUTER)
            SetupStep.LINK -> scanCode()
            SetupStep.PASSWORD -> open(Screen.PASSWORD)
            null -> {
                picked = setup.id
                path = listOf(Screen.HOME, Screen.READY)
            }
        }
    }

    private fun select(id: String, toAdd: Boolean) {
        selected = id
        adding = toAdd
        readSetup()
        kind = setup.platform
    }

    /** The first one has a fixed id, because the service gets the keyboard ready for it before it is saved. */
    override fun addComputer() {
        select(if (settings.computers.isEmpty()) Computer.FIRST else Computer.newId(), toAdd = true)
        open(Screen.KIND)
    }

    override fun continueSetup(id: String) {
        select(id, toAdd = true)
        advance()
    }

    private fun onKindChosen(platform: Platform) {
        kind = platform
        open(Screen.INSTALL)
    }

    private val downloadPage = BuildConfig.UPDATE_URL.removeSuffix("/download")

    private fun openDownloadPage() {
        runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(downloadPage))) }
            .onFailure { toast("No browser to open it with.") }
    }

    private fun shareDownloadPage() = startActivity(
        Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, downloadPage), null),
    )

    private fun onInstalled() {
        val before = target
        val isNew = settings.find(before.id) == null
        val changed = kind != before.platform
        // Another kind of computer is another computer, so the chosen one is forgotten.
        settings.change(before) {
            if (changed) it.copy(platform = kind, address = null, name = null, appReady = true) else it.copy(appReady = true)
        }
        if (changed) {
            HelperAuth(before).unlink()
            PasswordVault(this, before).delete()
            ComputerState.clearProblem(before.id)
        }
        if (isNew || changed) reconnect(before.id)
        advance()
        if (!setup.bluetoothAllowed) allowBluetooth()
    }

    override fun allowBluetooth() {
        couldAskBefore = canAskAgain()
        askPermission.launch(
            buildList {
                addAll(BLUETOOTH_PERMISSIONS)
                if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
            }.toTypedArray(),
        )
    }

    private fun canAskAgain() = BLUETOOTH_PERMISSIONS.any(::shouldShowRequestPermissionRationale)

    override fun showActivity() = open(Screen.ACTIVITY)
    override fun openSettings() = open(Screen.SETTINGS)
    override fun linkAgain() = scanCode()
    override fun changePassword() = open(Screen.PASSWORD)
    override fun askToRemove() { askingToRemove = true }

    override fun pick(id: String) { picked = id }

    override fun openComputer(id: String) {
        select(id, toAdd = false)
        open(Screen.DETAILS)
    }

    private fun removeComputer() {
        val computer = target
        settings.remove(computer.id)
        HelperAuth(computer).unlink()
        PasswordVault(this, computer).delete()
        ComputerState.remove(computer.id)
        reconnect(computer.id) // Which ends the connection to it.
        path = listOf(Screen.HOME)
        if (computer.address != null) removed = computer.name ?: "Computer"
        refresh()
    }

    /** With several Macs, the keyboard may be with another one. */
    override fun connect(id: String) {
        val macs = setups.filter { it.complete && it.platform == Platform.MAC }
        if (macs.size > 1 && macs.any { it.id == id }) UnlockService.start(this, UnlockService.ACTION_USE_KEYBOARD, id)
        UnlockService.start(this, UnlockService.ACTION_TRY_AGAIN)
    }

    override fun fix(id: String, fix: Problem.Fix) {
        select(id, toAdd = false)
        if (fix == Problem.Fix.PASSWORD) open(Screen.PASSWORD) else scanCode()
    }

    override fun checkForUpdates() =
        if (Updater.state.value.step == UpdateState.Step.READY) installUpdate()
        else Updater.check(applicationContext, Updater.Then.WAIT)

    override fun allowUpdates() = startSystemScreen.launch(updatePermission())
    private fun updatePermission() = Intent(ACTION_MANAGE_UNKNOWN_APP_SOURCES, packageUri())
    private fun packageUri() = Uri.fromParts("package", packageName, null)

    override fun installUpdate(): Unit = when {
        !mayUpdate -> askToUpdate.launch(updatePermission()) // Goes on by itself once allowed.
        Updater.state.value.step == UpdateState.Step.READY -> Updater.install(applicationContext)
        else -> Updater.check(applicationContext, Updater.Then.INSTALL_FOR_USER)
    }

    override fun setEnabled(on: Boolean) {
        settings.enabled = on
        if (!on) UnlockService.stop(this)
        refresh()
    }

    override fun unlock(id: String) {
        picked = id // So the card stays with it, also once it is unlocked.
        startActivity(Intent(this, PromptActivity::class.java).putExtra(UnlockService.COMPUTER, id))
    }
    override fun turnBluetoothOn() = startSystemScreen.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
    override fun openBluetoothSettings() = startSystemScreen.launch(Intent(ACTION_BLUETOOTH_SETTINGS))
    private fun makeVisible() = startSystemScreen.launch(Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE))

    private fun pairedComputers(): List<PairedComputer> =
        if (!bluetoothAllowed()) emptyList()
        else adapter.bondedDevices
            .filter { isComputer(it.bluetoothClass?.majorDeviceClass) }
            .filter { paired -> settings.computers.none { it.address == paired.address && it.id != setup.id } }
            .map { PairedComputer(it.address, it.name ?: it.address, computerIcon(it.address)) }

    /** Some Linux computers do not say what they are. */
    private fun isComputer(kind: Int?) = kind == BluetoothClass.Device.Major.COMPUTER || (
        setup.platform == Platform.LINUX &&
            (kind == null || kind == BluetoothClass.Device.Major.UNCATEGORIZED || kind == BluetoothClass.Device.Major.MISC)
        )

    private fun onComputerChosen(paired: PairedComputer) {
        settings.change(target) { it.copy(address = paired.address, name = paired.name) }
        reconnect(setup.id)
        advance()
    }

    /** Goes to the camera, or to typing the code if the user does not allow it. */
    private fun scanCode() = askCamera.launch(Manifest.permission.CAMERA) // Returns at once if already allowed.

    private fun onCodeScanned(code: String) {
        show(Screen.CODE)
        scanned = code // Which that page tries by itself.
    }

    private fun onCodeEntered(keys: LinkKeys) = when {
        setup.enabled && setup.bluetoothAllowed -> UnlockService.checkLink(this, setup.id, keys)
        setup.platform == Platform.MAC -> saveUnchecked(keys) // Asking the computer would turn Unlatch on.
        else -> {
            keys.wipe()
            toast("Turn on Use Unlatch in Settings first.")
        }
    }

    /** Only for a Mac. Linux has to take the key of this phone. */
    private fun saveUnchecked(keys: LinkKeys) {
        val saved = HelperAuth(target).link(keys)
        keys.wipe()
        if (saved) onLinked() else LinkTest.current.value = LinkTest.NOT_SAVED
    }

    private fun onLinked() {
        if (setup.platform == Platform.LINUX && !setup.linked) offerFirstTry() // The last step there.
        ComputerState.clearProblem(setup.id)
        if (!adding) toast("Linked to ${setup.name}")
        if (screen == Screen.CODE) advance() else LinkTest.current.value = LinkTest.NONE
    }

    /** Android shows its own question, so nothing is added without the user. */
    override fun addTile() {
        if (Build.VERSION.SDK_INT < 33) return
        getSystemService(StatusBarManager::class.java).requestAddTileService(
            ComponentName(this, UnlockTile::class.java), "Unlock computer", Icon.createWithResource(this, R.drawable.ic_notification), mainExecutor,
        ) { result ->
            if (result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED ||
                result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED
            ) settings.tileAdded = true
            else toast("You can also edit your Quick Settings tiles and add Unlock computer.")
            readSetup()
        }
    }

    private fun onPasswordEntered(password: CharArray) {
        Fingerprint.ask(this, "Protect your Mac password", CancellationSignal()) { ok ->
            val bytes = ByteArray(password.size) { password[it].code.toByte() }
            password.fill('\u0000')
            val saved = ok && runCatching { PasswordVault(this, target).save(bytes) }
                .onFailure { EventLog.add(EventType.PROBLEM, "Could not save the password: ${it.javaClass.simpleName}") }.isSuccess
            bytes.fill(0)
            if (!saved || !adding) toast(if (saved) "Password saved" else "Not saved. Try again.")
            if (saved) {
                if (!setup.passwordSaved) offerFirstTry()
                ComputerState.clearProblem(setup.id)
                advance()
            }
        }
    }

    private fun onPasswordDeleted() {
        PasswordVault(this, target).delete()
        toast("Password deleted")
        path = listOf(Screen.HOME) // Which shows that one is needed.
        refresh()
    }

    /** Debug builds allow screenshots, for checking the design. They must never hold a real password. */
    private fun hideFromScreenshots(hide: Boolean) =
        if (hide && applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE == 0) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()
}
