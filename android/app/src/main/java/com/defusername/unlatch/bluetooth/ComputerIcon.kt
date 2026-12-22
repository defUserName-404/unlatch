package com.defusername.unlatch.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothManager
import android.content.Context
import androidx.annotation.DrawableRes
import com.defusername.unlatch.R

/**
 * A laptop or a desktop, as the computer said when it was paired. A desktop if it did not say. Only for one that
 * is not chosen yet: Bluetooth does not tell what it runs. After that, use the icon of its platform.
 */
@DrawableRes
@SuppressLint("MissingPermission") // Checked first.
fun Context.computerIcon(address: String?): Int {
    val adapter = getSystemService(BluetoothManager::class.java).adapter
    val laptop = address != null && adapter != null && bluetoothAllowed() &&
        adapter.getRemoteDevice(address).bluetoothClass?.deviceClass == BluetoothClass.Device.COMPUTER_LAPTOP
    return if (laptop) R.drawable.ic_laptop else R.drawable.ic_desktop
}
