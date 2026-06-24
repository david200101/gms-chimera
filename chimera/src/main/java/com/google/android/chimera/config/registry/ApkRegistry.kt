package com.google.android.chimera.config.registry

import android.content.Context
import android.os.Build
import com.google.android.gms.common.app.AppContext
import java.io.File

object ApkRegistry {
    @Volatile
    private var moduleBasePath: String? = null

    fun init(moduleDir: File) {
        moduleBasePath = moduleDir.absolutePath
    }

    fun resolveBasePath(): String {
        moduleBasePath?.let { return it }
        if (AppContext.isInitialized()) {
            val ctx = AppContext.get()
            val dps = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && !ctx.isDeviceProtectedStorage) {
                ctx.createDeviceProtectedStorageContext()
            } else {
                ctx
            }
            val dir = File(dps.getDir("chimera", Context.MODE_PRIVATE), "m")
            moduleBasePath = dir.absolutePath
            return dir.absolutePath
        }
        return ""
    }

    class ApkInfo(
        val apkType: ApkType,
        val apkPath: String,
        val moduleApiClassName: String,
        val packageName: String,
        val versionName: String,
        val versionCode: String,
        val sourceType: SourceType,
        val dependCount: Int,
        val dependModuleNames: Array<String>,
        val required: Int,
        val moduleType: Int,
        val sourceUri: String,
        val moduleName: String,
        val moduleVersion: String,
    )

    fun createDynamicApkInfo(
        apkPath: String,
        moduleName: String,
        moduleVersion: String,
        moduleApiClassName: String = "com.google.android.gms.chimera.container.DynamiteModuleApi",
        sourceUri: String = ""
    ): ApkInfo {
        return ApkInfo(
            ApkType.FILE, apkPath, moduleApiClassName,
            "com.google.android.gms", "", "0",
            SourceType.DOWNLOAD, 1, arrayOf("ROOT"),
            0, 0, sourceUri, moduleName, moduleVersion
        )
    }
}
