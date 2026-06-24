package com.google.android.chimera.config.registry

data class ComponentRoute(
    val originClassName: String,
    val chimeraClassName: String,
    val moduleId: String
)

data class BoundServiceRoute(
    val action: String,
    val chimeraClassName: String
)

data class ProviderRoute(
    val proxyClassName: String,
    val chimeraClassName: String,
    val moduleId: String
)

data class ReceiverRoute(
    val proxyClassName: String,
    val chimeraClassName: String,
    val moduleId: String
)

object ChimeraRegistry {
    private val activity_routes = listOf(
        ComponentRoute(
            originClassName = "com.google.android.gms.mlkit.barcode.ui.PlatformBarcodeScanningActivityProxy",
            chimeraClassName = "com.google.android.gms.mlkit.barcode.ui.PlatformBarcodeScanningActivity",
            moduleId = "com.google.android.gms.mlkit.barcode"
        ),
        ComponentRoute(
            originClassName = "com.google.android.gms.mlkit.barcode.ui.BarcodeScanningActivityProxy",
            chimeraClassName = "com.google.android.gms.mlkit.barcode.ui.BarcodeScanningActivity",
            moduleId = "com.google.android.gms.mlkit.barcode"
        ),
        ComponentRoute(
            originClassName = "com.google.android.gms.mlkit.docscan.ui.DocumentScanningActivity",
            chimeraClassName = "com.google.android.gms.mlkit.docscan.ui.DocumentScanningChimeraActivity",
            moduleId = "com.google.android.gms.mlkit_docscan_ui"
        ),
        // ── OCR Activities ──
        ComponentRoute(
            originClassName = "com.google.android.gms.ocr.SecuredCreditCardOcrActivity",
            chimeraClassName = "com.google.android.gms.ocr.credit.SecuredCreditCardOcrChimeraActivity",
            moduleId = "com.google.android.gms.ocr"
        ),
        ComponentRoute(
            originClassName = "com.google.android.gms.ocr.GiftCardOcrActivity",
            chimeraClassName = "com.google.android.gms.ocr.giftcard.GiftCardOcrChimeraActivity",
            moduleId = "com.google.android.gms.ocr"
        ),
        ComponentRoute(
            originClassName = "com.google.android.gms.wallet.ocr.CardRecognitionShimProxyActivity",
            chimeraClassName = "com.google.android.gms.wallet.ocr.CardRecognitionShimChimeraActivity",
            moduleId = "com.google.android.gms.ocr"
        ),
        // ── Games Activities ──
        ComponentRoute(
            originClassName = "com.google.android.gms.games.ui.ingame.InGameUiActivity",
            chimeraClassName = "com.google.android.gms.games.ui.ingame.InGameUiChimeraActivity",
            moduleId = "com.google.android.gms.games"
        ),
        ComponentRoute(
            originClassName = "com.google.android.gms.games.ui.ingame.FeatureNotAvailableActivity",
            chimeraClassName = "com.google.android.gms.games.ui.ingame.dialog.FeatureNotAvailableChimeraActivity",
            moduleId = "com.google.android.gms.games"
        ),
        ComponentRoute(
            originClassName = "com.google.android.gms.games.ui.signinflow.SignInActivity",
            chimeraClassName = "com.google.android.gms.games.ui.signinflow.SignInChimeraActivity",
            moduleId = "com.google.android.gms.games"
        ),
        ComponentRoute(
            originClassName = "com.google.android.gms.games.ui.settingsv2.GamesSettingsActivity",
            chimeraClassName = "com.google.android.gms.games.ui.settingsv2.GamesSettingsChimeraActivity",
            moduleId = "com.google.android.gms.games"
        ),
        ComponentRoute(
            originClassName = "com.google.android.gms.games.ui.profile.CreateProfileActivity",
            chimeraClassName = "com.google.android.gms.games.ui.profile.entrypoint.CreateProfileChimeraActivity",
            moduleId = "com.google.android.gms.games"
        ),
        ComponentRoute(
            originClassName = "com.google.android.gms.games.ui.account.SelectAccountActivity",
            chimeraClassName = "com.google.android.gms.games.ui.settingsv2.accountselector.entrypoint.SelectAccountChimeraActivity",
            moduleId = "com.google.android.gms.games"
        ),
        ComponentRoute(
            originClassName = "com.google.android.gms.games.ui.promotions.InGamePromotionsActivity",
            chimeraClassName = "com.google.android.gms.games.promotions.ui.InGamePromotionsChimeraActivity",
            moduleId = "com.google.android.gms.games"
        ),
        ComponentRoute(
            originClassName = "com.google.android.gms.games.ui.recall.ProfilelessRecallTrampolineActivity",
            chimeraClassName = "com.google.android.gms.games.ui.recall.ProfilelessRecallTrampolineChimeraActivity",
            moduleId = "com.google.android.gms.games"
        ),
        ComponentRoute(
            originClassName = "com.google.android.gms.games.ui.recall.ProfilelessRecallPrivacySettingsActivity",
            chimeraClassName = "com.google.android.gms.games.ui.recall.ProfilelessRecallPrivacySettingsChimeraActivity",
            moduleId = "com.google.android.gms.games"
        ),
        ComponentRoute(
            originClassName = "com.google.android.gms.games.ui.upsell.InstallPlayGamesActivity",
            chimeraClassName = "com.google.android.gms.games.installpga.install.activity.entrypoint.InstallPlayGamesChimeraActivity",
            moduleId = "com.google.android.gms.games"
        ),
        ComponentRoute(
            originClassName = "com.google.android.gms.games.ui.upsell.InGameUiProxyActivity",
            chimeraClassName = "com.google.android.gms.games.installpga.ingameuiproxy.InGameUiProxyChimeraActivity",
            moduleId = "com.google.android.gms.games"
        ),
        ComponentRoute(
            originClassName = "com.google.android.gms.games.ui.videoproxy.VideoProxyActivity",
            chimeraClassName = "com.google.android.gms.games.ui.videoproxy.VideoProxyChimeraActivity",
            moduleId = "com.google.android.gms.games"
        ),
        ComponentRoute(
            originClassName = "com.google.android.gms.games.ui.video.ScreenCaptureRequestActivity",
            chimeraClassName = "com.google.android.gms.games.ui.video.ScreenCaptureRequestChimeraActivity",
            moduleId = "com.google.android.gms.games"
        ),
        ComponentRoute(
            originClassName = "com.google.android.gms.games.PlayGamesUpgradeActivity",
            chimeraClassName = "com.google.android.gms.games.entrypoint.UpgradeModuleEntryPointChimeraActivity",
            moduleId = "com.google.android.gms.games"
        ),
        ComponentRoute(
            originClassName = "com.google.android.gms.games.InstallPlayGamesActivity",
            chimeraClassName = "com.google.android.gms.games.install.activity.entrypoint.InstallPlayGamesChimeraActivity",
            moduleId = "com.google.android.gms.games"
        ),
    )

