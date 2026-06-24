package com.google.android.chimera.component

import android.app.Service
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.IBinder
import android.os.StrictMode
import android.util.Log
import com.google.android.chimera.ChimeraApkLoader
import com.google.android.chimera.ChimeraComponentProxy
import com.google.android.chimera.ChimeraModuleLdr
import com.google.android.chimera.ChimeraModuleContextProvider
import com.google.android.chimera.ChimeraProxyCallback
import com.google.android.chimera.GmsContextWrapper
import com.google.android.chimera.InstanceProvider
import com.google.android.chimera.ModuleContext
import com.google.android.chimera.config.ChimeraConfigManager
import com.google.android.chimera.config.ChimeraModuleBootstrap

/**
 * Chimera Service Proxy — equivalent of GMS's aapm/bbme.
 *
 * Loads a dynamic module's chimera.Service implementation and delegates
 * all lifecycle methods to it. If the module is not available,
 * subclasses can provide a fallback service implementation.
 *
 * GMS architecture:
 *   aapm (ChimeraServiceProxy, abstract)
 *     └── bbme (GmsServiceProxy)
 *           └── GamesAndroidServiceProxy (empty)
 *
 * Flow:
 *   attachBaseContext → load module via ChimeraModuleLdr
 *   onCreate → delegate to module's chimera.Service.onCreate()
 *   onBind → convert chimera-action intent, delegate to module's onBind()
 *   onDestroy → delegate to module's onDestroy()
 */
