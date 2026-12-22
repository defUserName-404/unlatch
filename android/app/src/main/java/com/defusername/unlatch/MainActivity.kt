package com.defusername.unlatch

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothManager
import android.content.Intent
import android.content.pm.ApplicationInfo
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
import com.defusername.unlatch.core.EventLog
import com.defusername.unlatch.core.Problem
import com.defusername.unlatch.core.Settings
import com.defusername.unlatch.core.Status
import com.defusername.unlatch.core.UpdateState
import com.defusername.unlatch.protocol.LinkCode
import com.defusername.unlatch.security.Fingerprint
import com.defusername.unlatch.security.HelperAuth
import com.defusername.unlatch.security.PasswordVault
import com.defusername.unlatch.ui.activity.ActivityScreen
import com.defusername.unlatch.ui.components.UnlatchTheme
import com.defusername.unlatch.ui.home.HomeActions
import com.defusername.unlatch.ui.home.HomeScreen
import com.defusername.unlatch.ui.home.Setup
import com.defusername.unlatch.ui.home.Versions
import com.defusername.unlatch.ui.settings.SettingsScreen
import com.defusername.unlatch.ui.setup.CodeScreen
import com.defusername.unlatch.ui.setup.Computer
import com.defusername.unlatch.ui.setup.ComputerScreen
import com.defusername.unlatch.ui.setup.PasswordScreen
import com.defusername.unlatch.ui.setup.ScanScreen
import com.defusername.unlatch.unlock.PromptActivity
import com.defusername.unlatch.unlock.UnlockService
import com.defusername.unlatch.update.Updater

@SuppressLint("MissingPermission") // Every Bluetooth call is behind bluetoothAllowed().
class MainActivity : ComponentActivity(), HomeActions {
    private enum class Screen(val secret: Boolean = false) { HOME, SETTINGS, COMPUTER, CODE(true), SCAN(true), PASSWORD(true), ACTIVITY }

    private val settings by lazy { Settings(this) }
    private val vault by lazy { PasswordVault(this) }
    private val auth by lazy { HelperAuth() }
    private val adapter by lazy { getSystemService(BluetoothManager::class.java).adapter }

    private var screen by mutableStateOf(Screen.HOME)

    /** Where Back leads from a screen that both Home and Settings can open. */
    private var parent = Screen.HOME
    private var setup by mutableStateOf(Setup())
    private var mayUpdate by mutableStateOf(true)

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
        if (allowed) screen = Screen.SCAN else toast("Without the camera, type the code instead.")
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
            screen = Screen.entries[getInt("screen")]
            parent = Screen.entries[getInt("parent")]
        }
        window.decorView.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        setContent {
            UnlatchTheme {
                val status by Status.current.collectAsState()
                val update by Updater.state.collectAsState()
                val problem by Problem.current.collectAsState()
                val macVersion by Status.macVersion.collectAsState()
                val events by EventLog.events.collectAsState()
                BackHandler(screen != Screen.HOME) { goBack() }
                LaunchedEffect(screen) { hideFromScreenshots(screen.secret) }
                LaunchedEffect(status) { readSetup() } // The service can find that the password is gone.
                when (screen) {
                    Screen.HOME ->
                        HomeScreen(setup, status, problem, Versions(BuildConfig.VERSION_NAME, macVersion, update, mayUpdate), this)
                    Screen.SETTINGS ->
                        SettingsScreen(setup.computer, update, BuildConfig.VERSION_NAME, mayUpdate, this, ::goBack)
                    Screen.COMPUTER -> ComputerScreen(::pairedComputers, ::onComputerChosen, ::makeVisible, ::goBack)
                    Screen.CODE -> CodeScreen(::onCodeEntered, ::scanCode, ::goBack)
                    Screen.SCAN -> ScanScreen(::onCodeScanned, ::goBack)
                    Screen.PASSWORD -> PasswordScreen(setup.passwordSaved, ::onPasswordEntered, ::onPasswordDeleted, ::goBack)
                    Screen.ACTIVITY -> ActivityScreen(events, ::goBack)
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
        outState.putInt("screen", screen.ordinal)
        outState.putInt("parent", parent.ordinal)
    }

    /** Reads setup again, and makes sure the service is running whenever it should be. */
    private fun refresh() {
        mayUpdate = Updater.canInstall(this)
        readSetup()
        if (setup.bluetoothAllowed && setup.enabled) UnlockService.start(this, UnlockService.ACTION_REFRESH)
    }

    private fun readSetup() {
        setup = Setup(bluetoothAllowed(), settings.computerName, auth.isLinked(), vault.hasPassword(), settings.enabled)
        if (!setup.complete && screen == Screen.SETTINGS) screen = Screen.HOME // Which shows the missing step.
    }

    private fun goBack() {
        screen = when (screen) {
            Screen.SCAN -> Screen.CODE
            Screen.SETTINGS -> Screen.HOME
            else -> parent
        }
        refresh()
    }

    private fun open(next: Screen) {
        if (screen == Screen.HOME || screen == Screen.SETTINGS) parent = screen
        screen = next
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
    override fun openSettings() { screen = Screen.SETTINGS }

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

    override fun unlockMac() = startActivity(Intent(this, PromptActivity::class.java))
    override fun connectAgain() = UnlockService.start(this, UnlockService.ACTION_TRY_AGAIN)
    override fun turnBluetoothOn() = startSystemScreen.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
    override fun openBluetoothSettings() = startSystemScreen.launch(Intent(ACTION_BLUETOOTH_SETTINGS))
    private fun makeVisible() = startSystemScreen.launch(Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE))

    private fun pairedComputers(): List<Computer> =
        if (!bluetoothAllowed()) emptyList()
        else adapter.bondedDevices
            .filter { it.bluetoothClass?.majorDeviceClass == BluetoothClass.Device.Major.COMPUTER }
            .map { Computer(it.address, it.name ?: it.address) }

    private fun onComputerChosen(computer: Computer) {
        settings.chooseComputer(computer.address, computer.name)
        UnlockService.start(this, UnlockService.ACTION_RECONNECT)
        goBack()
    }

    private fun scanCode() = askCamera.launch(Manifest.permission.CAMERA) // Returns at once if already allowed.

    private fun onCodeScanned(code: String) {
        LinkCode.keyFrom(code)?.let(::onCodeEntered)
    }

    private fun onCodeEntered(key: ByteArray) {
        auth.link(key)
        key.fill(0)
        Problem.current.value = null
        toast("Linked to your Mac")
        screen = parent
        refresh()
    }

    private fun onPasswordEntered(password: CharArray) {
        Fingerprint.ask(this, "Protect your Mac password", CancellationSignal()) { ok ->
            val bytes = ByteArray(password.size) { password[it].code.toByte() }
            password.fill('\u0000')
            val saved = ok && runCatching { vault.save(bytes) }
                .onFailure { EventLog.add("Could not save the password: ${it.javaClass.simpleName}") }.isSuccess
            bytes.fill(0)
            toast(if (saved) "Password saved" else "Not saved. Try again.")
            if (saved) {
                Problem.current.value = null
                goBack()
            }
        }
    }

    private fun onPasswordDeleted() {
        vault.delete()
        toast("Password deleted")
        goBack()
    }

    /** Debug builds allow screenshots, for checking the design. They must never hold a real password. */
    private fun hideFromScreenshots(hide: Boolean) =
        if (hide && applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE == 0) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()
}
