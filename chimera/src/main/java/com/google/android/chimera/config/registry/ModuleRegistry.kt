package com.google.android.chimera.config.registry

object ModuleRegistry {
    data class ModuleEntry(
        val moduleId: String,
        val moduleName: String,
        val moduleVersion: Int,
        val submoduleId: String? = null,
        val configurationMode: String? = null,
        val implClassName: String?
    )

    private val moduleInfos = listOf(
        ModuleEntry(
            moduleId = "",
            moduleName = "ROOT",
            moduleVersion = 0,
            submoduleId = null,
            configurationMode = null,
            implClassName = null
        ),
        ModuleEntry(
            moduleId = "com.google.android.gms.mlkit.barcode.ui",
            moduleName = "MlkitBarcodeUi.optional",
            moduleVersion = 261133025,
            submoduleId = null,
            configurationMode = null,
            implClassName = "com.google.android.gms.chimera.modules.mlkit.barcode.ui.AppContextProvider"
        ),
        ModuleEntry(
            moduleId = "com.google.android.gms.mlkit_docscan_crop",
            moduleName = "MlkitDocscan.optional",
            moduleVersion = 261133025,
            submoduleId = null,
            configurationMode = null,
            implClassName = null
        ),
        ModuleEntry(
            moduleId = "com.google.android.gms.mlkit_docscan_detect",
            moduleName = "MlkitDocscan.optional",
            moduleVersion = 261133025,
            submoduleId = null,
            configurationMode = null,
            implClassName = null
        ),
        ModuleEntry(
            moduleId = "com.google.android.gms.mlkit_docscan_enhance",
            moduleName = "MlkitDocscan.optional",
            moduleVersion = 261133025,
            submoduleId = null,
            configurationMode = null,
            implClassName = null
        ),
        ModuleEntry(
            moduleId = "com.google.android.gms.mlkit_docscan_ui",
            moduleName = "MlkitDocscanUi.optional",
            moduleVersion = 261133000,
            submoduleId = null,
            configurationMode = null,
            implClassName = "com.google.android.gms.chimera.modules.mlkit.docscan.ui.AppContextProvider"
        ),
        ModuleEntry(
            moduleId = "com.google.android.gms.tflite_dynamite",
            moduleName = "TfliteDynamiteDynamite.integ",
            moduleVersion = 252130102,
            submoduleId = null,
            configurationMode = null,
            implClassName = null
        ),
        ModuleEntry(
            moduleId = "com.google.android.gms.vision.barcode",
            moduleName = "VisionBarcode.optional",
            moduleVersion = 253434000,
            submoduleId = null,
            configurationMode = null,
            implClassName = null
        ),
        ModuleEntry(
            moduleId = "com.google.android.gms.vision.face",
            moduleName = "VisionFace.optional",
            moduleVersion = 261133000,
            submoduleId = null,
            configurationMode = null,
            implClassName = null
        ),
        ModuleEntry(
            moduleId = "com.google.mlkit.dynamite.face",
            moduleName = "VisionFace.optional",
            moduleVersion = 261133000,
            submoduleId = null,
            configurationMode = null,
            implClassName = null
        ),
        ModuleEntry(
            moduleId = "com.google.android.gms.vision.custom.ica",
            moduleName = "VisionIca.optional",
            moduleVersion = 261133000,
            submoduleId = null,
            configurationMode = null,
            implClassName = null
        ),
        ModuleEntry(
            moduleId = "com.google.android.gms.vision.ica",
            moduleName = "VisionIca.optional",
            moduleVersion = 261133000,
            submoduleId = null,
            configurationMode = null,
            implClassName = null
        ),
        ModuleEntry(
            moduleId = "com.google.android.gms.vision.ocr",
            moduleName = "VisionOcr.optional",
            moduleVersion = 261133000,
            submoduleId = null,
            configurationMode = null,
            implClassName = null
        ),
        // ── Built-in base modules (dependencies of optional modules) ──
        ModuleEntry(
            moduleId = "com.google.android.gms.ocr",
            moduleName = "ROOT",
            moduleVersion = 261133000,
            submoduleId = null,
            configurationMode = null,
            implClassName = "com.google.android.gms.chimera.modules.ocr.AppContextProvider"
        ),
        ModuleEntry(
            moduleId = "com.google.android.gms.vision",
            moduleName = "ROOT",
            moduleVersion = 2073,
            submoduleId = null,
            configurationMode = null,
            implClassName = "com.google.android.gms.chimera.modules.vision.AppContextProvider"
        ),
        ModuleEntry(
            moduleId = "com.google.android.gms.vision.dynamite",
            moduleName = "ROOT",
            moduleVersion = 2703,
            submoduleId = null,
            configurationMode = null,
            implClassName = null
        ),
        ModuleEntry(
            moduleId = "com.google.android.gms.tflite",
            moduleName = "ROOT",
            moduleVersion = 261133000,
            submoduleId = null,
            configurationMode = null,
            implClassName = "com.google.android.gms.chimera.modules.tflite.AppContextProvider"
        ),
        ModuleEntry(
            moduleId = "com.google.android.gms.mlkit_ocr_common",
            moduleName = "MlkitOcrCommon.optional",
            moduleVersion = 261133000,
            submoduleId = null,
            configurationMode = null,
            implClassName = null
        ),
        ModuleEntry(
            moduleId = "com.google.android.gms.mlkit.langid",
            moduleName = "MlkitLangid.optional",
            moduleVersion = 261133000,
            submoduleId = null,
            configurationMode = null,
            implClassName = null
        ),
        ModuleEntry(
            moduleId = "com.google.android.gms.mlkit.nlclassifier",
            moduleName = "MlkitNlclassifier.optional",
            moduleVersion = 261133000,
            submoduleId = null,
            configurationMode = null,
            implClassName = null
        ),
        ModuleEntry(
            moduleId = "com.google.android.gms.mlkit_smartreply",
            moduleName = "MlkitSmartreply.optional",
            moduleVersion = 261133000,
            submoduleId = null,
            configurationMode = null,
            implClassName = null
        ),
        ModuleEntry(
            moduleId = "com.google.android.gms.mlkit_ocr_chinese",
            moduleName = "MlkitOcrChinese.optional",
            moduleVersion = 261133000,
            submoduleId = null,
            configurationMode = null,
            implClassName = null
        ),
        ModuleEntry(
            moduleId = "com.google.android.gms.mlkit_ocr_japanese",
            moduleName = "MlkitOcrJapanese.optional",
            moduleVersion = 261133000,
            submoduleId = null,
            configurationMode = null,
            implClassName = null
        ),
        ModuleEntry(
            moduleId = "com.google.android.gms.mlkit_ocr_korean",
            moduleName = "MlkitOcrKorean.optional",
            moduleVersion = 261133000,
            submoduleId = null,
            configurationMode = null,
            implClassName = null
        ),
        ModuleEntry(
            moduleId = "com.google.android.gms.mlkit_ocr_devanagari",
            moduleName = "MlkitOcrDevanagari.optional",
            moduleVersion = 261133000,
            submoduleId = null,
            configurationMode = null,
            implClassName = null
        ),
        ModuleEntry(
            moduleId = "com.google.android.gms.vision.custom.ica",
            moduleName = "VisionCustomIca.optional",
            moduleVersion = 261133000,
            submoduleId = null,
            configurationMode = null,
            implClassName = null
        ),
        // ── Subject Segmentation ──
        ModuleEntry(
            moduleId = "com.google.android.gms.mlkit_subject_segmentation",
            moduleName = "MlkitSubjectSegmentation.optional",
            moduleVersion = 261133000,
            submoduleId = null,
            configurationMode = null,
            implClassName = null
        ),
        // ── Games ──
        ModuleEntry(
            moduleId = "com.google.android.gms.games",
            moduleName = "Games.optional",
            moduleVersion = 261133000,
            submoduleId = null,
            configurationMode = null,
            implClassName = null
        ),
        ModuleEntry(
            moduleId = "com.google.android.gms.games_full",
            moduleName = "Games.optional",
            moduleVersion = 261133000,
            submoduleId = null,
            configurationMode = null,
            implClassName = "com.google.android.gms.chimera.modules.games.full.AppContextProvider"
        ),
        ModuleEntry(
            moduleId = "com.google.android.gms.games_upgrade",
            moduleName = "Games.optional",
            moduleVersion = 261133000,
            submoduleId = null,
            configurationMode = null,
            implClassName = "com.google.android.gms.chimera.modules.games.upgrade.AppContextProvider"
        ),
    )
    private val moduleInfoByModuleId: Map<String, ModuleEntry> = moduleInfos.associateBy { it.moduleId }
    private val moduleInfoByModuleName: Map<String, ModuleEntry> = moduleInfos.associateBy { it.moduleName }

    fun getAllModules(): List<ModuleEntry> {
        return moduleInfos
    }

    fun getModuleInfoByModuleId(moduleId: String): ModuleEntry? {
        return moduleInfoByModuleId[moduleId]
    }
    fun getModuleInfoByModuleName(moduleName: String): ModuleEntry? {
        return moduleInfoByModuleName[moduleName]
    }
}
