package com.example.geoquiz.util

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat

/** Runtime permission groups the app asks for. */
object AppPermissions {
    val SMS = arrayOf(Manifest.permission.SEND_SMS, Manifest.permission.RECEIVE_SMS)
    val SEND_SMS = arrayOf(Manifest.permission.SEND_SMS)
    val LOCATION = arrayOf(
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION,
    )
}

fun Context.hasPermission(permission: String): Boolean =
    ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

/** True when every one of [permissions] is granted. */
fun Context.hasAllPermissions(vararg permissions: String): Boolean = permissions.all { hasPermission(it) }

/** True when at least one of [permissions] is granted (e.g. approximate *or* precise location). */
fun Context.hasAnyPermission(vararg permissions: String): Boolean = permissions.any { hasPermission(it) }

fun Context.hasLocationPermission(): Boolean = hasAnyPermission(*AppPermissions.LOCATION)
