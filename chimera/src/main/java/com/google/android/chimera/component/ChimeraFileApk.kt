package com.google.android.chimera.component

import android.content.Context
import android.os.Build
import android.util.Log
import com.google.android.chimera.BaseFileModuleApk
import com.google.android.chimera.ModuleInfoParser
import com.google.android.chimera.config.ModuleApkInfo
import dalvik.system.DelegateLastClassLoader
import dalvik.system.PathClassLoader
import java.io.File
import java.io.IOException
import java.io.InvalidObjectException

class ChimeraFileApk(
    context: Context,
    moduleType: Int,
    private val archiveFilePath: String,
    private val sourceType: Int,
    private val sourceUri: String?,
    moduleConfig: ModuleInfoParser?
): BaseFileModuleApk(context, 3, moduleType, moduleConfig) {

    var apkPath: String? = null
    var className: String? = null

    companion object {
        @JvmStatic
        fun buildNativeLibPaths(apkPath: String): List<String> {
            val abis: List<String> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                if (android.os.Process.is64Bit()) {
                    Build.SUPPORTED_64_BIT_ABIS.toList()
                } else {
                    Build.SUPPORTED_32_BIT_ABIS.toList()
                }
            } else {
                listOfNotNull(Build.CPU_ABI, Build.CPU_ABI2.takeIf { it.isNotEmpty() })
            }

            val nativeDir = File(File(apkPath).parentFile, "n")

            return abis.map { abi ->
                if (nativeDir.exists()) "$nativeDir/$abi" else "$apkPath!/lib/$abi"
            }
        }
    }

    fun getFullApkPath(): String? {
        val abis = buildNativeLibPaths(archiveFilePath)
        return if (abis.isNotEmpty()) {
            abis.joinToString(";")
        } else {
            null
        }
    }

    override fun createClassLoader(parentClassLoader: ClassLoader): ClassLoader {
        val args = appendAdditionalArgsSafe(this.apkPath ?: getFullApkPath())
        var canonicalPath = ""
        try {
            canonicalPath = File(archiveFilePath).canonicalPath
        } catch (e: IOException) {
            Log.w("ChimeraFileApk", "Unable to determine canonical path for apk \'$canonicalPath\'")
        }

        val newClassLoader =  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            DelegateLastClassLoader(appendAdditionalPathsStrict(canonicalPath), args, parentClassLoader, false)
        } else {
            PathClassLoader(appendAdditionalPathsStrict(canonicalPath), args, parentClassLoader)
        }

        if (className != null) {
            try {
                newClassLoader.loadClass(className)
                return newClassLoader
            } catch (e: ClassNotFoundException) {
                Log.w("ChimeraFileApk", "Failed to validate PathClassLoader for $archiveFilePath :$e")
                throw InvalidObjectException("Can\'t load code for ${File(archiveFilePath).name}")
            }
        }
        return newClassLoader
    }

    override fun getArchiveFilePath(): String {
        return archiveFilePath
    }

    override fun createModuleApkInfoBuilder(): ModuleApkInfo.Builder? {
        return super.createModuleApkInfoBuilder()?.apply {
            sourceType(sourceType)
            sourceUri(sourceUri)
            sourcePath(archiveFilePath)

            val isSystemOrProduct = archiveFilePath.startsWith("/system/") || archiveFilePath.startsWith("/product/")
            if (isSystemOrProduct) {
                fingerPrint(Build.FINGERPRINT)
            }
        }
    }
}
