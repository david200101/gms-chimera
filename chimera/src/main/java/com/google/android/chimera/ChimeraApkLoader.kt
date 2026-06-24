package com.google.android.chimera

import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Resources
import android.util.Log
import com.google.android.chimera.component.ContainerApk
import com.google.android.chimera.config.InvalidConfigException
import com.google.android.chimera.config.registry.ApkRegistry
import com.google.android.chimera.config.registry.ApkType
import com.google.android.chimera.container.ModuleApi
import java.lang.ref.WeakReference


object ChimeraApkLoader {
    private const val TAG = "ChimeraApkLoader"
    private val moduleApiCache = HashMap<String, ModuleApi>()
    val moduleContextCache = HashMap<ApkInfoKey, WeakReference<ModuleContextRef>>()
    val lookupModuleCache = HashMap<ApkInfoKey, ModuleContextRef>()

    fun getModuleApi(name: String): ModuleApi? {
        synchronized(moduleApiCache) {
            var moduleApi = moduleApiCache[name]

            if (moduleApi == null) {
                try {
                    moduleApi = Class.forName(name).asSubclass(ModuleApi::class.java).getConstructor().newInstance()
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to instantiate chimera ModuleApi class : $name", e)
                }

                if (moduleApi != null) {
                    moduleApiCache[name] = moduleApi
                }
            }
            return moduleApi
        }
    }

    fun loadModule(context: Context, apkInfo: ApkRegistry.ApkInfo): ModuleContextRef {
        val cached = moduleContextCache[ApkInfoKey(apkInfo)]?.get()
        if (cached != null) return cached

        val dependencyLength = apkInfo.dependCount
        val isDependLoop = dependencyLength == 1 && apkInfo.moduleName == apkInfo.dependModuleNames[0]
        var moduleContextRef: ModuleContextRef? = null
        if (dependencyLength != 0 && !isDependLoop) {
            val apiClassName = apkInfo.moduleApiClassName
            val moduleApi = getModuleApi(apiClassName)
            require(moduleApi != null) { "failed to get module api: $apiClassName" }

            val parentClassLoader: ClassLoader = context.applicationContext.classLoader
            for (i in dependencyLength - 1 downTo 0) {
                Log.d(TAG, "dependencyApkIndex: ${apkInfo.dependModuleNames[i]}")
            }

            val moduleApk = ChimeraModuleApk.createModuleApk(context, apkInfo)
            require(moduleApk != null) { "failed to create ModuleApk" }

            Log.d(TAG, "skip APK signature verification")

            try {
                moduleApi.onBeforeApkLoad(context, moduleApk)
            } catch (e: Exception) {
                Log.w(TAG, "Setup failed for module ${apkInfo.apkPath}", e)
                throw Exception("onBeforeApkLoad failed.", e)
            }

            val newModuleClassLoader: ClassLoader?
            try {
                newModuleClassLoader = moduleApk.createClassLoader(parentClassLoader)
            } catch (e: PackageManager.NameNotFoundException) {
                Log.w(TAG, "Config is out of date: $moduleApk has been removed")
                throw InvalidConfigException("can\'t load code from  $moduleApk", e)
            } catch (e: RuntimeException) {
                Log.e(TAG, "Failed to load code for module  $moduleApk", e)
                throw RuntimeException("TODO something...", e)
            }
            Log.d(TAG, "loadModule: " + context.packageName)
            val newModuleContext = ModuleContext.createApkApplicationContext(
                context.applicationContext,
                moduleApk,
                getModuleResources(moduleApk),
                newModuleClassLoader,
                emptyMap()
            )

            try {
                moduleApi.onApkLoaded(newModuleContext)
            } catch (e: Exception) {
                Log.w(TAG, "Initialization failed for module apk ${apkInfo.apkPath}", e)
                throw Exception("onApkLoaded failed.", e)
            }

            moduleContextRef = ModuleContextRef(
                apkInfo.moduleName,
                apkInfo.moduleApiClassName,
                moduleApk,
                newModuleContext,
                newModuleClassLoader
            )
        } else {
            require(apkInfo.apkType == ApkType.CONTAINER) {
                "Unexpected apkType for ${apkInfo.packageName}: expected CONTAINER but got ${apkInfo.apkType}"
            }
            val containerApk = ContainerApk(context)
            val moduleAppContext = ModuleContext.createApkApplicationContext(
                context,
                containerApk,
                null,
                context.applicationContext.classLoader,
                emptyMap()
            )

            moduleContextRef = ModuleContextRef(
                apkInfo.moduleName,
                apkInfo.moduleApiClassName,
                containerApk,
                moduleAppContext,
                context.classLoader
            )
        }

        moduleContextCache[ApkInfoKey(apkInfo)] = WeakReference(moduleContextRef)
        cleanupCache()
        return moduleContextRef
    }

    private fun cleanupCache() {
        val newLookupCache = mutableMapOf<ApkInfoKey, ModuleContextRef>()
        val iterator = moduleContextCache.entries.iterator()

        while (iterator.hasNext()) {
            val entry = iterator.next()
            val value = entry.value.get()
            if (value == null) {
                Log.d(TAG, "${entry.key.apkInfo.packageName} successfully unloaded!")
                iterator.remove()
            } else {
                newLookupCache[entry.key] = value
            }
        }

        lookupModuleCache.clear()
        lookupModuleCache.putAll(newLookupCache)
    }


    fun getModuleResources(chimeraModuleApk: ChimeraModuleApk): Resources? {
        if (chimeraModuleApk is ContainerApk) {
            return null
        }

        try {
            return chimeraModuleApk.getResources()
        } catch (e: PackageManager.NameNotFoundException) {
            Log.w(TAG, "Config is out of date: $chimeraModuleApk has been removed")
            throw InvalidConfigException("can\'t load resources from $chimeraModuleApk", e)
        } catch (e: RuntimeException) {
            Log.e(TAG, "Failed to load resources for module $chimeraModuleApk", e)
            throw e
        }
    }
}