abstract class ChimeraServiceProxy : Service(),
    ChimeraModuleContextProvider,
    com.google.android.chimera.Service.ProxyCallbacks {

    companion object {
        private const val TAG = "ChimeraServiceProxy"
    }

    /** The loaded module's Service implementation */
    private var moduleService: com.google.android.chimera.Service? = null

    /** Module ID to load (subclass must override) */
    abstract fun getModuleId(): String

    /** Module name to load (subclass must override) */
    abstract fun getModuleName(): String

    /** Chimera class name of the module's Service implementation */
    abstract fun getChimeraServiceClassName(): String

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase)
        val oldPolicy = StrictMode.allowThreadDiskWrites()
        try {
            ChimeraModuleBootstrap.ensureInitialized(newBase)
            loadModuleService()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to load module service for ${getModuleId()}", e)
        } finally {
            StrictMode.setThreadPolicy(oldPolicy)
        }
    }

    private fun loadModuleService() {
        val moduleId = getModuleId()
        val moduleName = getModuleName()

        val module = ChimeraConfigManager.findModuleByModuleId(moduleId)
            ?: ChimeraConfigManager.findModuleByModuleName(moduleName)

        if (module == null || module.installedApkPath.isNullOrEmpty()) {
            Log.d(TAG, "Module not found for $moduleId, triggering download and using fallback")
            triggerModuleDownload()
            return
        }

        val moduleVersion = module.moduleVersion.toIntOrNull() ?: 0
        val moduleData = try {
            ChimeraModuleLdr.loadModule(this, moduleId, moduleName, moduleVersion)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to load module $moduleId", e)
            null
        }

        if (moduleData == null) {
            Log.d(TAG, "Module APK not available for $moduleId")
            return
        }

        try {
            // Resolve the chimera service class name:
            // 1. Try service route from ChimeraConfigManager (registered from module's ChimeraManifest.pb)
            // 2. Fallback to hardcoded getChimeraServiceClassName()
            val chimeraPrefix = ChimeraConfigManager.getChimeraPrefix()
            val configuredClassName = ChimeraConfigManager.findChimeraBoundService(
                javaClass.name.removePrefix("com.google.android.gms")
            )?.moduleChimeraName

            val serviceClassName = when {
                configuredClassName != null && configuredClassName.startsWith(".") ->
                    "$chimeraPrefix$configuredClassName"
                configuredClassName != null -> configuredClassName
                getChimeraServiceClassName().startsWith(".") ->
                    "$chimeraPrefix${getChimeraServiceClassName()}"
                else -> getChimeraServiceClassName()
            }
            Log.d(TAG, "Resolved service class: $serviceClassName")

            val serviceClass = moduleData.context.classLoader
                .loadClass(serviceClassName)

            val instance = serviceClass.getDeclaredConstructor().newInstance()
            val chimeraService = when {
                instance is com.google.android.chimera.Service -> instance
                instance is InstanceProvider -> instance.getChimeraImpl() as? com.google.android.chimera.Service
                else -> null
            }

            if (chimeraService != null) {
                // GMS (aapm): setProxy(containerService, moduleContext)
                // This sets the container service reference and attaches the module context
                val moduleContext = GmsContextWrapper(moduleData.context)
                chimeraService.setProxy(this, moduleContext)
                moduleService = chimeraService
                Log.d(TAG, "Module service loaded: $serviceClassName")
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to instantiate module service: ${getChimeraServiceClassName()}", e)
        }
    }

    override fun onCreate() {
        super.onCreate()
        moduleService?.onCreate()
    }

    override fun onBind(intent: Intent?): IBinder? {
        if (intent == null) return null

        val resolvedIntent = resolveChimeraIntent(intent)
        val service = moduleService
        if (service != null) {
            Log.d(TAG, "Delegating onBind to module service: ${resolvedIntent.action}")
            return service.onBind(resolvedIntent)
        }

        // GMS behavior: return null binder when module not available.
        // Client SDK will handle retry after module is downloaded.
        Log.w(TAG, "Module not available, returning null binder for: ${resolvedIntent.action}")
        return null
    }

    override fun onUnbind(intent: Intent?): Boolean {
        if (intent == null) return false
        val resolvedIntent = resolveChimeraIntent(intent)
        return moduleService?.onUnbind(resolvedIntent) ?: false
    }

    override fun onRebind(intent: Intent?) {
        if (intent == null) return
        val resolvedIntent = resolveChimeraIntent(intent)
        moduleService?.onRebind(resolvedIntent)
    }

    override fun onDestroy() {
        moduleService?.onDestroy()
        super.onDestroy()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent != null) {
            val resolvedIntent = resolveChimeraIntent(intent)
            moduleService?.onStart(resolvedIntent, startId)
        }
        return START_NOT_STICKY
    }

    /**
     * GMS aapm.h(): Convert chimera-action Intent to real action.
     */
    private fun resolveChimeraIntent(intent: Intent): Intent {
        if (intent.action != "com.google.android.chimera.BoundService.START") {
            return intent
        }
        val uri = intent.data ?: return intent
        val realAction = uri.schemeSpecificPart
        if (uri.scheme == "chimera-action" && !realAction.isNullOrEmpty()) {
            return Intent(intent).apply {
                action = realAction
                data = Uri.Builder().scheme("chimera-action").build()
            }
        }
        return intent
    }

    /**
     * Trigger async module download when the module is not available.
     * GMS (bbme.d + bbos): triggers download via module manager.
     * Here we launch the download UI Activity (REQUEST_FEATURES_WITH_UI)
     * which handles the actual download. The download happens in background.
     * Next time the service is bound, the module will be loaded.
     *
     * Subclasses can override to customize download trigger behavior.
     */
    protected open fun triggerModuleDownload() {
        Log.d(TAG, "Module ${getModuleName()} not available, download can be triggered by client via ModuleInstallClient")
    }

    // ProxyCallbacks interface (chimera.Service delegates back to container)
    override fun superOnCreate() { super.onCreate() }
    override fun superOnDestroy() { super.onDestroy() }
    override fun superOnStartCommand(intent: Intent?, flags: Int, startId: Int): Int =
        super.onStartCommand(intent, flags, startId)
    override fun superStopSelf() { stopSelf() }
    override fun superStopSelf(startId: Int) { stopSelf(startId) }
    override fun superStopSelfResult(startId: Int): Boolean = stopSelfResult(startId)

    // ChimeraModuleContextProvider interface
    override fun createContextWrapper(proxy: Any?, baseContext: Context): Context {
        return GmsContextWrapper(baseContext)
    }

    override fun createModuleContext(module: Any?, moduleClass: Class<*>?, context: Context): Context {
        return GmsContextWrapper(context)
    }

    override fun setProxyWrapper(proxy: Any?, context: Context) {
        // Service proxy doesn't use proxy wrapper pattern
    }

    override fun setProxyWrapper(moduleName: String?, proxy: Any?, context: Context) {
        setProxyWrapper(proxy, context)
    }
}
