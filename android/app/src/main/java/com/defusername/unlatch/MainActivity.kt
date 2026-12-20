package com.defusername.unlatch

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothManager
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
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
import com.defusername.unlatch.core.EventLog
import com.defusername.unlatch.core.Settings
import com.defusername.unlatch.core.Status
import com.defusername.unlatch.protocol.LinkCode
import com.defusername.unlatch.security.Fingerprint
import com.defusername.unlatch.security.HelperAuth
import com.defusername.unlatch.security.PasswordVault
import com.defusername.unlatch.ui.activity.ActivityScreen
import com.defusername.unlatch.ui.components.UnlatchTheme
import com.defusername.unlatch.ui.home.HomeActions
import com.defusername.unlatch.ui.home.HomeScreen
import com.defusername.unlatch.ui.home.Setup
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
    private enum class Screen(val secret: Boolean = false) { HOME, COMPUTER, CODE(true), SCAN(true), PASSWORD(true), ACTIVITY }

    private val settings by lazy { Settings(this) }
    private val vault by lazy { PasswordVault(this) }
    private val auth by lazy { HelperAuth() }
    private val adapter by lazy { getSystemService(BluetoothManager::class.java).adapter }

    private var screen by mutableStateOf(Screen.HOME)
    private var setup by mutableStateOf(Setup())
    private var mayUpdate by mutableStateOf(true)

    private val askPermission = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { refresh() }
    private val askCamera = registerForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        if (allowed) screen = Screen.SCAN else toast("Without the camera, type the code instead.")
    }
    private val startSystemScreen = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { refresh() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        EventLog.open(this)
        window.decorView.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        setContent {
            UnlatchTheme {
                val status by Status.current.collectAsState()
                val update by Updater.state.collectAsState()
                val events by EventLog.events.collectAsState()
                BackHandler(screen != Screen.HOME) { if (screen == Screen.SCAN) enterCode() else goHome() }
                LaunchedEffect(screen) { hideFromScreenshots(screen.secret) }
                when (screen) {
                    Screen.HOME -> HomeScreen(setup, status, if (mayUpdate) update.text else "Tap to allow automatic updates", this)
                    Screen.COMPUTER -> ComputerScreen(::pairedComputers, ::onComputerChosen, ::makeVisible, ::goHome)
                    Screen.CODE -> CodeScreen(::onCodeEntered, ::scanCode, ::goHome)
                    Screen.SCAN -> ScanScreen(::onCodeScanned, ::enterCode)
                    Screen.PASSWORD -> PasswordScreen(setup.passwordSaved, ::onPasswordEntered, ::onPasswordDeleted, ::goHome)
                    Screen.ACTIVITY -> ActivityScreen(events, ::goHome)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    /** Reads setup again, and makes sure the service is running whenever it should be. */
    private fun refresh() {
        mayUpdate = Updater.canInstall(this)
        setup = Setup(bluetoothAllowed(), settings.computerName, auth.isLinked(), vault.hasPassword(), settings.enabled)
        if (setup.bluetoothAllowed && setup.enabled) UnlockService.start(this, UnlockService.ACTION_REFRESH)
    }

    private fun goHome() {
        screen = Screen.HOME
        refresh()
    }

    override fun allowBluetooth() = askPermission.launch(
        buildList {
            if (Build.VERSION.SDK_INT >= 31) {
                add(Manifest.permission.BLUETOOTH_CONNECT)
                add(Manifest.permission.BLUETOOTH_ADVERTISE)
            }
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
        }.toTypedArray(),
    )

    override fun chooseComputer() { screen = Screen.COMPUTER }
    override fun enterCode() { screen = Screen.CODE }
    override fun savePassword() { screen = Screen.PASSWORD }
    override fun showActivity() { screen = Screen.ACTIVITY }

    override fun update() = when {
        !mayUpdate -> startSystemScreen.launch(
            Intent(ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.fromParts("package", packageName, null)),
        )
        Updater.state.value.ready -> Updater.install(applicationContext)
        else -> Updater.check(applicationContext, thenInstall = false)
    }

    override fun setEnabled(on: Boolean) {
        settings.enabled = on
        if (!on) UnlockService.stop(this)
        refresh()
    }

    override fun unlockMac() = startActivity(Intent(this, PromptActivity::class.java))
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
        goHome()
    }

    private fun scanCode() = askCamera.launch(Manifest.permission.CAMERA) // Returns at once if already allowed.

    private fun onCodeScanned(code: String) {
        LinkCode.keyFrom(code)?.let(::onCodeEntered)
        toast("Linked to your Mac")
    }

    private fun onCodeEntered(key: ByteArray) {
        auth.link(key)
        key.fill(0)
        goHome()
    }

    private fun onPasswordEntered(password: CharArray) {
        Fingerprint.ask(this, "Protect your Mac password", CancellationSignal()) { ok ->
            val bytes = ByteArray(password.size) { password[it].code.toByte() }
            password.fill('\u0000')
            val saved = ok && runCatching { vault.save(bytes) }
                .onFailure { EventLog.add("Could not save the password: ${it.javaClass.simpleName}") }.isSuccess
            bytes.fill(0)
            toast(if (saved) "Password saved" else "Not saved. Try again.")
            if (saved) goHome()
        }
    }

    private fun onPasswordDeleted() {
        vault.delete()
        toast("Password deleted")
        goHome()
    }

    private fun bluetoothAllowed() = Build.VERSION.SDK_INT < 31 ||
        listOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_ADVERTISE)
            .all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    /** Debug builds allow screenshots, for checking the design. They must never hold a real password. */
    private fun hideFromScreenshots(hide: Boolean) =
        if (hide && applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE == 0) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()
}
