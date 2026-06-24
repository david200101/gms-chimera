package com.google.android.chimera.config

import android.content.Context
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import com.google.android.chimera.ModuleContext
import com.google.android.chimera.config.registry.FeatureConfigRegistry
import com.google.android.chimera.config.registry.ModuleRegistry
import com.google.android.chimera.trace.LemonTracer
import com.google.android.gms.common.app.AppContext
import java.util.Map


class ChimeraModuleManager(context: Context, private val moduleContext: ModuleContext?, private val hasModuleId: Boolean): ModuleManager() {
    private val TAG: String = ChimeraModuleManager::class.java.simpleName
    private var moduleInfo: ModuleInfo? = null
    private var moduleApkInfo: ModuleApkInfo? = null

    companion object {
        /** Reverse mapping: feature name → module name (for installed-module lookup) */
        private val FEATURE_TO_MODULE_MAP = mapOf(
            "tflite_dynamite" to "TfliteDynamiteDynamite.integ",
            "vision.barcode" to "VisionBarcode.optional",
            "vision.face" to "VisionFace.optional",
            "vision.ica" to "VisionIca.optional",
            "vision.custom.ica" to "VisionCustomIca.optional",
            "mlkit.ocr.common" to "VisionOcr.optional",
            "mlkit.docscan.detect" to "MlkitDocscan.optional",
            "mlkit.docscan.enhance" to "MlkitDocscan.optional",
            "mlkit.docscan.shadow" to "MlkitDocscan.optional",
            "mlkit.docscan.stain" to "MlkitDocscan.optional",
            "mlkit.docscan.crop" to "MlkitDocscan.optional",
            "mlkit.docscan.ui" to "MlkitDocscanUi.optional",
            "mlkit.barcode.ui" to "MlkitBarcodeUi.optional",
            "mlkit.ocr.chinese" to "MlkitOcrChinese.optional",
            "mlkit.ocr.japanese" to "MlkitOcrJapanese.optional",
            "mlkit.ocr.korean" to "MlkitOcrKorean.optional",
            "mlkit.ocr.devanagari" to "MlkitOcrDevanagari.optional",
            "mlkit.langid" to "MlkitLangid.optional",
            "mlkit.nlclassifier" to "MlkitNlclassifier.optional",
            "mlkit.smartreply" to "MlkitSmartreply.optional",
            "mlkit.segmentation.subject" to "MlkitSubjectSegmentation.optional",
            "games" to "Games.optional",
        )
    }


    override fun checkFeaturesAreAvailable(featureCheck: FeatureCheck): Int {
        if (featureCheck.featureDescriptors.isEmpty()) {
            Log.d(TAG, "No feature descriptors provided, returning FEATURE_CHECK_SUCCESS")
            return FEATURE_CHECK_SUCCESS
        }

        return try {
            Log.d(TAG, "Checking ${featureCheck.featureDescriptors.size} feature(s): " +
                    featureCheck.featureDescriptors.joinToString { it.featureName ?: "\"\"" })

            for (descriptor in featureCheck.featureDescriptors) {
                Log.d(TAG, "Checking feature: ${descriptor.featureName}")

                // Check proto config first — features registered from installed modules
                val installedFeature = ChimeraConfigManager.featureConfigByKey(descriptor.featureName)
                if (installedFeature != null) {
                    Log.d(TAG, "Feature '${descriptor.featureName}' available from installed module")
                    continue
                }

                val featureConfig = FeatureConfigRegistry.featureMap[descriptor.featureName]
                if (featureConfig == null) {
                    Log.w(TAG, "Unknown feature: ${descriptor.featureName}")
                    return FEATURE_CHECK_UNKNOWN_FEATURE
                }

                // For optional features, check if the module is installed in ChimeraConfigManager
                // (feature might not be in proto but module APK could be registered)
                if (featureConfig.isOptional) {
                    val moduleInstalled = FEATURE_TO_MODULE_MAP[descriptor.featureName]?.let { moduleName ->
                        val chimeraModule = ChimeraConfigManager.findModuleByModuleName(moduleName)
                        chimeraModule != null && !chimeraModule.installedApkPath.isNullOrEmpty()
                    } ?: false

                    if (moduleInstalled) {
                        Log.d(TAG, "Feature '${descriptor.featureName}' available from installed module (via module lookup)")
                        continue
                    }
                    Log.d(TAG, "Feature '${descriptor.featureName}' requires update (optional, not installed)")
                    return FEATURE_CHECK_UPDATE_REQUIRED
                }
            }

            Log.d(TAG, "All required features are available, returning FEATURE_CHECK_SUCCESS")
            FEATURE_CHECK_SUCCESS
        } catch (e: Exception) {
            Log.e(TAG, "Unable to retrieve available features: $e", e)
            FEATURE_CHECK_ERROR
        }
    }


