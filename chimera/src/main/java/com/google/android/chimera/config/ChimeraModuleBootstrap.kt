package com.google.android.chimera.config

import android.content.Context
import android.os.Build
import android.os.StrictMode
import android.util.Log
import com.google.android.chimera.config.registry.ApkRegistry
import com.google.android.chimera.config.registry.FeatureConfigRegistry
import com.google.android.gms.common.app.AppContext
import com.google.android.gms.common.app.GCoreApplicationContext
import java.io.File

object ChimeraModuleBootstrap {
    private const val TAG = "ChimeraModuleBootstrap"

    @Volatile
    private var initialized = false

    fun ensureInitialized(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val oldPolicy = StrictMode.allowThreadDiskWrites()
            try {
                doInit(context)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to initialize local modules", e)
            } finally {
                StrictMode.setThreadPolicy(oldPolicy)
                initialized = true
            }
        }
    }

    private fun doInit(context: Context) {
        if (!AppContext.isInitialized()) {
            (context.applicationContext as? android.app.Application)?.let { AppContext.init(it) }
        }

        val appContext = context.applicationContext

        val coreAppContext = GCoreApplicationContext.instance
        if (coreAppContext.baseContext == null) {
            coreAppContext.attachBaseContext(appContext)
        }

        val ctx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && !appContext.isDeviceProtectedStorage) {
            appContext.createDeviceProtectedStorageContext()
        } else {
            appContext
        }

        val chimeraDir = ctx.getDir("chimera", Context.MODE_PRIVATE)
        // Make chimera dirs world-readable so client processes can load module APKs via DynamiteModule
        chimeraDir.setReadable(true, false)
        chimeraDir.setExecutable(true, false)
        val moduleDir = File(chimeraDir, "m")
        moduleDir.mkdirs()
        moduleDir.setReadable(true, false)
        moduleDir.setExecutable(true, false)

        ApkRegistry.init(moduleDir)

        // Scan for previously downloaded APKs (in numbered subdirectories)
        val localModuleNames = mutableSetOf<String>()
        // Map: moduleName -> apkPath (for module registration)
        val localModuleApks = mutableMapOf<String, String>()
        moduleDir.listFiles()?.forEach { entry ->
            val apkFiles = if (entry.isDirectory) {
                entry.listFiles()?.filter { it.name.endsWith(".apk") } ?: emptyList()
            } else if (entry.name.endsWith(".apk")) {
                listOf(entry)
            } else {
                emptyList()
            }
            for (apk in apkFiles) {
                val match = Regex("^dl-(.+?)_(\\d+)\\.apk$").find(apk.name)
                if (match != null) {
                    val moduleName = match.groupValues[1]
                    localModuleNames.add(moduleName)
                    localModuleApks[moduleName] = apk.absolutePath
                    // Ensure APK and parent dir are world-readable for cross-process DynamiteModule loading
                    apk.setReadable(true, false)
                    apk.parentFile?.setReadable(true, false)
                    apk.parentFile?.setExecutable(true, false)
                }
            }
        }

        registerContainerBoundServices()
        registerLocalModules(localModuleApks)
        registerLocalModuleFeatures(localModuleNames)
    }

    private fun registerContainerBoundServices() {
        ChimeraConfigManager.updateConfig(autoSave = true) { config ->
            val collections = config.collections?.newBuilder() ?: ChimeraModuleCollections.Builder()
            var changed = false

            // Service routes
            val existingServices = collections.serviceRoutes.map { it.containerName }.toSet()
            val newRoutes = CONTAINER_BOUND_SERVICES.filter { it.containerName !in existingServices }
            if (newRoutes.isNotEmpty()) {
                Log.i(TAG, "Registering ${newRoutes.size} container bound service route(s)")
                collections.serviceRoutes += newRoutes
                changed = true
            }

            // Provider routes
            val existingProviders = collections.providerRoutes.map { it.containerName }.toSet()
            val newProviderRoutes = CONTAINER_PROVIDER_ROUTES.filter { it.containerName !in existingProviders }
            if (newProviderRoutes.isNotEmpty()) {
                Log.i(TAG, "Registering ${newProviderRoutes.size} container provider route(s)")
                collections.providerRoutes += newProviderRoutes
                changed = true
            }

            // Receiver routes
            val existingReceivers = collections.receiverRoutes.map { it.containerName }.toSet()
            val newReceiverRoutes = CONTAINER_RECEIVER_ROUTES.filter { it.containerName !in existingReceivers }
            if (newReceiverRoutes.isNotEmpty()) {
                Log.i(TAG, "Registering ${newReceiverRoutes.size} container receiver route(s)")
                collections.receiverRoutes += newReceiverRoutes
                changed = true
            }

            if (!changed) return@updateConfig config
            config.newBuilder().collections(collections.build()).build()
        }
    }

    /**
     * Called after download to register features for newly downloaded modules.
     */
    fun registerFeaturesForModules(moduleNames: List<String>) {
        registerLocalModuleFeatures(moduleNames.toSet())
    }

    /**
     * Register module entries in ChimeraConfigManager for locally available APKs.
     * This ensures modules are findable via findModuleByModuleName/findModuleByModuleId
     * even after GMS reinstall (when the proto config is reset).
     */
    private fun registerLocalModules(localModuleApks: Map<String, String>) {
        if (localModuleApks.isEmpty()) return

        ChimeraConfigManager.updateConfig(autoSave = true) { config ->
            val existingModules = config.chimeraModules.map { it.moduleName }.toSet()
            val newModules = mutableListOf<ChimeraModule>()

            for ((moduleName, apkPath) in localModuleApks) {
                if (moduleName in existingModules) continue

                val registryEntry = com.google.android.chimera.config.registry.ModuleRegistry
                    .getModuleInfoByModuleName(moduleName)

                val moduleId = registryEntry?.moduleId ?: ""
                val moduleVersion = registryEntry?.moduleVersion?.toString() ?: ""
                val apiClassName = if (MODULE_FEATURE_MAP.containsKey(moduleName))
                    "com.google.android.gms.chimera.container.DynamiteModuleApi"
                else
                    "com.google.android.gms.chimera.container.GmsModuleApi"

                newModules.add(ChimeraModule.Builder().apply {
                    this.moduleId = moduleId
                    this.moduleName = moduleName
                    this.moduleVersion = moduleVersion
                    this.installedApkPath = apkPath
                    this.moduleApiClassname = apiClassName
                }.build())

                Log.d(TAG, "Re-registering module from disk: $moduleName (moduleId=$moduleId, path=$apkPath)")
            }

            if (newModules.isEmpty()) return@updateConfig config

            Log.i(TAG, "Re-registering ${newModules.size} module(s) from disk scan")
            config.newBuilder().apply {
                chimeraModules = chimeraModules.toMutableList().apply { addAll(newModules) }
            }.build()
        }
    }

    /**
     * Register optional features only for modules that are locally available.
     * Features of missing modules will trigger download via FEATURE_CHECK_UPDATE_REQUIRED.
     */
    private fun registerLocalModuleFeatures(localModuleNames: Set<String>) {
        Log.d(TAG, "registerLocalModuleFeatures: localModuleNames=$localModuleNames")
        if (localModuleNames.isEmpty()) return

        ChimeraConfigManager.updateConfig(autoSave = true) { config ->
            val existingFeatures = config.featureDescriptors.map { it.featureName }.toSet()
            Log.d(TAG, "registerLocalModuleFeatures: existingFeatures=$existingFeatures")
            val newFeatures = mutableListOf<FeatureDescriptor>()

            for ((moduleName, featureNames) in MODULE_FEATURE_MAP) {
                if (moduleName !in localModuleNames) continue
                for (featureName in featureNames) {
                    if (featureName in existingFeatures) continue
                    val registry = FeatureConfigRegistry.featureMap[featureName] ?: continue
                    newFeatures.add(FeatureDescriptor.build {
                        this.featureName = featureName
                        featureVersion = registry.featureVersion.toLong()
                    })
                }
            }

            if (newFeatures.isEmpty()) return@updateConfig config

            Log.i(TAG, "Registering ${newFeatures.size} optional feature(s) for local modules: $localModuleNames")
            config.newBuilder().apply {
                featureDescriptors += newFeatures
            }.build()
        }
    }

    /**
     * Mapping of module names to the optional features they provide.
     * Features not in this map are still registered via ChimeraManifest.pb from the APK itself.
     */
    private val MODULE_FEATURE_MAP = mapOf(
        "MlkitDocscan.optional" to listOf(
            "mlkit.docscan.detect", "mlkit.docscan.enhance",
            "mlkit.docscan.shadow", "mlkit.docscan.stain",
            "mlkit.docscan.crop"
        ),
        "MlkitDocscanUi.optional" to listOf("mlkit.docscan.ui"),
        "TfliteDynamiteDynamite.integ" to listOf("tflite_dynamite", "tflite_gpu_dynamite"),
        "VisionBarcode.optional" to listOf("vision.barcode"),
        "VisionFace.optional" to listOf("vision.face"),
        "VisionIca.optional" to listOf("vision.ica", "vision.custom.ica"),
        "VisionOcr.optional" to listOf("vision.ocr", "mlkit.ocr.common"),
        "MlkitOcrCommon.optional" to listOf("mlkit.ocr.common"),
        "MlkitBarcodeUi.optional" to listOf("mlkit.barcode.ui"),
        "MlkitOcrChinese.optional" to listOf("mlkit.ocr.chinese"),
        "MlkitOcrJapanese.optional" to listOf("mlkit.ocr.japanese"),
        "MlkitOcrKorean.optional" to listOf("mlkit.ocr.korean"),
        "MlkitOcrDevanagari.optional" to listOf("mlkit.ocr.devanagari"),
        "MlkitLangid.optional" to listOf("mlkit.langid"),
        "MlkitNlclassifier.optional" to listOf("mlkit.nlclassifier"),
        "MlkitSmartreply.optional" to listOf("mlkit.smartreply"),
        "VisionCustomIca.optional" to listOf("vision.custom.ica"),
        "MlkitSubjectSegmentation.optional" to listOf("mlkit.segmentation.subject"),
        "Games.optional" to listOf(
            "games",
            "game_platform",
            "games_app_shortcuts",
            "games_game_streaks",
            "games_get_account_selection_intent",
            "games_get_privacy_settings_intent",
            "games_load_player_force_reload",
            "games_load_profile_capabilities",
            "games_profile",
            "games_profile_refresh",
            "games_promotions",
            "games_public_gamer_profile",
            "games_recall",
            "games_report_player",
            "user_service_games",
        ),
    )

    private val CONTAINER_BOUND_SERVICES = listOf(
        ComponentRoute.build {
            containerName = ".chimera.container.moduleinstall.ModuleInstallService.START"
            moduleChimeraName = ".chimera.GmsApiService"
        },
        ComponentRoute.build {
            containerName = ".phenotype.service.START"
            moduleChimeraName = ".chimera.PersistentApiService"
        },
        ComponentRoute.build {
            containerName = ".clearcut.service.START"
            moduleChimeraName = ".chimera.PersistentDirectBootAwareApiService"
        },
        // ── OCR Services ──
        ComponentRoute.build {
            containerName = ".ocr.service.START"
            moduleChimeraName = ".chimera.GmsApiService"
        },
        ComponentRoute.build {
            containerName = ".ocr.service.internal.START"
            moduleChimeraName = ".chimera.GmsInternalApiService"
        },
        ComponentRoute.build {
            containerName = ".ocr.service.ModelCleanUpTaskService"
            moduleChimeraName = ".chimera.GmsInternalBoundBrokerService"
        },
        // ── TFLite Services ──
        ComponentRoute.build {
            containerName = ".learning.tflite.EXAMPLE_STORE"
            moduleChimeraName = ".chimera.GmsInternalBoundBrokerService"
        },
        ComponentRoute.build {
            containerName = ".tflite.examplestore.TfLiteExampleStoreService"
            moduleChimeraName = ".chimera.GmsInternalBoundBrokerService"
        },
        ComponentRoute.build {
            containerName = ".tflite.examplestore.TfLiteExampleStoreDataTtlService"
            moduleChimeraName = ".chimera.GmsInternalBoundBrokerService"
        },
        // ── Games Services ──
        ComponentRoute.build {
            containerName = ".games.service.START"
            moduleChimeraName = ".chimera.GmsApiService"
        },
        ComponentRoute.build {
            containerName = ".games.service.START_ASYNC"
            moduleChimeraName = ".chimera.GmsApiService"
        },
        ComponentRoute.build {
            containerName = ".games.internal.connect.service.START"
            moduleChimeraName = ".chimera.GmsApiService"
        },
        ComponentRoute.build {
            containerName = ".games.internal.recall.service.START"
            moduleChimeraName = ".chimera.GmsApiService"
        },
        ComponentRoute.build {
            containerName = ".games.service.ASYNC"
            moduleChimeraName = ".chimera.GmsApiService"
        },
        ComponentRoute.build {
            containerName = ".games.signin.service.START"
            moduleChimeraName = ".chimera.GmsApiService"
        },
        ComponentRoute.build {
            containerName = ".games.signin.service.INTENT"
            moduleChimeraName = ".chimera.GmsApiService"
        },
        ComponentRoute.build {
            containerName = ".games.profile.api.GamesProfileApiService.START"
            moduleChimeraName = ".chimera.GmsApiService"
        },
        ComponentRoute.build {
            containerName = ".games.service.promotion.START"
            moduleChimeraName = ".chimera.GmsBoundBrokerService"
        },
        ComponentRoute.build {
            containerName = ".games.service.PlayerGameEventsUploadService"
            moduleChimeraName = ".chimera.GmsInternalBoundBrokerService"
        },
        ComponentRoute.build {
            containerName = ".games.service.PlayerGameEventsCleanupService"
            moduleChimeraName = ".chimera.GmsInternalBoundBrokerService"
        },
        // Play Games first-party
        ComponentRoute.build {
            containerName = ".play.games.service.START_1P"
            moduleChimeraName = ".chimera.GmsApiService"
        },
    )

    private val CONTAINER_PROVIDER_ROUTES = listOf(
        // Games ContentProvider
        ComponentRoute.build {
            containerName = ".games.chimera.GamesContentProviderProxy"
            moduleChimeraName = ".games.provider.PlayGamesContentProvider"
            moduleId = "com.google.android.gms.games"
        },
    )

    private val CONTAINER_RECEIVER_ROUTES = listOf(
        // Games BroadcastReceiver
        ComponentRoute.build {
            containerName = ".games.chimera.InternalIntentReceiverProxy"
            moduleChimeraName = ".games.internalreceiver.entrypoint.InternalBroadcastReceiver"
            moduleId = "com.google.android.gms.games"
        },
        // Vision BroadcastReceiver
        ComponentRoute.build {
            containerName = ".vision.DependencyBroadcastReceiverProxy"
            moduleChimeraName = ".vision.service.DependencyBroadcastReceiver"
            moduleId = "com.google.android.gms.vision"
        },
    )
}
