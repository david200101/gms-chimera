package com.google.android.chimera.component

import android.content.Context
import android.content.Intent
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
 * Chimera BroadcastReceiver Proxy — equivalent of GMS's aamu/bbmc.
 *
 * Loads a dynamic module's chimera.BroadcastReceiver implementation and delegates
 * onReceive() to it. Unlike Service/ContentProvider, receivers are short-lived
 * so there is no ref-counting or shutdown timer.
 *
 * GMS architecture:
 *   aamu (ChimeraBroadcastReceiverProxy, abstract)
 *     └── bbmc (GmsBroadcastReceiverProxy)
 *           └── InternalIntentReceiverProxy (empty leaf)
 *
 * FlatBuffer config.fb lookup: binary search in receivers vector (offset 18)
 * by proxy class name → module index + impl class name.
 */
abstract class ChimeraBroadcastReceiverProxy : android.content.BroadcastReceiver(),
    ChimeraModuleContextProvider,
    com.google.android.chimera.BroadcastReceiver.ProxyCallbacks {

    companion object {
        private const val TAG = "ChimeraBRProxy"
    }

    /** Module ID to load (subclass must override) */
    abstract fun getModuleId(): String

    /** Module name to load (subclass must override) */
    abstract fun getModuleName(): String

    /** Chimera class name of the module's BroadcastReceiver implementation */
    abstract fun getChimeraReceiverClassName(): String

    override fun onReceive(context: Context, intent: Intent) {
        val oldPolicy = StrictMode.allowThreadDiskWrites()
        try {
            ChimeraModuleBootstrap.ensureInitialized(context)
            val receiver = loadModuleReceiver(context)
            if (receiver != null) {
                // Set the intent's ClassLoader to the module's ClassLoader
                intent.extras?.classLoader = receiver.classLoader
                receiver.onReceive(receiver, intent)
            } else {
                Log.w(TAG, "Module receiver not available for ${getModuleId()}, action=${intent.action}")
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to delegate onReceive for ${getModuleId()}", e)
        } finally {
            StrictMode.setThreadPolicy(oldPolicy)
        }
    }

    private fun loadModuleReceiver(ctx: Context): com.google.android.chimera.BroadcastReceiver? {
        val moduleId = getModuleId()
        val moduleName = getModuleName()

        val module = ChimeraConfigManager.findModuleByModuleId(moduleId)
            ?: ChimeraConfigManager.findModuleByModuleName(moduleName)

        if (module == null || module.installedApkPath.isNullOrEmpty()) {
            Log.d(TAG, "Module not found for $moduleId")
            return null
        }

        val moduleVersion = module.moduleVersion.toIntOrNull() ?: 0
        val moduleData = try {
            ChimeraModuleLdr.loadModule(ctx, moduleId, moduleName, moduleVersion)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to load module $moduleId", e)
            null
        } ?: return null

        try {
            val chimeraPrefix = ChimeraConfigManager.getChimeraPrefix()
            val className = getChimeraReceiverClassName().let {
                if (it.startsWith(".")) "$chimeraPrefix$it" else it
            }

            val receiverClass = moduleData.context.classLoader.loadClass(className)
            val instance = receiverClass.getDeclaredConstructor().newInstance()
            val chimeraReceiver = when {
                instance is com.google.android.chimera.BroadcastReceiver -> instance
                instance is InstanceProvider ->
                    instance.getChimeraImpl() as? com.google.android.chimera.BroadcastReceiver
                else -> null
            }

            if (chimeraReceiver != null) {
                val moduleContext = GmsContextWrapper(moduleData.context)
                chimeraReceiver.setProxy(this, moduleContext)
                Log.d(TAG, "Module receiver loaded: $className")
                return chimeraReceiver
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to instantiate module receiver: ${getChimeraReceiverClassName()}", e)
        }

        return null
    }

    // ── ProxyCallbacks (module delegates back to container receiver) ──

    override fun superGoAsync(): PendingResult = goAsync()
    override fun superAbortBroadcast() = abortBroadcast()
    override fun superGetResultCode(): Int = resultCode
    override fun superGetResultData(): String? = resultData
    override fun superGetResultExtras(makeMap: Boolean): Bundle? = getResultExtras(makeMap)
    override fun superGetAbortBroadcast(): Boolean = false
    override fun superSetResultCode(code: Int) { resultCode = code }
    override fun superSetResultData(data: String?) { resultData = data }
    override fun superSetResultExtras(extras: Bundle?) { setResultExtras(extras) }
    override fun superSetResult(code: Int, data: String?, extras: Bundle?) { setResult(code, data, extras) }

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