    @Deprecated("This method is deprecated.")
    override fun checkFeaturesAreAvailable(featureList: FeatureList): Int {
        val protoBytes = featureList.getProtoBytes()
        if (protoBytes == null || protoBytes.isEmpty()) {
            return FEATURE_CHECK_SUCCESS
        }

        try {
            return FeatureCheckUtils.checkFeatureListProto(protoBytes)
        } catch (e: InvalidConfigException) {
            Log.d(TAG, "Unable to retrieve available features: $e")
            return FEATURE_CHECK_ERROR
        }
    }

    override fun fetchFeatures(features: Array<String>): FeatureList? {
        if (features.isEmpty()) {
            Log.e(TAG, "Feature check call didn't receive any featureNames")
            return null
        }
        // Build FeatureList from registered features in ChimeraConfigManager
        val descriptors = features.mapNotNull { name ->
            val installed = ChimeraConfigManager.featureConfigByKey(name)
            if (installed != null) {
                FeatureDescriptor.Builder()
                    .featureName(name)
                    .featureVersion(installed.featureVersion ?: 0L)
                    .build()
            } else {
                val registry = com.google.android.chimera.config.registry.FeatureConfigRegistry.featureMap[name]
                if (registry != null) {
                    FeatureDescriptor.Builder()
                        .featureName(name)
                        .featureVersion(registry.featureVersion.toLong())
                        .build()
                } else null
            }
        }
        return if (descriptors.isNotEmpty()) FeatureList.fromDescriptors(descriptors) else null
    }

    /**
     * GMS (aarj): Reads all module descriptors from FlatBuffer config, builds ModuleInfo list.
     * Build from ChimeraConfigManager's installed modules + ModuleRegistry.
     */
    override fun getAllModules(): Collection<*> {
        val modules = mutableListOf<ModuleInfo>()
        for (entry in ModuleRegistry.getAllModules()) {
            if (entry.moduleId.isEmpty()) continue // skip ROOT
            val chimeraModule = ChimeraConfigManager.findModuleByModuleId(entry.moduleId)
                ?: ChimeraConfigManager.findModuleByModuleName(entry.moduleName)
            val apkInfo = ModuleApkInfo(
                chimeraModule?.packageName ?: "com.google.android.gms",
                chimeraModule?.versionName ?: "",
                chimeraModule?.versionCode ?: 0,
                chimeraModule?.sourceType ?: 0,
                0L, false
            )
            modules.add(ChimeraModuleInfoImpl(entry, apkInfo, null))
        }
        return modules
    }

    /**
     * GMS (aarj): Filters getAllModules() by metadata key presence.
     */
    override fun getAllModulesWithMetadata(metadataKey: String): Collection<*> {
        return (getAllModules() as Collection<ModuleInfo>).filter { moduleInfo ->
            try {
                moduleInfo.getMetadata().get(metadataKey) != null
            } catch (_: Exception) { false }
        }
    }

    @RequiresApi(Build.VERSION_CODES.N)
    override fun getApiVersion(moduleName: String): Int {
        if (moduleContext == null) {
            Log.d(TAG, "Unable to get current module\'s fulfilled APIs in ModuleManager created with non-module Context")
            return -2
        }
        return moduleContext.getFulfilledApis().getOrDefault(moduleName, -1)
    }

    /**
     * GMS (aarj): Builds ConfigInfo from FlatBuffer config (module sets, optional modules, flags).
     * Build minimal ConfigInfo from ChimeraConfigManager.
     */
    override fun getCurrentConfig(): ConfigInfo? {
        return ConfigInfo(emptyList<Any>(), (getAllModules() as Collection<*>).toList(), 0)
    }

    override fun getCurrentModule(): ModuleInfo? {
        return LemonTracer.trace(TAG, "getCurrentModule") {
            if (!hasModuleId) {
                throw IllegalStateException("Unable to get current module info in ModuleManager created with non-module Context");
            }

            synchronized(this) {
                if (moduleInfo == null) {
                    initializeModuleInfo()
                }
                return@trace moduleInfo
            }
        }
    }

    override fun getCurrentModuleApk(): ModuleApkInfo? {
        require(moduleContext != null) { "Unable to get current module APK info in ModuleManager created with non-module Context" }

        synchronized(this) {
            if (moduleApkInfo == null) {
                initializeModuleInfo()
            }
            return moduleApkInfo
        }
    }

