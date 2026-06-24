package com.google.android.chimera

import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.util.Log
import com.google.android.chimera.config.ChimeraConfigManager
import com.google.android.chimera.config.InvalidConfigException
import com.google.android.chimera.config.registry.ApkRegistry
import com.google.android.chimera.config.registry.ModuleRegistry
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipFile
import com.google.android.chimera.trace.LemonTracer

object ChimeraModuleLdr {
    val syncObjectLock = Any()
    val loaderLock = Any()
    val loaderModuleContext = HashMap<String, ModuleContextRef>()

    private const val TAG = "ChimeraModuleLdr"

    fun createModuleContext(
        context: Context,
        moduleId: String,
        moduleName: String?,
        moduleVersion: Int,
        moduleContextRef: ModuleContextRef
    ): ModuleContextData {
        val moduleContext = moduleContextRef.moduleContext
        val resources = ChimeraApkLoader.getModuleResources(moduleContext.getModuleApk())
        if (moduleName.isNullOrEmpty()) {
            return ModuleContextData(
                ModuleContext(context, moduleContext, moduleId, moduleVersion, null, resources),
                moduleContextRef
            )
        }

        return ModuleContextData(ModuleContext(context, moduleContext, moduleId, moduleVersion, moduleName, resources), moduleContextRef)
    }

    fun getOrCreateModuleContext(
        context: Context,
        moduleId: String,
        moduleVersion: Int,
        apkInfo: ApkRegistry.ApkInfo,
        implClassName: String?
    ): ModuleContextRef {
        Log.d(TAG, "getOrCreateModuleContext")

        val apkModuleContextRef: ModuleContextRef = run {
            var ref: ModuleContextRef? = null
            while (ref == null) {
                synchronized(loaderLock) {
                    ChimeraApkLoader.loadModule(context, apkInfo)
                    ref = ChimeraApkLoader.lookupModuleCache[ApkInfoKey(apkInfo)]
                }
            }
            ref!!
        }

        val isFirstInit: Boolean
        val existModuleContextRef = loaderModuleContext[moduleId]
        if (existModuleContextRef != null) {
            Log.d(TAG, "getOrCreateModuleContext: module context exist for $moduleId")
            return existModuleContextRef
        }

        val apkPath = apkInfo.apkPath
        val existingByApk = loaderModuleContext.values.find {
            it.chimeraModuleApk?.getArchiveFilePath() == apkPath
        }
        if (existingByApk != null) {
            Log.d(TAG, "getOrCreateModuleContext: reusing ClassLoader for $moduleId (same APK as ${existingByApk.moduleName})")
            loaderModuleContext[moduleId] = existingByApk
            return existingByApk
        }

        val moduleContextRef = if (existModuleContextRef == null) {
            val newRef = ModuleContextRef(
                apkModuleContextRef.moduleName,
                apkModuleContextRef.moduleApiClassname,
                apkModuleContextRef.chimeraModuleApk,
                ModuleContext.createModuleApplicationContext(
                    apkModuleContextRef.moduleContext,
                    moduleId,
                    moduleVersion,
                    null
                ),
                apkModuleContextRef.classLoader
            )
            Log.d(TAG, "getOrCreateModuleContext: create new module context ${newRef.moduleContext}")
            loaderModuleContext[moduleId] = newRef

            isFirstInit = moduleId.isNotEmpty()
            newRef
        } else {
            isFirstInit = false
            existModuleContextRef
        }

        val moduleApi = ChimeraApkLoader.getModuleApi(moduleContextRef.moduleApiClassname)
        if (moduleApi == null) {
            Log.w(TAG, "Failed to capture application context. ModuleApi not found for: ${moduleContextRef.moduleName}")
            return moduleContextRef
        }

        if (isFirstInit) {
            try {
                try {
                    moduleApi.onModuleLoaded(moduleId, implClassName, moduleContextRef.moduleContext)
                } catch (e: Exception) {
                    throw IllegalStateException("Failed to set module context for $moduleId", e)
                }
            } catch (e: PackageManager.NameNotFoundException) {
                Log.d(TAG, "Config is out of date: ${moduleContextRef.chimeraModuleApk} has been modified")
                throw InvalidConfigException("Module APK has been modified: ${moduleContextRef.chimeraModuleApk}")
            }
        }

        return moduleContextRef
    }

