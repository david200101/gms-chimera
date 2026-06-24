package com.google.android.gms.chimera.container

import android.content.Context
import android.util.Log
import androidx.annotation.Keep
import com.google.android.chimera.ChimeraModuleApk
import com.google.android.chimera.component.ChimeraFileApk
import com.google.android.chimera.container.ModuleApi
import com.google.android.chimera.trace.LemonTracer
import java.lang.reflect.Method

@Keep
class DynamiteModuleApi: ModuleApi() {
    private val TAG = "DynamiteModuleApi"
    companion object {
        private var isPackageSide = false

        @Keep
        @JvmStatic
        fun setPackageSide(isPackageSide: Boolean) {
            DynamiteModuleApi.isPackageSide = isPackageSide
        }
    }

    override fun onApkLoaded(context: Context) {
        return LemonTracer.trace(TAG, "onApkLoaded ${context.classLoader}") {
            val classLoader = context.classLoader
            var methodV2: Method? = null
            var methodV1: Method? = null

            try {
                val clazz = classLoader.loadClass("com.google.android.gms.chimera.DynamiteModuleInitializer")

                try {
                    methodV2 = clazz.getDeclaredMethod("initializeModuleV2", Context::class.java, Boolean::class.javaPrimitiveType)
                } catch (_: NoSuchMethodException) {
                    try {
                        methodV1 = clazz.getDeclaredMethod("initializeModuleV1", Context::class.java)
                    } catch (_: NoSuchMethodException) {
                    }
                }

            } catch (e: Exception) {
                Log.w(TAG, "Failed to set dynamite application context: ${e}")
                return@trace
            }

            if (methodV2 != null) {
                invokeStaticMethod(methodV2, arrayOf(context, isPackageSide))
                return@trace
            }

            if (methodV1 != null) {
                invokeStaticMethod(methodV1, arrayOf(context))
            }
        }
    }

    override fun onBeforeApkLoad(context: Context, moduleApk: ChimeraModuleApk) {
        LemonTracer.trace(TAG, "onBeforeApkLoad") {
            if (moduleApk is ChimeraFileApk) {
                moduleApk.className = "com.google.android.gms.chimera.DynamiteModuleInitializer"
                moduleApk.apkPath = moduleApk.getFullApkPath()
            }
        }
    }
}