    /**
     * GMS (aarj): Reads third-party licenses from each module APK's metadata.
     */
    @Suppress("UNCHECKED_CAST")
    override fun getThirdPartyLicenses(): java.util.Map<*, *> {
        return java.util.HashMap<Any, Any>() as java.util.Map<*, *>
    }

    /**
     * GMS (aarj): Sends Intent to PauseModuleUpdatesOperation to pause module auto-updates.
     */
    override fun pauseModuleUpdates(moduleName: String, flags: Int) {
        if (!hasModuleId) throw IllegalStateException("Unable to get current module ID")
        Log.d(TAG, "pauseModuleUpdates($moduleName, $flags)")
    }

    override fun requestFeatures(request: FeatureRequest): Boolean {
        Log.d(TAG, "requestFeatures: $request")
        // GMS implementation (aarj): builds a Bundle with requested/unrequested features
        // and starts FeatureRequestOperation IntentService.
        // Module download is handled by RequestModule in ModuleInstallService,
        // so this is a no-op that returns true for compatibility.
        return true
    }

    /**
     * GMS (aarj): Sends Intent to PauseModuleUpdatesOperation to resume module auto-updates.
     */
    override fun resumeModuleUpdates(moduleName: String) {
        if (!hasModuleId) throw IllegalStateException("Unable to get current module ID")
        Log.d(TAG, "resumeModuleUpdates($moduleName)")
    }

    private fun initializeModuleInfo() {
        require(moduleContext != null) { "Illegal state attempting to cache module info." }
        val moduleId = moduleContext.getModuleId() ?: return
        val moduleEntry = ModuleRegistry.getModuleInfoByModuleId(moduleId) ?: return

        val chimeraModule = ChimeraConfigManager.findModuleByModuleId(moduleId)
            ?: ChimeraConfigManager.findModuleByModuleName(moduleEntry.moduleName)

        moduleApkInfo = ModuleApkInfo(
            chimeraModule?.packageName ?: "com.google.android.gms",
            chimeraModule?.versionName ?: "",
            chimeraModule?.versionCode ?: 0,
            chimeraModule?.sourceType ?: 0,
            0,
            false
        )

        if (hasModuleId) {
            moduleInfo = ChimeraModuleInfoImpl(
                moduleEntry,
                moduleApkInfo,
                moduleContext.getSubmoduleId()
            )
        }
    }

    class ChimeraModuleManagerSupplier: ModuleManagerSupplier {
        private val TAG: String = ChimeraModuleManagerSupplier::class.java.simpleName
        override fun createModuleManager(context: Context): ModuleManager {
            return LemonTracer.trace(TAG, "createModuleManager for ${context.packageName}") {
                if (!AppContext.isInitialized()) {
                    Log.w(TAG, "AppContext not initialized, initializing with application context")
                    (context.applicationContext as? android.app.Application)?.let { AppContext.init(it) }
                }
                // Ensure chimera modules are scanned and registered from disk
                ChimeraModuleBootstrap.ensureInitialized(context)

                ModuleContext.getModuleContext(context)?.let { existingContext ->
                    Log.d(TAG, "ModuleContext already exists moduleId:${existingContext.getModuleId()}")
                    val hasModuleId = existingContext.getModuleId() != null
                    return@trace ChimeraModuleManager(context, existingContext, hasModuleId)
                }

                val loadedModuleContext: ModuleContext? = null

                return@trace ChimeraModuleManager(context, loadedModuleContext, false)
            }
        }

        override fun createBasicModuleInfo(context: Context): BasicModuleInfo? {
            val moduleContext = ModuleContext.getModuleContext(context) ?: return null
            val moduleId = moduleContext.getModuleId() ?: return null
            return BasicModuleInfo(moduleId, moduleContext.getModuleVersion(), moduleContext.getSubmoduleId())
        }

        /**
         * GMS (aare): Gets the ModuleContext, finds moduleId, then loads submodule.
         * Similar but we don't have full submodule support yet.
         */
        override fun createSubmoduleContext(
            context: Context,
            moduleName: String,
            require: Boolean
        ): Context? {
            val moduleContext = ModuleContext.getModuleContext(context)
            if (moduleContext == null) {
                if (require) throw IllegalStateException()
                return null
            }
            val moduleId = moduleContext.getModuleId()
            if (moduleId == null) {
                if (require) throw IllegalStateException()
                return null
            }
            Log.d(TAG, "createSubmoduleContext($moduleName) for moduleId=$moduleId")
            // Submodule loading would require ChimeraModuleLdr integration
            // For now, return null (not-required) or throw (required)
            if (require) {
                Log.w(TAG, "Required submodule context not available: $moduleName")
                throw IllegalStateException("Submodule not available: $moduleName")
            }
            return null
        }

    }
}