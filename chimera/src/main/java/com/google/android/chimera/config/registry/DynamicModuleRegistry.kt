package com.google.android.chimera.config.registry

/**
 * Single source of truth for all dynamic module configurations.
 *
 * Adding a new module only requires ONE entry here. All other registries
 * (ModuleRegistry, FeatureConfigRegistry, ChimeraModuleBootstrap, ModuleDescriptor)
 * derive their data from this list.
 *
 * Example - to add a new module, just append:
 * ```
 * DynamicModule(
 *     moduleId = "com.google.android.gms.my_feature",
 *     moduleName = "MyFeature.optional",
 *     rawVersion = "261133100400",
 *     features = listOf("my.feature"),
 *     implClassName = "com.google.android.gms.chimera.modules.my.AppContextProvider"
 * )
 * ```
 */
object DynamicModuleRegistry {

    /**
     * Definition of a downloadable dynamic module.
     */
    data class DynamicModule(
        /** Chimera module ID, e.g., "com.google.android.gms.mlkit.barcode.ui" */
        val moduleId: String,
        /** Module APK name, e.g., "MlkitBarcodeUi.optional" */
        val moduleName: String,
        /** Module version for ModuleRegistry, e.g., 261133025 */
        val moduleVersion: Int = 261133000,
        /** Raw version string for download requests, e.g., "261133100400" */
        val rawVersion: String = "261133100400",
        /** Feature names this module provides, e.g., ["mlkit.barcode.ui"] */
        val features: List<String>,
        /** Implementation class name (for modules with Activity bindings) */
        val implClassName: String? = null,
        /** Other raw modules this module depends on (for download) */
        val dependencies: List<String> = emptyList(),
    )

    // =====================================================================
    // MODULE DEFINITIONS — Add new modules here
    // =====================================================================

    val modules = listOf(
        DynamicModule(
            moduleId = "com.google.android.gms.mlkit.barcode.ui",
            moduleName = "MlkitBarcodeUi.optional",
            moduleVersion = 261133025,
            features = listOf("mlkit.barcode.ui"),
            implClassName = "com.google.android.gms.chimera.modules.mlkit.barcode.ui.AppContextProvider",
            dependencies = listOf(
                "VisionBarcode.optional:261133100400",
                "TfliteDynamiteDynamite.integ:252130102100400"
            )
        ),
        DynamicModule(
            moduleId = "com.google.android.gms.mlkit_docscan_ui",
            moduleName = "MlkitDocscanUi.optional",
            moduleVersion = 261133000,
            features = listOf("mlkit.docscan.ui"),
            implClassName = "com.google.android.gms.chimera.modules.mlkit.docscan.ui.AppContextProvider",
            dependencies = listOf(
                "MlkitDocscan.optional:261133100400",
                "TfliteDynamiteDynamite.integ:252130102100400"
            )
        ),
        DynamicModule(
            moduleId = "com.google.android.gms.mlkit_docscan_crop",
            moduleName = "MlkitDocscan.optional",
            moduleVersion = 261133025,
            features = listOf(
                "mlkit.docscan.detect", "mlkit.docscan.enhance",
                "mlkit.docscan.shadow", "mlkit.docscan.stain",
                "mlkit.docscan.crop"
            ),
        ),
        DynamicModule(
            moduleId = "com.google.android.gms.tflite_dynamite",
            moduleName = "TfliteDynamiteDynamite.integ",
            moduleVersion = 252130102,
            rawVersion = "252130102100400",
            features = listOf("tflite_dynamite"),
        ),
        DynamicModule(
            moduleId = "com.google.android.gms.vision.barcode",
            moduleName = "VisionBarcode.optional",
            moduleVersion = 253434000,
            features = listOf("vision.barcode"),
        ),
        DynamicModule(
            moduleId = "com.google.android.gms.vision.ocr",
            moduleName = "VisionOcr.optional",
            moduleVersion = 261133000,
            features = listOf("mlkit.ocr.common"),
        ),
        DynamicModule(
            moduleId = "com.google.android.gms.mlkit.langid",
            moduleName = "MlkitLangid.optional",
            moduleVersion = 261133000,
            rawVersion = "261133100000",
            features = listOf("mlkit.langid"),
        ),
        DynamicModule(
            moduleId = "com.google.android.gms.mlkit.nlclassifier",
            moduleName = "MlkitNlclassifier.optional",
            moduleVersion = 261133000,
            features = listOf("mlkit.nlclassifier"),
            dependencies = listOf(
                "MlkitSmartreply.optional:261133100400",
                "TfliteDynamiteDynamite.integ:252130102100400"
            )
        ),
        DynamicModule(
            moduleId = "com.google.android.gms.mlkit_smartreply",
            moduleName = "MlkitSmartreply.optional",
            moduleVersion = 261133000,
            features = listOf("mlkit.smartreply"),
            dependencies = listOf(
                "MlkitLangid.optional:261133100000",
                "MlkitNlclassifier.optional:261133100400",
                "TfliteDynamiteDynamite.integ:252130102100400"
            )
        ),
        DynamicModule(
            moduleId = "com.google.android.gms.mlkit_subject_segmentation",
            moduleName = "MlkitSubjectSegmentation.optional",
            moduleVersion = 261133000,
            features = listOf("mlkit.segmentation.subject"),
            dependencies = listOf(
                "TfliteDynamiteDynamite.integ:252130102100400"
            )
        ),
        DynamicModule(
            moduleId = "com.google.android.gms.games",
            moduleName = "Games.optional",
            moduleVersion = 261133000,
            rawVersion = "261133100000",
            features = listOf("games"),
        ),
    )

    // =====================================================================
    // Derived data — used by other registries
    // =====================================================================

    /** moduleId → DynamicModule */
    private val byModuleId = modules.associateBy { it.moduleId }

    /** moduleName → DynamicModule */
    private val byModuleName = modules.associateBy { it.moduleName }

    /** feature → DynamicModule */
    private val byFeature = modules.flatMap { module ->
        module.features.map { feature -> feature to module }
    }.toMap()

    fun getByModuleId(moduleId: String): DynamicModule? = byModuleId[moduleId]
    fun getByModuleName(moduleName: String): DynamicModule? = byModuleName[moduleName]
    fun getByFeature(feature: String): DynamicModule? = byFeature[feature]

    /** All feature names from dynamic modules */
    val allFeatures: Set<String> = modules.flatMap { it.features }.toSet()

    /** moduleName → list of feature names (for ChimeraModuleBootstrap) */
    val moduleFeatureMap: Map<String, List<String>> =
        modules.associate { it.moduleName to it.features }

    /**
     * Build the raw module list for download (moduleName:rawVersion),
     * including dependencies.
     */
    fun getRawModulesForFeature(feature: String): List<String> {
        val module = byFeature[feature] ?: return emptyList()
        val result = mutableListOf("${module.moduleName}:${module.rawVersion}")
        result.addAll(module.dependencies)
        return result.distinct()
    }
}