    fun loadModule(context: Context, moduleId: String, moduleName: String?, moduleVersion: Int): ModuleContextData? {
        return LemonTracer.trace("ChimeraModuleLdr", "loadModule $moduleId") {
            val moduleEntry = ModuleRegistry.getModuleInfoByModuleId(moduleId)
            val targetModuleName = moduleEntry?.moduleName ?: moduleName
            if (targetModuleName == null) {
                Log.w(TAG, "Module not found in registry: $moduleId")
                return@trace null
            }

            var apkInfo = resolveApkInfo(moduleId, targetModuleName)
            if (apkInfo == null) {
                apkInfo = resolveApkInfoViaContentProvider(context, moduleId, targetModuleName)
            }
            if (apkInfo == null) {
                Log.w(TAG, "APK not found for module: $targetModuleName")
                return@trace null
            }

            val implClassName = moduleEntry?.implClassName
            val ref = getOrCreateModuleContext(context, moduleId, moduleVersion, apkInfo, implClassName)
            return@trace createModuleContext(context, moduleId, moduleName, moduleVersion, ref)
        }
    }

    private fun resolveApkInfo(moduleId: String, moduleName: String): ApkRegistry.ApkInfo? {

        val chimeraModule = ChimeraConfigManager.findModuleByModuleId(moduleId)
            ?: ChimeraConfigManager.findModuleByModuleName(moduleName)

        if (chimeraModule != null && !chimeraModule.installedApkPath.isNullOrEmpty()) {
            val protoPath = chimeraModule.installedApkPath
            if (File(protoPath).exists()) {
                Log.d(TAG, "Resolved APK for $moduleName: $protoPath")
                val apiClass = chimeraModule.moduleApiClassname.takeIf { !it.isNullOrEmpty() }
                    ?: "com.google.android.gms.chimera.container.DynamiteModuleApi"
                return ApkRegistry.createDynamicApkInfo(protoPath, moduleName, chimeraModule.moduleVersion ?: "", apiClass)
            }
        }

        val apkFile = findModuleApkOnDisk(moduleName)
        if (apkFile != null) {
            Log.d(TAG, "Resolved APK for $moduleName via disk scan: ${apkFile.absolutePath}")
            return ApkRegistry.createDynamicApkInfo(
                apkFile.absolutePath, moduleName, "",
                "com.google.android.gms.chimera.container.DynamiteModuleApi"
            )
        }

        Log.d(TAG, "Module APK not available locally: $moduleName")
        return null
    }

    private fun findModuleApkOnDisk(moduleName: String): File? {
        val apkPrefix = "dl-${moduleName}_"

        val basePath = ApkRegistry.resolveBasePath()
        if (basePath.isNotEmpty()) {
            val result = scanDirForApk(File(basePath), apkPrefix)
            if (result != null) return result
        }

        try {

            val deDir = File("/data/user_de/0/com.google.android.gms/app_chimera/m")
            if (deDir.exists() && deDir.canRead()) {
                val result = scanDirForApk(deDir, apkPrefix)
                if (result != null) return result
            }

            val ceDir = File("/data/data/com.google.android.gms/app_chimera/m")
            if (ceDir.exists() && ceDir.canRead()) {
                val result = scanDirForApk(ceDir, apkPrefix)
                if (result != null) return result
            }
        } catch (e: Exception) {
            Log.d(TAG, "Could not access GMS chimera dir: ${e.message}")
        }

        try {
            val app = com.google.android.gms.common.app.AppContext.get()
            val gmsContext = app?.createPackageContext("com.google.android.gms", 0)
            if (gmsContext != null) {
                val dps = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N) {
                    gmsContext.createDeviceProtectedStorageContext()
                } else {
                    gmsContext
                }
                val chimeraDir = dps.getDir("chimera", android.content.Context.MODE_PRIVATE)
                val moduleDir = File(chimeraDir, "m")
                val result = scanDirForApk(moduleDir, apkPrefix)
                if (result != null) return result
            }
        } catch (e: Exception) {
            Log.d(TAG, "Could not access GMS chimera dir from client process: ${e.message}")
        }

