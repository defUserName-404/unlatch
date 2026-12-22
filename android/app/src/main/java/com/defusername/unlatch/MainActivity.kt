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
import com.defusername.unlatch.ui.components.UnlatchTheme
import com.defusername.unlatch.ui.home.HomeActions
import com.defusername.unlatch.ui.home.HomeScreen
import com.defusername.unlatch.ui.home.Setup
import com.defusername.unlatch.ui.home.SetupScreen
import com.defusername.unlatch.ui.home.Versions
import com.defusername.unlatch.ui.settings.ComputerEntry
import com.defusername.unlatch.ui.settings.DetailsScreen
import com.defusername.unlatch.ui.settings.SettingsScreen
import com.defusername.unlatch.ui.settings.TileState
import com.defusername.unlatch.ui.setup.CodeScreen
import com.defusername.unlatch.ui.setup.ComputerScreen
import com.defusername.unlatch.ui.setup.MacAppScreen
import com.defusername.unlatch.ui.setup.PairedComputer
import com.defusername.unlatch.ui.setup.PasswordScreen
import com.defusername.unlatch.ui.setup.ScanScreen
import com.defusername.unlatch.unlock.PromptActivity
import com.defusername.unlatch.unlock.UnlockService
import com.defusername.unlatch.update.Updater

@SuppressLint("MissingPermission") // Every Bluetooth call is behind bluetoothAllowed().
class MainActivity : ComponentActivity(), HomeActions {
    private enum class Screen(val secret: Boolean = false) { HOME, SETTINGS, DETAILS, MAC_APP, COMPUTER, CODE(true), SCAN(true), PASSWORD(true), ACTIVITY }

    private val settings by lazy { Settings(this) }
    private val adapter by lazy { getSystemService(BluetoothManager::class.java).adapter }

    /** From Home to the open screen. Back leads one step to the left. */
    private var path by mutableStateOf(listOf(Screen.HOME))
    private val screen get() = path.last()

    /** The computer that [Screen.DETAILS] and the screens after it are about. May be a new one, which is not saved yet. */
    private var selected by mutableStateOf(Computer.FIRST)

    /** Setting up the selected computer: once done, go back to Home, which offers a first try. */
    private var finishing = false

    /** Never empty. */
    private var setups by mutableStateOf(listOf(Setup()))

    /** Of the [target]. */
    private var setup by mutableStateOf(Setup())

