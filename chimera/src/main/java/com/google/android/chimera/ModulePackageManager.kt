package com.google.android.chimera

import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.util.Log
import org.chimera.utils.PackageManagerWrapper

/**
 * PackageManager wrapper that handles privileged flags gracefully.
 *
 * Real GMS is a system app with special permissions, so it can use flags like:
 * - MATCH_HIDDEN_UNTIL_INSTALLED_COMPONENTS (0x100000)
 * - GET_SIGNING_CERTIFICATES (0x08000000)
 * etc.
 *
 * This app is NOT a system app, so these flags cause NameNotFoundException.
 * This wrapper catches that and retries without the privileged flags.
 *
 * Used by ModuleContext.getPackageManager() to ensure dynamically loaded
 * GMS modules can query package info without crashing.
 */
class ModulePackageManager(
    private val delegate: PackageManager
) : PackageManagerWrapper(delegate) {

    companion object {
        private const val TAG = "ModulePackageManager"

        // Flags that require system app privileges
        private const val PRIVILEGED_FLAGS = (
            0x00100000   // MATCH_HIDDEN_UNTIL_INSTALLED_COMPONENTS
            or 0x00200000 // MATCH_INSTANT
            or 0x20000000 // MATCH_APEX
        )
    }

    override fun getApplicationInfo(packageName: String, flags: Int): ApplicationInfo {
        try {
            return delegate.getApplicationInfo(packageName, flags)
        } catch (e: PackageManager.NameNotFoundException) {
            // If the query failed with privileged flags, retry without them
            val strippedFlags = flags and PRIVILEGED_FLAGS.inv()
            if (strippedFlags != flags) {
                Log.d(TAG, "getApplicationInfo($packageName) failed with flags 0x${Integer.toHexString(flags)}, retrying with 0x${Integer.toHexString(strippedFlags)}")
                return delegate.getApplicationInfo(packageName, strippedFlags)
            }
            throw e
        }
    }

    override fun getPackageInfo(packageName: String, flags: Int): PackageInfo {
        try {
            return delegate.getPackageInfo(packageName, flags)
        } catch (e: PackageManager.NameNotFoundException) {
            val strippedFlags = flags and PRIVILEGED_FLAGS.inv()
            if (strippedFlags != flags) {
                Log.d(TAG, "getPackageInfo($packageName) failed with flags 0x${Integer.toHexString(flags)}, retrying with 0x${Integer.toHexString(strippedFlags)}")
                return delegate.getPackageInfo(packageName, strippedFlags)
            }
            throw e
        }
    }
}
