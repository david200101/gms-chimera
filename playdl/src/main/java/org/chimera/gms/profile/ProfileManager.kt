package org.chimera.gms.profile

import android.content.Context

object ProfileManager {
    @Volatile
    private var initialized = false

    @JvmStatic
    fun ensureInitialized(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            applyRealBuild()
            initialized = true
        }
    }

    @Suppress("DEPRECATION")
    private fun applyRealBuild() {
        Build.BOARD = android.os.Build.BOARD
        Build.BOOTLOADER = android.os.Build.BOOTLOADER
        Build.BRAND = android.os.Build.BRAND
        Build.CPU_ABI = android.os.Build.CPU_ABI
        Build.CPU_ABI2 = android.os.Build.CPU_ABI2
        Build.SUPPORTED_ABIS = android.os.Build.SUPPORTED_ABIS ?: emptyArray()
        Build.DEVICE = android.os.Build.DEVICE
        Build.DISPLAY = android.os.Build.DISPLAY
        Build.FINGERPRINT = android.os.Build.FINGERPRINT
        Build.HARDWARE = android.os.Build.HARDWARE
        Build.HOST = android.os.Build.HOST
        Build.ID = android.os.Build.ID
        Build.MANUFACTURER = android.os.Build.MANUFACTURER
        Build.MODEL = android.os.Build.MODEL
        Build.PRODUCT = android.os.Build.PRODUCT
        Build.RADIO = runCatching { android.os.Build.getRadioVersion() }.getOrNull()
        Build.SERIAL = android.os.Build.SERIAL
        Build.TAGS = android.os.Build.TAGS
        Build.TIME = android.os.Build.TIME
        Build.TYPE = android.os.Build.TYPE
        Build.USER = android.os.Build.USER

        Build.VERSION.CODENAME = android.os.Build.VERSION.CODENAME
        Build.VERSION.INCREMENTAL = android.os.Build.VERSION.INCREMENTAL
        Build.VERSION.RELEASE = android.os.Build.VERSION.RELEASE
        Build.VERSION.SDK = android.os.Build.VERSION.SDK
        Build.VERSION.SDK_INT = android.os.Build.VERSION.SDK_INT
        Build.VERSION.SECURITY_PATCH = android.os.Build.VERSION.SECURITY_PATCH
    }
}