    private val bound_service_routes = listOf(
        BoundServiceRoute(
            action = "com.google.android.gms.clearcut.service.START",
            chimeraClassName = "com.google.android.gms.chimera.PersistentDirectBootAwareApiService"
        ),
        BoundServiceRoute(
            action = "com.google.android.gms.chimera.container.moduleinstall.ModuleInstallService.START",
            chimeraClassName = "com.google.android.gms.chimera.GmsApiService"
        ),
        BoundServiceRoute(
            action = "com.google.android.gms.phenotype.service.START",
            chimeraClassName = "com.google.android.gms.chimera.PersistentApiService"
        ),
        // ── OCR Services ──
        BoundServiceRoute(
            action = "com.google.android.gms.ocr.service.START",
            chimeraClassName = "com.google.android.gms.chimera.GmsApiService"
        ),
        BoundServiceRoute(
            action = "com.google.android.gms.ocr.service.internal.START",
            chimeraClassName = "com.google.android.gms.chimera.GmsInternalApiService"
        ),
        BoundServiceRoute(
            action = "com.google.android.gms.ocr.service.ModelCleanUpTaskService",
            chimeraClassName = "com.google.android.gms.chimera.GmsInternalBoundBrokerService"
        ),
        // ── TFLite Services ──
        BoundServiceRoute(
            action = "com.google.android.gms.learning.tflite.EXAMPLE_STORE",
            chimeraClassName = "com.google.android.gms.chimera.GmsInternalBoundBrokerService"
        ),
        BoundServiceRoute(
            action = "com.google.android.gms.tflite.examplestore.TfLiteExampleStoreService",
            chimeraClassName = "com.google.android.gms.chimera.GmsInternalBoundBrokerService"
        ),
        BoundServiceRoute(
            action = "com.google.android.gms.tflite.examplestore.TfLiteExampleStoreDataTtlService",
            chimeraClassName = "com.google.android.gms.chimera.GmsInternalBoundBrokerService"
        ),
        // ── Games Services ──
        BoundServiceRoute(
            action = "com.google.android.gms.games.service.START",
            chimeraClassName = "com.google.android.gms.chimera.GmsApiService"
        ),
        BoundServiceRoute(
            action = "com.google.android.gms.games.service.START_ASYNC",
            chimeraClassName = "com.google.android.gms.chimera.GmsApiService"
        ),
        BoundServiceRoute(
            action = "com.google.android.gms.games.internal.connect.service.START",
            chimeraClassName = "com.google.android.gms.chimera.GmsApiService"
        ),
        BoundServiceRoute(
            action = "com.google.android.gms.games.internal.recall.service.START",
            chimeraClassName = "com.google.android.gms.chimera.GmsApiService"
        ),
        BoundServiceRoute(
            action = "com.google.android.gms.games.service.ASYNC",
            chimeraClassName = "com.google.android.gms.chimera.GmsApiService"
        ),
        BoundServiceRoute(
            action = "com.google.android.gms.games.signin.service.START",
            chimeraClassName = "com.google.android.gms.chimera.GmsApiService"
        ),
        BoundServiceRoute(
            action = "com.google.android.gms.games.signin.service.INTENT",
            chimeraClassName = "com.google.android.gms.chimera.GmsApiService"
        ),
        BoundServiceRoute(
            action = "com.google.android.gms.games.profile.api.GamesProfileApiService.START",
            chimeraClassName = "com.google.android.gms.chimera.GmsApiService"
        ),
        BoundServiceRoute(
            action = "com.google.android.gms.games.service.promotion.START",
            chimeraClassName = "com.google.android.gms.chimera.GmsBoundBrokerService"
        ),
        BoundServiceRoute(
            action = "com.google.android.gms.games.service.PlayerGameEventsUploadService",
            chimeraClassName = "com.google.android.gms.chimera.GmsInternalBoundBrokerService"
        ),
        BoundServiceRoute(
            action = "com.google.android.gms.games.service.PlayerGameEventsCleanupService",
            chimeraClassName = "com.google.android.gms.chimera.GmsInternalBoundBrokerService"
        ),
        BoundServiceRoute(
            action = "com.google.android.play.games.service.START_1P",
            chimeraClassName = "com.google.android.gms.chimera.GmsApiService"
        ),
    )

