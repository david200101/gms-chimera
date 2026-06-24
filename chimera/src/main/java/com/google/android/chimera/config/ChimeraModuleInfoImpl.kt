package com.google.android.chimera.config

import android.os.Bundle
import com.google.android.chimera.config.registry.ModuleRegistry

class ChimeraModuleInfoImpl(
    val moduleEntry: ModuleRegistry.ModuleEntry,
    val moduleApkInfo: ModuleManager.ModuleApkInfo?,
    submoduleId: String?
): ModuleManager.ModuleInfo(
    moduleEntry.moduleId,
    moduleEntry.moduleVersion,
    submoduleId,
    moduleEntry.configurationMode,
    moduleApkInfo) {

    private val bundle: Bundle? = null

    override fun getMetadata(): Bundle {
        if (bundle != null) {
            return bundle
        }

        TODO("Not to implemented")
    }
}
