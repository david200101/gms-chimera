package com.google.android.gms.chimera.container

import android.content.Context
import android.util.Log
import androidx.annotation.Keep
import com.google.android.chimera.ChimeraModuleApk
import com.google.android.chimera.container.ModuleApi
import com.google.android.chimera.trace.LemonTracer
import com.google.android.gms.common.app.BaseApplicationContext
import com.google.android.gms.common.app.GCoreApplicationContext
import kotlin.math.log

@Keep
class GmsModuleApi: ModuleApi() {
    private val TAG = "GmsModuleApi"
    override fun onApkLoaded(context: Context) {
        LemonTracer.trace(TAG, "onApkLoaded") {
            invokeStaticMethod(
                context.classLoader.loadClass("com.google.android.gms.chimera.GmsModuleInitializer")
                    .getMethod("initializeModuleV0",
                        Context::class.java,
                        BaseApplicationContext::class.java),
                arrayOf(context, GCoreApplicationContext.instance))
        }
    }

    override fun onBeforeApkLoad(context: Context, moduleApk: ChimeraModuleApk) {
        LemonTracer.trace(TAG, "onBeforeApkLoad") {}
    }

    override fun onModuleLoaded(moduleName: String, providerClass: String?, context: Context) {
        LemonTracer.trace(TAG, "onModuleLoaded ${context.applicationContext.classLoader}") {
            val targetClassName = if (providerClass == null) {
                val moduleKey: String = if (moduleName.startsWith("com.google.android.gms.")) {
                    moduleName.removePrefix("com.google.android.gms.")
                } else {
                    moduleName.ifEmpty { "container" }
                }

                "com.google.android.gms.chimera.modules.${moduleKey.replace("__", ".").replace('_', '.')}.AppContextProvider"
            } else {
                providerClass
            }

            try {
                val clazz = context.classLoader.loadClass(targetClassName)
                val method = clazz.getDeclaredMethod("setApplicationContextV0", Context::class.java)
                method.isAccessible = true
                invokeStaticMethod(method, arrayOf(context))
                Log.d(TAG, "Module context set for $targetClassName")
            } catch (e: NoSuchMethodException) {
                // Some modules don't have setApplicationContextV0 — that's OK
                Log.d(TAG, "No setApplicationContextV0 in $targetClassName, skipping")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to set module context for $moduleName: $targetClassName", e)
                throw e
            }
        }
    }
}