    // ── ContentProvider Routes ──
    private val provider_routes = listOf(
        ProviderRoute(
            proxyClassName = "com.google.android.gms.games.chimera.GamesContentProviderProxy",
            chimeraClassName = "com.google.android.gms.games.provider.PlayGamesContentProvider",
            moduleId = "com.google.android.gms.games"
        ),
    )

    // ── BroadcastReceiver Routes ──
    private val receiver_routes = listOf(
        ReceiverRoute(
            proxyClassName = "com.google.android.gms.games.chimera.InternalIntentReceiverProxy",
            chimeraClassName = "com.google.android.gms.games.internalreceiver.entrypoint.InternalBroadcastReceiver",
            moduleId = "com.google.android.gms.games"
        ),
        ReceiverRoute(
            proxyClassName = "com.google.android.gms.vision.DependencyBroadcastReceiverProxy",
            chimeraClassName = "com.google.android.gms.vision.service.DependencyBroadcastReceiver",
            moduleId = "com.google.android.gms.vision"
        ),
    )

    val activity_routes_map = activity_routes.associateBy { it.originClassName }
    val provider_routes_map = provider_routes.associateBy { it.proxyClassName }
    val receiver_routes_map = receiver_routes.associateBy { it.proxyClassName }

    fun findChimeraActivity(originClassName: String): ComponentRoute? {
        return activity_routes_map[originClassName]
    }

    fun findChimeraProvider(proxyClassName: String): ProviderRoute? {
        return provider_routes_map[proxyClassName]
    }

    fun findChimeraReceiver(proxyClassName: String): ReceiverRoute? {
        return receiver_routes_map[proxyClassName]
    }
}