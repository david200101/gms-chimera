package com.google.android.chimera

import com.google.android.chimera.config.registry.ApkRegistry
import com.google.android.chimera.config.registry.ApkType

class ApkInfoKey(val apkInfo: ApkRegistry.ApkInfo) {
    private val hashCode = if (apkInfo.apkType == ApkType.SPLIT) {
        apkInfo.sourceUri.hashCode()
    } else {
        apkInfo.moduleName.hashCode()
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ApkInfoKey) return false

        if (apkInfo.apkType != other.apkInfo.apkType) return false
        if (apkInfo.versionCode != other.apkInfo.versionCode) return false

        return when (apkInfo.apkType) {
            ApkType.CONTAINER,
            ApkType.SPLIT -> {
                apkInfo.packageName == other.apkInfo.packageName
            }
            else -> {
                apkInfo.sourceUri == other.apkInfo.sourceUri
                        && apkInfo.moduleName == other.apkInfo.moduleName
                        && apkInfo.moduleVersion == other.apkInfo.moduleVersion
            }
        }
    }

    override fun hashCode(): Int {
        return hashCode
    }
}
