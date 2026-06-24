package com.google.android.chimera.config.registry

object DynamicModuleRegistry {

    data class DynamicModule(

        val moduleId: String,

        val moduleName: String,

        val moduleVersion: Int = 261434000,

        val rawVersion: String = "261434100400",

        val features: List<String>,

        val implClassName: String? = null,

        val dependencies: List<String> = emptyList(),
    )

    private const val TFLITE_DEP = "TfliteDynamiteDynamite.integ:260580502100400"

    val modules = listOf(
        DynamicModule(
            moduleId = "com.google.android.gms.mlkit.barcode.ui",
            moduleName = "MlkitBarcodeUi.optional",
            rawVersion = "261434100400",
            features = listOf("mlkit.barcode.ui"),
            implClassName = "com.google.android.gms.chimera.modules.mlkit.barcode.ui.AppContextProvider",
            dependencies = listOf(
                "VisionBarcode.optional:261434100400",
                TFLITE_DEP
            )
        ),
        DynamicModule(
            moduleId = "com.google.android.gms.mlkit_docscan_ui",
            moduleName = "MlkitDocscanUi.optional",
            rawVersion = "261434100400",
            features = listOf("mlkit.docscan.ui"),
            implClassName = "com.google.android.gms.chimera.modules.mlkit.docscan.ui.AppContextProvider",
            dependencies = listOf(
                "MlkitDocscan.optional:261434100400",
                TFLITE_DEP
            )
        ),
        DynamicModule(
            moduleId = "com.google.android.gms.mlkit_docscan_crop",
            moduleName = "MlkitDocscan.optional",
            rawVersion = "261434100400",
            features = listOf(
                "mlkit.docscan.detect", "mlkit.docscan.enhance",
                "mlkit.docscan.shadow", "mlkit.docscan.stain",
                "mlkit.docscan.crop"
            ),
        ),
        DynamicModule(
            moduleId = "com.google.android.gms.tflite_dynamite",
            moduleName = "TfliteDynamiteDynamite.integ",
            moduleVersion = 260580502,
            rawVersion = "260580502100400",
            features = listOf("tflite_dynamite"),
        ),
        DynamicModule(
            moduleId = "com.google.android.gms.vision.barcode",
            moduleName = "VisionBarcode.optional",
            rawVersion = "261434100400",
            features = listOf("vision.barcode"),
        ),
        DynamicModule(
            moduleId = "com.google.android.gms.vision.face",
            moduleName = "VisionFace.optional",
            rawVersion = "261434100400",
            features = listOf("vision.face"),
        ),
        DynamicModule(
            moduleId = "com.google.android.gms.vision.ica",
            moduleName = "VisionIca.optional",
            rawVersion = "261434100400",
            features = listOf("vision.ica"),
        ),
        DynamicModule(
            moduleId = "com.google.android.gms.vision.custom.ica",
            moduleName = "VisionCustomIca.optional",
            rawVersion = "261434100400",
            features = listOf("vision.custom.ica"),
        ),
        DynamicModule(
            moduleId = "com.google.android.gms.mlkit.ocr.common",
            moduleName = "MlkitOcrCommon.optional",
            rawVersion = "261434100400",
            features = listOf("mlkit.ocr.common"),
            dependencies = listOf(TFLITE_DEP)
        ),
        DynamicModule(
            moduleId = "com.google.android.gms.vision.ocr",
            moduleName = "VisionOcr.optional",
            rawVersion = "261434100000",
            features = listOf("vision.ocr"),
        ),
        DynamicModule(
            moduleId = "com.google.android.gms.mlkit.langid",
            moduleName = "MlkitLangid.optional",
            rawVersion = "261434100000",
            features = listOf("mlkit.langid"),
        ),
        DynamicModule(
            moduleId = "com.google.android.gms.mlkit.nlclassifier",
            moduleName = "MlkitNlclassifier.optional",
            features = listOf("mlkit.nlclassifier"),
            dependencies = listOf(
                "MlkitSmartreply.optional:261434100400",
                TFLITE_DEP
            )
        ),
        DynamicModule(
            moduleId = "com.google.android.gms.mlkit_smartreply",
            moduleName = "MlkitSmartreply.optional",
            features = listOf("mlkit.smartreply"),
            dependencies = listOf(
                "MlkitLangid.optional:261434100000",
                "MlkitNlclassifier.optional:261434100400",
                TFLITE_DEP
            )
        ),
        DynamicModule(
            moduleId = "com.google.android.gms.mlkit_subject_segmentation",
            moduleName = "MlkitSubjectSegmentation.optional",
            features = listOf("mlkit.segmentation.subject"),
            dependencies = listOf(TFLITE_DEP)
        ),
    )

    private val byModuleId = modules.associateBy { it.moduleId }

    private val byModuleName = modules.associateBy { it.moduleName }

    private val byFeature = modules.flatMap { module ->
        module.features.map { feature -> feature to module }
    }.toMap()

    fun getByModuleId(moduleId: String): DynamicModule? = byModuleId[moduleId]
    fun getByModuleName(moduleName: String): DynamicModule? = byModuleName[moduleName]
    fun getByFeature(feature: String): DynamicModule? = byFeature[feature]

    val allFeatures: Set<String> = modules.flatMap { it.features }.toSet()

    val moduleFeatureMap: Map<String, List<String>> =
        modules.associate { it.moduleName to it.features }

    fun getRawModulesForFeature(feature: String): List<String> {
        val module = byFeature[feature] ?: return emptyList()
        val result = mutableListOf("${module.moduleName}:${module.rawVersion}")
        result.addAll(module.dependencies)
        return result.distinct()
    }
}
