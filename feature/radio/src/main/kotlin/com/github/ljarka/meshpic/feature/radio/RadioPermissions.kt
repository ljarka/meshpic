package com.github.ljarka.meshpic.feature.radio

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

/** Before Android 12 a Bluetooth search needs the location permission. */
internal val radioPermissions: Array<String> =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
    } else {
        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
    }

internal fun Context.hasRadioPermissions(): Boolean =
    radioPermissions.all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