    /** The name of a computer that was just removed. */
    private var removed by mutableStateOf<String?>(null)
    private var mayUpdate by mutableStateOf(true)
    private var tile by mutableStateOf(TileState.ADDED)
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
        if (allowed) path = path + Screen.SCAN else toast("Without the camera, type the code instead.")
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
            path = getIntArray("path")!!.map(Screen.entries::get)
            selected = getString("selected")!!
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
                LaunchedEffect(linkTest) { if (linkTest == LinkTest.RIGHT) onLinked("Linked to your computer") }
                when (screen) {
                    Screen.HOME ->
                        HomeScreen(setups, states, settings.lastUnlocked, versions, this)
                    Screen.SETTINGS ->
                        SettingsScreen(setups.map(::entry), tile, update, BuildConfig.VERSION_NAME, mayUpdate, this, ::goBack)
                    Screen.DETAILS ->
                        if (setup.complete) DetailsScreen(setup.platform, setup.computer, this, ::goBack)
                        else SetupScreen(setup, state.problem, versions, settings.find(setup.id) != null, this, ::goBack)
                    Screen.MAC_APP -> MacAppScreen(setup.platform, setup.computer, otherMac(), downloadPage.removePrefix("https://"), ::shareDownloadPage, ::onMacAppReady, ::goBack)
                    Screen.COMPUTER -> ComputerScreen(setup.platform, ::pairedComputers, ::onComputerChosen, ::makeVisible, ::goBack)
                    Screen.CODE -> CodeScreen(setup.platform, scanned, linkTest, ::onCodeEntered, ::saveUnchecked, ::scanCode, ::goBack)
                    Screen.SCAN -> ScanScreen(::onCodeScanned, ::goBack)
                    Screen.PASSWORD -> PasswordScreen(setup.passwordSaved, ::onPasswordEntered, ::onPasswordDeleted, ::goBack)
                    Screen.ACTIVITY -> ActivityScreen(events, ::goBack)
                }
                removed?.let { name ->
                    OfferDialog(
                        "$name removed", "It is still paired with this phone. You can unpair it in Bluetooth settings.", "Open Bluetooth settings",
                        onYes = { removed = null; openBluetoothSettings() }, onNo = { removed = null },
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refresh()
        Updater.appOpened(applicationContext)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putIntArray("path", path.map { it.ordinal }.toIntArray())
        outState.putString("selected", selected)
    }

    /** Reads setup again, and makes sure the service is running whenever it should be. */
    private fun refresh() {
        mayUpdate = Updater.canInstall(this)
        readSetup()
        if (setup.bluetoothAllowed && setup.enabled) UnlockService.start(this, UnlockService.ACTION_REFRESH)
    }

    /** Outside the pages of one computer, the only one there is, or the one that setup is about to fill in. */
    private val target: Computer
        get() = if (Screen.DETAILS in path) settings.find(selected) ?: newComputer(selected) else settings.computersOrNew.first()

    private fun newComputer(id: String) = Computer(id, if (settings.computers.any { it.platform == Platform.MAC }) Platform.LINUX else Platform.MAC)

    /** Until this phone can move its keyboard from one Mac to another, only one can be set up. */
    private fun otherMac() = settings.computers.firstOrNull { it.platform == Platform.MAC && it.id != setup.id }?.let { it.name ?: "another one" }

    private fun entry(setup: Setup) = ComputerEntry(
        setup.id, setup.computer ?: "New computer",
        if (!setup.complete) "Finish setting it up" else setup.platform.label,
        setup.platform.icon,
    )

    private fun readSetup() {
        tile = if (settings.tileAdded) TileState.ADDED else if (Build.VERSION.SDK_INT >= 33) TileState.CAN_ADD else TileState.ADD_BY_HAND
        setups = settings.computersOrNew.map(::setupOf)
        setup = setupOf(target)
        // Home then shows the missing step.
        if (screen == Screen.SETTINGS && setups.size == 1 && !setups.first().complete) path = listOf(Screen.HOME)
        if (screen == Screen.DETAILS && finishing && setup.complete) path = listOf(Screen.HOME)
    }

    private fun setupOf(computer: Computer): Setup {
        val linked = HelperAuth(computer).isLinked(computer.platform)
        return Setup(
            computer.platform, computer.appReady || linked, bluetoothAllowed(), computer.name, linked, PasswordVault(this, computer).hasPassword(),
            settings.enabled, computer.firstTry, tile == TileState.CAN_ADD && !settings.tileOffered, computer.id,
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

    override fun getMacApp() = open(Screen.MAC_APP)
    private val downloadPage = BuildConfig.UPDATE_URL.removeSuffix("/download")

    private fun shareDownloadPage() = startActivity(
        Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, downloadPage), null),
    )

    private fun onMacAppReady(platform: Platform) {
        val before = target
        val isNew = settings.find(before.id) == null
        // Another kind of computer is another computer, so the chosen one is forgotten.
        settings.change(before) {
            if (it.platform == platform) it.copy(appReady = true)
            else it.copy(platform = platform, address = null, name = null, appReady = true)
        }
        if (platform != before.platform) {
            HelperAuth(before).unlink()
            ComputerState.clearProblem(before.id)
        }
        if (isNew || platform != before.platform) reconnect(before.id)
        goBack()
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

    override fun chooseComputer() = open(Screen.COMPUTER)
    override fun enterCode() = open(Screen.CODE)
    override fun savePassword() = open(Screen.PASSWORD)
    override fun showActivity() = open(Screen.ACTIVITY)
    override fun openSettings() = open(Screen.SETTINGS)

    override fun openComputer(id: String) {
        selected = id
        finishing = false
        open(Screen.DETAILS)
        readSetup()
        finishing = !setup.complete
    }

    override fun addComputer() = openComputer(Computer.newId())

    override fun removeComputer() {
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

    override fun fix(id: String, fix: Problem.Fix) {
        if (setups.size > 1) openComputer(id)
        open(if (fix == Problem.Fix.PASSWORD) Screen.PASSWORD else Screen.CODE)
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

    override fun unlock(id: String) = startActivity(Intent(this, PromptActivity::class.java).putExtra(UnlockService.COMPUTER, id))
    override fun connectAgain() = UnlockService.start(this, UnlockService.ACTION_TRY_AGAIN)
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
        goBack()
    }

    private fun scanCode() = askCamera.launch(Manifest.permission.CAMERA) // Returns at once if already allowed.

    private fun onCodeScanned(code: String) {
        scanned = code
        path = path.dropLast(1) // To the code screen, which tries it.
    }

    private fun onCodeEntered(keys: LinkKeys) =
        if (setup.enabled && setup.bluetoothAllowed) UnlockService.checkLink(this, setup.id, keys)
        else saveUnchecked(keys) // Asking the computer would turn Unlatch on.

    private fun saveUnchecked(keys: LinkKeys) {
        val saved = HelperAuth(target).link(keys, setup.platform)
        keys.wipe()
        if (saved) onLinked("Link code saved") else LinkTest.current.value = LinkTest.NOT_SAVED
    }

    private fun onLinked(message: String) {
        if (setup.platform == Platform.LINUX && !setup.linked) offerFirstTry() // The last step there.
        ComputerState.clearProblem(setup.id)
        toast(message)
        if (screen == Screen.CODE) goBack() else LinkTest.current.value = LinkTest.NONE
    }

    /** Android shows its own question, so nothing is added without the user. */
    override fun addTile() {
        if (Build.VERSION.SDK_INT < 33) return
        getSystemService(StatusBarManager::class.java).requestAddTileService(
            ComponentName(this, UnlockTile::class.java), "Unlock computer", Icon.createWithResource(this, R.drawable.ic_notification), mainExecutor,
        ) { result ->
            settings.tileOffered = true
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
            toast(if (saved) "Password saved" else "Not saved. Try again.")
            if (saved) {
                if (!setup.passwordSaved) offerFirstTry()
                ComputerState.clearProblem(setup.id)
                goBack()
            }
        }
    }

    private fun onPasswordDeleted() {
        PasswordVault(this, target).delete()
        toast("Password deleted")
        goBack()
    }

    /** Debug builds allow screenshots, for checking the design. They must never hold a real password. */
    private fun hideFromScreenshots(hide: Boolean) =
        if (hide && applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE == 0) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()
}
