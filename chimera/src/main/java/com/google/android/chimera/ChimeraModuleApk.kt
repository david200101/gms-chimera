package com.google.android.chimera

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.res.Resources
import android.net.Uri
import android.text.TextUtils
import android.util.Log
import com.google.android.chimera.component.ChimeraFileApk
import com.google.android.chimera.component.ChimeraSplitApk
import com.google.android.chimera.component.ContainerApk
import com.google.android.chimera.component.InstalledApk
import com.google.android.chimera.config.ModuleApkInfo
import com.google.android.chimera.config.registry.ApkRegistry
import com.google.android.chimera.config.registry.ApkType
import java.io.File

abstract class ChimeraModuleApk(
    val context: Context,
    val apkType: Int,
    val moduleType: Int,
    val moduleConfig: ModuleInfoParser?
) {
    protected var appContext: Context = context.applicationContext
    protected var strictAdditionalArgs: List<String>? = null
    protected var safeAdditionalArgs: List<String>? = null

    abstract fun getApplicationInfo(): ApplicationInfo

    abstract fun createClassLoader(parentClassLoader: ClassLoader): ClassLoader

    abstract fun getArchiveFilePath(): String?

    open fun createModuleApkInfoBuilder(): ModuleApkInfo.Builder? {
        val builder =  ModuleApkInfo.Builder()
            .apkType(apkType)
            .moduleType(moduleType)

        moduleConfig?.let { config ->
            builder.moduleName(config.getModuleName())
            builder.moduleVersion(config.getModuleVersion())
        }
        return builder
    }

    open fun getResources(): Resources {
        try {
            val resources = appContext.packageManager.getResourcesForApplication(getApplicationInfo())
            if (resources.assets == null) {
                throw IllegalArgumentException("Resources is null")
            }
            return resources
        } catch (e: Exception) {
            throw IllegalArgumentException("Error in getResources()", e)
        }
    }

    protected fun appendAdditionalPathsStrict(arg: String): String {
        val strictAdditionalArgs = strictAdditionalArgs
        return if (strictAdditionalArgs.isNullOrEmpty())
            arg
        else
            arg + ";" + TextUtils.join(";", strictAdditionalArgs)
    }

    protected fun appendAdditionalArgsSafe(arg: String?): String? {
        val args = safeAdditionalArgs?.takeIf { it.isNotEmpty() }?.joinToString(" ")
        return when {
            args == null -> arg
            arg == null -> args
            else -> "$args;$arg"
        }
    }

    fun getModuleUri(): String? {
        return getArchiveFilePath()?.let { Uri.fromFile(File(it)).toString() }
    }

    companion object {
        private const val TAG = "ChimeraModuleApk"

        @JvmStatic
        fun createModuleApk(context: Context, apkInfo: ApkRegistry.ApkInfo): ChimeraModuleApk? {
            if (apkInfo.apkType !in ApkType.entries) {
                Log.d(TAG, "ModuleApk has invalid APK type (${apkInfo.apkType})")
                return null
            }
            if (apkInfo.sourceType !in com.google.android.chimera.config.registry.SourceType.entries) {
                Log.d(TAG, "ModuleApk has invalid source type (${apkInfo.sourceType})")
                return null
            }

            val installedApkPath = apkInfo.apkPath
            if (installedApkPath == null) {
                Log.d(TAG, "Unable to create ModuleApk from invalid descriptor (path null)")
                return null
            }

            var parser: ModuleInfoParser? = null
            var isValidModule = false
            if (apkInfo.moduleName.isNotEmpty() && apkInfo.moduleVersion.isNotEmpty()) {
                isValidModule = true
                parser = ModuleInfoParser(apkInfo.moduleName, apkInfo.moduleVersion)
            } else if (apkInfo.moduleName.isEmpty() && apkInfo.moduleVersion.isEmpty()) {
                isValidModule = true
            }

            if (!isValidModule) {
                Log.d(TAG, "Invalid module.yaml info for apk: ${apkInfo.moduleName}")
                return null
            }

            when (apkInfo.apkType) {
                ApkType.CONTAINER -> {
                    if ("com.google.android.gms" != apkInfo.packageName) {
                        Log.w(TAG, "Unable to create ModuleApk from invalid descriptor (CONTAINER has incorrect package name)")
                        return null
                    }
                    return ContainerApk(context)
                }
                ApkType.INSTALLED -> {
                    return InstalledApk(context, apkInfo.moduleType, installedApkPath)
                }
                ApkType.FILE -> {
                    if (apkInfo.sourceUri == null) {
                        Log.d(TAG, "ModuleLibApkWithModuleInfo: $installedApkPath")
                        return null
                    }

                    Log.d(TAG, "Creating ChimeraFileApk with parameters: " +
                            "context=$context, " +
                            "applicationContext=${context.applicationContext}, " +
                            "moduleType=${apkInfo.moduleType}, " +
                            "apkPath=${apkInfo.apkPath}, " +
                            "sourceTypeOrdinal=${apkInfo.sourceType.ordinal}, " +
                            "sourceUri=${apkInfo.sourceUri}, " +
                            "parser=$parser")
                    return ChimeraFileApk(context, apkInfo.moduleType, apkInfo.apkPath, apkInfo.sourceType.ordinal, apkInfo.sourceUri, parser)
                }
                ApkType.SPLIT -> {
                    if (apkInfo.sourceUri == null) {
                        Log.d(TAG, "Missing source URI for split APK at ${apkInfo.moduleName}")
                        return null
                    }

                    val splitSourceUri = ChimeraSplitApk.parseSplitSourceUri(apkInfo.sourceUri)
                    return if (splitSourceUri == null) {
                        null
                    } else {
                        ChimeraSplitApk(
                            context,
                            apkInfo.moduleType,
                            splitSourceUri,
                            parser,
                            0
                        )
                    }
                }
                else -> {
                    Log.d(TAG, "Module APK type not supported")
                    return null
                }
            }
        }
    }

}
