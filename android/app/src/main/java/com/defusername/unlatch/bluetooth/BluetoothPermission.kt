package com.defusername.unlatch.bluetooth

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

/** What the user must allow before any Bluetooth call. Empty before Android 12, which does not ask. */
val BLUETOOTH_PERMISSIONS: List<String> =
    if (Build.VERSION.SDK_INT < 31) emptyList()
    else listOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_ADVERTISE)

fun Context.bluetoothAllowed() =
    BLUETOOTH_PERMISSIONS.all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