        return null
    }

    private fun resolveApkInfoViaContentProvider(context: Context, moduleId: String, moduleName: String): ApkRegistry.ApkInfo? {
        try {

            val moduleEntry = ModuleRegistry.getModuleInfoByModuleId(moduleId)
            val moduleVersion = moduleEntry?.moduleVersion?.toString() ?: "1"

            val appContext = context.applicationContext ?: context
            val cacheDir = File(appContext.cacheDir, "chimera_modules")
            val cachedApk = File(cacheDir, "${moduleName}.apk")
            if (cachedApk.exists() && cachedApk.length() > 0) {

                if (isValidApk(cachedApk)) {
                    Log.d(TAG, "Using cached APK for $moduleName: ${cachedApk.absolutePath}")
                    return ApkRegistry.createDynamicApkInfo(
                        cachedApk.absolutePath, moduleName, moduleVersion,
                        "com.google.android.gms.chimera.container.DynamiteModuleApi"
                    )
                } else {
                    Log.w(TAG, "Cached APK is invalid, deleting: ${cachedApk.absolutePath}")
                    cachedApk.delete()
                }
            }

            val uri = Uri.parse("content://com.google.android.gms.chimera/module_apk/$moduleId")
            val resolver = appContext.contentResolver ?: return null
            val pfd = try {
                resolver.openFileDescriptor(uri, "r")
            } catch (e: Exception) {
                Log.d(TAG, "ContentProvider openFile failed for $moduleId: ${e.message}")
                return null
            } ?: return null

            cacheDir.mkdirs()
            val tmpFile = File(cacheDir, "${moduleName}.apk.tmp")
            try {
                FileInputStream(pfd.fileDescriptor).use { input ->
                    FileOutputStream(tmpFile).use { output ->
                        input.copyTo(output)
                    }
                }
                pfd.close()

                if (!isValidApk(tmpFile)) {
                    Log.w(TAG, "ContentProvider served invalid APK for $moduleName (${tmpFile.length()} bytes)")
                    tmpFile.delete()
                    return null
                }

                if (!tmpFile.renameTo(cachedApk)) {
                    tmpFile.delete()
                    Log.w(TAG, "Failed to rename cached APK for $moduleName")
                    return null
                }

                Log.d(TAG, "Cached APK for $moduleName: ${cachedApk.absolutePath} (${cachedApk.length()} bytes)")
                return ApkRegistry.createDynamicApkInfo(
                    cachedApk.absolutePath, moduleName, moduleVersion,
                    "com.google.android.gms.chimera.container.DynamiteModuleApi"
                )
            } catch (e: Exception) {
                Log.w(TAG, "Failed to cache APK via ContentProvider for $moduleName", e)
                tmpFile.delete()
                pfd.close()
                return null
            }
        } catch (e: Exception) {
            Log.d(TAG, "ContentProvider-based APK resolution failed for $moduleId: ${e.message}")
            return null
        }
    }

    private fun scanDirForApk(moduleDir: File, apkPrefix: String): File? {
        if (!moduleDir.exists()) return null
        try {
            moduleDir.listFiles()?.forEach { subdir ->
                if (!subdir.isDirectory) return@forEach
                subdir.listFiles()?.forEach { file ->
                    if (file.name.startsWith(apkPrefix) && file.name.endsWith(".apk") && file.canRead()) {
                        return file
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error scanning dir ${moduleDir.path}", e)
        }
        return null
    }

    private fun isValidApk(file: File): Boolean {
        return try {
            ZipFile(file).use { zip ->
                zip.getEntry("AndroidManifest.xml") != null || zip.getEntry("classes.dex") != null
            }
        } catch (e: Exception) {
            false
        }
    }
}
