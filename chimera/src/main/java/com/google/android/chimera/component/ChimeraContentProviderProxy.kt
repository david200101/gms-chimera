package com.google.android.chimera.component

import android.content.ContentValues
import android.content.Context
import android.content.res.Configuration
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.os.StrictMode
import android.util.Log
import com.google.android.chimera.ChimeraModuleLdr
import com.google.android.chimera.ChimeraModuleContextProvider
import com.google.android.chimera.GmsContextWrapper
import com.google.android.chimera.InstanceProvider
import com.google.android.chimera.config.ChimeraConfigManager
import com.google.android.chimera.config.ChimeraModuleBootstrap

/**
 * Chimera ContentProvider Proxy — equivalent of GMS's aanr/bbmd.
 *
 * Loads a dynamic module's chimera.ContentProvider implementation and delegates
 * all provider methods to it. Ref-counted lazy loading: the module is loaded
 * on the first query/insert/update/delete/call, not at attachInfo() time.
 *
 * GMS architecture:
 *   aanr (ChimeraContentProviderProxy, abstract)
 *     └── bbmd (GmsContentProviderProxy)
 *           └── GamesContentProviderProxy (empty leaf)
 *
 * FlatBuffer config.fb lookup: binary search in providers vector (offset 20)
 * by proxy class name → module index + impl class name.
 */
abstract class ChimeraContentProviderProxy : android.content.ContentProvider(),
    ChimeraModuleContextProvider,
    com.google.android.chimera.ContentProvider.ProxyCallbacks {

    companion object {
        private const val TAG = "ChimeraCPProxy"
    }

    /** The loaded module's ContentProvider implementation */
    private var moduleProvider: com.google.android.chimera.ContentProvider? = null
    private var loadAttempted = false

    /** Module ID to load (subclass must override) */
    abstract fun getModuleId(): String

    /** Module name to load (subclass must override) */
    abstract fun getModuleName(): String

    /** Chimera class name of the module's ContentProvider implementation */
    abstract fun getChimeraProviderClassName(): String

    override fun onCreate(): Boolean {
        // Lazy init: don't load the module here, wait for first call
        return true
    }

    /**
     * Ensure the module provider is loaded. Called before every delegation.
     * GMS (aanr.a): ref-counted lazy load with shutdown timer.
     * We simplify: no ref-counting, just lazy load once.
     */
    private fun ensureModuleProvider(): com.google.android.chimera.ContentProvider? {
        moduleProvider?.let { return it }
        if (loadAttempted) return null

        synchronized(this) {
            moduleProvider?.let { return it }
            if (loadAttempted) return null
            loadAttempted = true

            val ctx = context ?: return null
            val oldPolicy = StrictMode.allowThreadDiskWrites()
            try {
                ChimeraModuleBootstrap.ensureInitialized(ctx)
                loadModuleProvider(ctx)
            } catch (e: Exception) {
                Log.w(TAG, "Failed to load module provider for ${getModuleId()}", e)
            } finally {
                StrictMode.setThreadPolicy(oldPolicy)
            }
        }
        return moduleProvider
    }

    private fun loadModuleProvider(ctx: Context) {
        val moduleId = getModuleId()
        val moduleName = getModuleName()

        val module = ChimeraConfigManager.findModuleByModuleId(moduleId)
            ?: ChimeraConfigManager.findModuleByModuleName(moduleName)

        if (module == null || module.installedApkPath.isNullOrEmpty()) {
            Log.d(TAG, "Module not found for $moduleId")
            return
        }

        val moduleVersion = module.moduleVersion.toIntOrNull() ?: 0
        val moduleData = try {
            ChimeraModuleLdr.loadModule(ctx, moduleId, moduleName, moduleVersion)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to load module $moduleId", e)
            null
        } ?: return

        try {
            val chimeraPrefix = ChimeraConfigManager.getChimeraPrefix()
            val className = getChimeraProviderClassName().let {
                if (it.startsWith(".")) "$chimeraPrefix$it" else it
            }

            val providerClass = moduleData.context.classLoader.loadClass(className)
            val instance = providerClass.getDeclaredConstructor().newInstance()
            val chimeraProvider = when {
                instance is com.google.android.chimera.ContentProvider -> instance
                instance is InstanceProvider ->
                    instance.getChimeraImpl() as? com.google.android.chimera.ContentProvider
                else -> null
            }

            if (chimeraProvider != null) {
                val moduleContext = GmsContextWrapper(moduleData.context)
                chimeraProvider.setProxy(this, moduleContext)
                chimeraProvider.onCreate()
                moduleProvider = chimeraProvider
                Log.d(TAG, "Module provider loaded: $className")
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to instantiate module provider: ${getChimeraProviderClassName()}", e)
        }
    }

    // ── ContentProvider method delegation ──

    override fun query(
        uri: Uri, projection: Array<out String>?,
        selection: String?, selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor? {
        val provider = ensureModuleProvider() ?: return null
        return provider.query(uri, projection as? Array<String>, selection, selectionArgs as? Array<String>, sortOrder)
    }

    override fun getType(uri: Uri): String? {
        val provider = ensureModuleProvider() ?: return null
        return provider.getType(uri)
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? {
        val provider = ensureModuleProvider() ?: return null
        return provider.insert(uri, values)
    }

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int {
        val provider = ensureModuleProvider() ?: return 0
        return provider.delete(uri, selection, selectionArgs as? Array<String>)
    }

    override fun update(
        uri: Uri, values: ContentValues?,
        selection: String?, selectionArgs: Array<out String>?
    ): Int {
        val provider = ensureModuleProvider() ?: return 0
        return provider.update(uri, values, selection, selectionArgs as? Array<String>)
    }

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        val provider = ensureModuleProvider() ?: return null
        return provider.call(method, arg, extras)
    }

    override fun shutdown() {
        moduleProvider?.shutdown()
        super.shutdown()
    }

    // ── ProxyCallbacks (module delegates back to container) ──

    override fun superGetCallingPackage(): String? = callingPackage

    override fun superGetContext(): Context? = context

    override fun superOnConfigurationChanged(config: Configuration?) {
        // No-op for content providers
    }

    // ── ChimeraModuleContextProvider ──

    override fun createContextWrapper(proxy: Any?, baseContext: Context): Context {
        return GmsContextWrapper(baseContext)
    }

    override fun createModuleContext(module: Any?, moduleClass: Class<*>?, context: Context): Context {
        return GmsContextWrapper(context)
    }

    override fun setProxyWrapper(proxy: Any?, context: Context) {}
    override fun setProxyWrapper(moduleName: String?, proxy: Any?, context: Context) {}
}
