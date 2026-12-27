package com.timestamp.pro

import android.content.Context
import android.provider.Settings

class LicenseManager(private val context: Context) {
    private val prefs = context.getSharedPreferences("ts_license_prefs", Context.MODE_PRIVATE)

    fun deviceId(): String =
        Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID) ?: "unknown"

    fun isAuthorized(): Boolean =
        prefs.getBoolean("verified", true)

    fun setVerified(verified: Boolean) {
        prefs.edit().putBoolean("verified", verified).apply()
    }
}
