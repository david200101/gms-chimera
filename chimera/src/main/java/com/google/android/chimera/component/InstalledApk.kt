package com.google.android.chimera.component

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import com.google.android.chimera.ChimeraModuleApk
import com.google.android.chimera.config.ModuleApkInfo
import dalvik.system.DelegateLastClassLoader
import dalvik.system.PathClassLoader

open class InstalledApk: ChimeraModuleApk {
    private var packageName: String

    constructor(context: Context, moduleType: Int, moduleVersion: Int, packageName: String)
            : super(context, moduleType, moduleVersion, null) {
        this.packageName = packageName
    }

    constructor(context: Context, moduleType: Int, packageName: String):
            this(context, 2, moduleType, packageName)

    override fun getApplicationInfo(): ApplicationInfo {
        return appContext.createPackageContext(packageName, 0).applicationInfo
    }

    override fun createClassLoader(parentClassLoader: ClassLoader): ClassLoader {
        val appInfo = appContext.packageManager.getApplicationInfo(packageName, 0)
        val nativeLibPaths = mutableListOf<String>()
        if (appInfo.nativeLibraryDir != null) {
            nativeLibPaths.add(appInfo.nativeLibraryDir)
        }

        if (appInfo.flags and ApplicationInfo.FLAG_SYSTEM == 0) {
            val abis = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                if (android.os.Process.is64Bit()) Build.SUPPORTED_64_BIT_ABIS.toList()
                else Build.SUPPORTED_32_BIT_ABIS.toList()
            } else {
                listOfNotNull(Build.CPU_ABI, Build.CPU_ABI2.takeIf { it.isNotEmpty() })
            }

            abis.forEach { abi ->
                nativeLibPaths.add("${appInfo.sourceDir}!/lib/$abi")
            }
        }

        val nativePathString = if (nativeLibPaths.isEmpty()) null else nativeLibPaths.joinToString(";")
        val apkPath = appendAdditionalPathsStrict(appInfo.sourceDir)
        val args = appendAdditionalArgsSafe(nativePathString)

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            DelegateLastClassLoader(apkPath, args, parentClassLoader, false)
        } else {
            PathClassLoader(apkPath, args, parentClassLoader)
        }
    }

    override fun getArchiveFilePath(): String? {
        return try {
            this.appContext.getPackageManager().getApplicationInfo(packageName, 0).sourceDir
        } catch (unused_ex: PackageManager.NameNotFoundException) {
            null
        }
    }

    override fun createModuleApkInfoBuilder(): ModuleApkInfo.Builder? {
        val packageInfo = appContext.packageManager.getPackageInfo(packageName, 0)
        return super.createModuleApkInfoBuilder()?.apply {
            lastUpdated(packageInfo.lastUpdateTime)
            versionName(packageInfo.versionName)
            versionCode(packageInfo.versionCode)
            sourceUri(getModuleUri())
        }
    }
}
