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

        val launchActivity: String? = null,
    )

    private const val TFLITE_DEP = "TfliteDynamiteDynamite.integ:260580502100400"
    private const val VISION_OCR_DEP = "VisionOcr.optional:261434100000"
    private const val OCR_COMMON_DEP = "MlkitOcrCommon.optional:261434100400"

    val modules = listOf(
        DynamicModule(
            moduleId = "com.google.android.gms.mlkit_docscan_ui",
            moduleName = "MlkitDocscanUi.optional",
            features = listOf("mlkit.docscan.ui"),
            implClassName = "com.google.android.gms.chimera.modules.mlkit.docscan.ui.AppContextProvider",
            dependencies = listOf("MlkitDocscan.optional:261434100400", TFLITE_DEP),
            launchActivity = "com.google.android.gms.mlkit.docscan.ui.DocumentScanningActivity"
        ),
        DynamicModule(
            moduleId = "com.google.android.gms.mlkit_docscan_crop",
            moduleName = "MlkitDocscan.optional",
            features = listOf(
                "mlkit.docscan.crop", "mlkit.docscan.detect",
                "mlkit.docscan.enhance", "mlkit.docscan.shadow"
            ),
            dependencies = listOf(TFLITE_DEP)
        ),
        DynamicModule(
            moduleId = "com.google.android.gms.mlkit_docscan_stain",
            moduleName = "MlkitDocscanStain.optional",
            features = listOf("mlkit.docscan.stain"),
            dependencies = listOf(TFLITE_DEP)
        ),
        DynamicModule(
            moduleId = "com.google.android.gms.mlkit.barcode.ui",
            moduleName = "MlkitBarcodeUi.optional",
            features = listOf("mlkit.barcode.ui"),
            implClassName = "com.google.android.gms.chimera.modules.mlkit.barcode.ui.AppContextProvider",
            dependencies = listOf("VisionBarcode.optional:261434100400", TFLITE_DEP),
            launchActivity = "com.google.android.gms.mlkit.barcode.ui.PlatformBarcodeScanningActivityProxy"
        ),
        DynamicModule(
            moduleId = "com.google.android.gms.mlkit.langid",
            moduleName = "MlkitLangid.optional",
            rawVersion = "261434100000",
            features = listOf("mlkit.langid"),
            dependencies = listOf(TFLITE_DEP)
        ),
        DynamicModule(
            moduleId = "com.google.android.gms.mlkit.nlclassifier",
            moduleName = "MlkitNlclassifier.optional",
            features = listOf("mlkit.nlclassifier"),
            dependencies = listOf(TFLITE_DEP)
        ),
        DynamicModule(
            moduleId = "com.google.android.gms.mlkit_ocr_common",
            moduleName = "MlkitOcrCommon.optional",
            features = listOf("mlkit.ocr.common"),
            dependencies = listOf(VISION_OCR_DEP, TFLITE_DEP)
        ),
        DynamicModule(
            moduleId = "com.google.android.gms.mlkit_ocr_chinese",
            moduleName = "MlkitOcrChinese.optional",
            rawVersion = "261434100000",
            features = listOf("mlkit.ocr.chinese"),
            dependencies = listOf(OCR_COMMON_DEP, TFLITE_DEP)
        ),
        DynamicModule(
            moduleId = "com.google.android.gms.mlkit_ocr_devanagari",
            moduleName = "MlkitOcrDevanagari.optional",
            rawVersion = "261434100000",
            features = listOf("mlkit.ocr.devanagari"),
            dependencies = listOf(OCR_COMMON_DEP, TFLITE_DEP)
        ),
        DynamicModule(
            moduleId = "com.google.android.gms.mlkit_ocr_japanese",
            moduleName = "MlkitOcrJapanese.optional",
            rawVersion = "261434100000",
            features = listOf("mlkit.ocr.japanese"),
            dependencies = listOf(OCR_COMMON_DEP, TFLITE_DEP)
        ),
        DynamicModule(
            moduleId = "com.google.android.gms.mlkit_ocr_korean",
            moduleName = "MlkitOcrKorean.optional",
            rawVersion = "261434100000",
            features = listOf("mlkit.ocr.korean"),
            dependencies = listOf(OCR_COMMON_DEP, TFLITE_DEP)
        ),
        DynamicModule(
            moduleId = "com.google.android.gms.mlkit_subject_segmentation",
            moduleName = "MlkitSubjectSegmentation.optional",
            features = listOf("mlkit.segmentation.subject"),
            dependencies = listOf(TFLITE_DEP)
        ),
        DynamicModule(
            moduleId = "com.google.android.gms.vision.barcode",
            moduleName = "VisionBarcode.optional",
            features = listOf("vision.barcode"),
        ),
        DynamicModule(
            moduleId = "com.google.android.gms.vision.face",
            moduleName = "VisionFace.optional",
            features = listOf("vision.face"),
        ),
        DynamicModule(
            moduleId = "com.google.android.gms.vision.ica",
            moduleName = "VisionIca.optional",
            features = listOf("vision.ica"),
        ),
        DynamicModule(
            moduleId = "com.google.android.gms.vision.custom.ica",
            moduleName = "VisionCustomIca.optional",
            features = listOf("vision.custom.ica"),
        ),
        DynamicModule(
            moduleId = "com.google.android.gms.vision.ocr",
            moduleName = "VisionOcr.optional",
            rawVersion = "261434100000",
            features = listOf("vision.ocr"),
            dependencies = listOf(TFLITE_DEP)
        ),
        DynamicModule(
            moduleId = "com.google.android.gms.tflite_dynamite",
            moduleName = "TfliteDynamiteDynamite.integ",
            moduleVersion = 260580502,
            rawVersion = "260580502100400",
            features = listOf("tflite_dynamite"),
        ),
        DynamicModule(
            moduleId = "com.google.android.gms.tflite_gpu_dynamite",
            moduleName = "TfliteGpuDynamiteDynamite.integ",
            moduleVersion = 260580502,
            rawVersion = "260580502100400",
            features = listOf("tflite_gpu_dynamite"),
        ),
        DynamicModule(
            moduleId = "com.google.android.gms.games_full",
            moduleName = "Games.optional",
            rawVersion = "261434100000",
            features = listOf(
                "games",
                "games_app_shortcuts",
                "games_game_streaks",
                "games_get_account_selection_intent",
                "games_get_privacy_settings_intent",
                "games_load_player_force_reload",
                "games_load_profile_capabilities",
                "games_player_game_events",
                "games_profile",
                "games_profile_refresh",
                "games_promotions",
                "games_public_gamer_profile",
                "games_recall",
                "games_report_player"
            ),
        ),
        DynamicModule(
            moduleId = "com.google.android.gms.game_platform",
            moduleName = "GamePlatform.optional",
            rawVersion = "261434150000",
            features = listOf("game_platform"),
        ),
        DynamicModule(
            moduleId = "com.google.android.gms.fastpair",
            moduleName = "Fastpair.optional",
            rawVersion = "261434100000",
            features = listOf("fast_pair"),
        ),
        DynamicModule(
            moduleId = "com.google.android.gms.spoon_pc",
            moduleName = "SpoonPc.optional",
            rawVersion = "261434150400",
            features = listOf("spoon_pc", "data_fetch", "serving"),
        ),
        DynamicModule(
            moduleId = "com.google.android.gms.identity_credentials_mobile",
            moduleName = "IdentityCredentialsPlatform.optional",
            features = listOf(
                "identity_credentials_platform",
                "CLEAR_CREATION_OPTIONS",
                "CLEAR_CREDENTIAL_STATE",
                "CLEAR_EXPORT",
                "CLEAR_REGISTRY",
                "CREATE_CREDENTIAL",
                "CREDENTIAL_REGISTRY",
                "EXPORT_CREDENTIALS_TO_DEVICE_SETUP",
                "GET_CREDENTIAL",
                "GET_CREDENTIAL_INFORMATION",
                "GET_CREDENTIAL_TRANSFER_CAPABILITIES",
                "IMPORT_CREDENTIALS",
                "IMPORT_CREDENTIALS_FOR_DEVICE_SETUP",
                "REGISTER_CREATION_OPTIONS",
                "REGISTER_EXPORT",
                "SIGNAL_CREDENTIAL_STATE"
            ),
        ),
        DynamicModule(
            moduleId = "com.google.android.gms.appsearch",
            moduleName = "Appsearch.optional",
            features = listOf("appsearch", "appsearch_impl", "appsearch_blobs"),
        ),
        DynamicModule(
            moduleId = "com.google.android.gms.home",
            moduleName = "Home.optional",
            features = listOf(
                "home",
                "home_client_session_handshake",
                "home_consume_batch_notifications",
                "home_cursor_window_for_interaction_client",
                "home_feature_permissions_consent",
                "home_hub_activation",
                "home_interaction",
                "home_local_hub_eligibility",
                "home_matter_chip",
                "home_matter_commission_device",
                "home_matter_commission_device_headless",
                "home_matter_request_sharing",
                "home_matter_resolve_dnssd_service",
                "home_matter_send_detected_beacons",
                "home_matter_set_half_sheet_enabled",
                "home_matter_settings_device_information",
                "home_matter_settings_device_list",
                "home_matter_settings_linked_services",
                "home_matter_settings_remove_device",
                "home_matter_setup_1p_device",
                "home_matter_share_device",
                "home_permissions",
                "home_send_commands_large",
                "home_wifi_presence"
            ),
        ),
        DynamicModule(
            moduleId = "com.google.android.gms.play_cloud_search",
            moduleName = "PlayCloudSearch.optional",
            rawVersion = "261434100000",
            features = listOf("play_cloud_search"),
        ),
        DynamicModule(
            moduleId = "com.google.android.gms.brella_dynamite",
            moduleName = "BrellaDynamite.optional",
            features = listOf("brella_dynamite"),
        ),
        DynamicModule(
            moduleId = "com.google.android.gms.dck",
            moduleName = "Dck.optional",
            rawVersion = "261434150400",
            features = listOf(
                "dck_management",
                "dck_apis",
                "dck_elevate_ble_connection_priority",
                "dck_feature_opt_in_api",
                "dck_get_all_digital_car_keys_from_native_app_api",
                "dck_get_digital_key_card_art_api",
                "dck_get_system_property_api",
                "dck_is_key_provisioned_api",
                "dck_is_vehicle_oem_supported_api",
                "dck_key_sharing_api",
                "dck_native_app_deep_linking",
                "dck_per_key_setting_api",
                "dck_prepare_for_owner_pairing_api",
                "dck_r3_apis",
                "dck_r4_sharing_apis",
                "dck_rke_apis",
                "dck_set_wearable_default_key_api",
                "dck_suspend_all_keys_with_callback_api",
                "dck_wear_os_support"
            ),
        ),
    )

    data class GmsVersion(val name: String, val versionCode: Int)

    val gmsVersions = listOf(
        GmsVersion("26.14.34", 261434035),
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
