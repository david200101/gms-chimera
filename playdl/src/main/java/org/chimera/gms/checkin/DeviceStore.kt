package org.chimera.gms.checkin

import android.content.Context

object DeviceStore {
    private const val PREFS = "checkin"
    private const val KEY_ANDROID_ID = "android_id"
    private const val KEY_SECURITY_TOKEN = "security_token"
    private const val KEY_DIGEST = "digest"
    private const val KEY_LAST_CHECKIN = "last_checkin"
    private const val KEY_VERSION_INFO = "version_info"
    private const val KEY_DEVICE_DATA_VERSION_INFO = "device_data_version_info"

    const val INITIAL_DIGEST = "1-929a0dca0eee55513280171a8585da7dcd3700f8"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    var Context.androidId: Long
        get() = prefs(this).getLong(KEY_ANDROID_ID, 0L)
        set(value) { prefs(this).edit().putLong(KEY_ANDROID_ID, value).apply() }

    var Context.securityToken: Long
        get() = prefs(this).getLong(KEY_SECURITY_TOKEN, 0L)
        set(value) { prefs(this).edit().putLong(KEY_SECURITY_TOKEN, value).apply() }

    var Context.digest: String
        get() = prefs(this).getString(KEY_DIGEST, INITIAL_DIGEST) ?: INITIAL_DIGEST
        set(value) { prefs(this).edit().putString(KEY_DIGEST, value).apply() }

    var Context.lastCheckin: Long
        get() = prefs(this).getLong(KEY_LAST_CHECKIN, 0L)
        set(value) { prefs(this).edit().putLong(KEY_LAST_CHECKIN, value).apply() }

    var Context.versionInfo: String
        get() = prefs(this).getString(KEY_VERSION_INFO, "") ?: ""
        set(value) { prefs(this).edit().putString(KEY_VERSION_INFO, value).apply() }

    var Context.deviceDataVersionInfo: String
        get() = prefs(this).getString(KEY_DEVICE_DATA_VERSION_INFO, "") ?: ""
        set(value) { prefs(this).edit().putString(KEY_DEVICE_DATA_VERSION_INFO, value).apply() }

    fun androidIdOf(context: Context): Long = context.androidId

    fun isCheckedIn(context: Context): Boolean = context.androidId != 0L
}
