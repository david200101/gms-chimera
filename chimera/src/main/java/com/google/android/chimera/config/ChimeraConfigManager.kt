package com.google.android.chimera.config

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.StrictMode
import android.util.Log
import com.google.android.gms.chimera.ModuleInfo
import com.google.android.gms.common.app.AppContext
import org.chimera.common.Constants
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.locks.ReentrantReadWriteLock
import java.util.zip.ZipFile
import kotlin.concurrent.read
import kotlin.concurrent.write
import androidx.core.net.toUri

object ChimeraConfigManager {

    private const val TAG = "ChimeraConfigManager"

    private var configFile: File? = null
    private var currentConfig: ChimeraManifestStore? = null
    private val lock = ReentrantReadWriteLock()

    @JvmStatic
    private fun getChimeraManifest(): ChimeraManifestStore {
        lock.read {
            currentConfig?.let { return it }
        }

        lock.write {
            currentConfig?.let { return it }

            if (!AppContext.isInitialized()) {
                currentConfig = ChimeraManifestStore()
                return currentConfig!!
            }

            val context = AppContext.get()
            val ctx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
                !context.isDeviceProtectedStorage
            ) {
                context.createDeviceProtectedStorageContext()
            } else {
                context
            }

            val file = File(getChimeraDir(ctx), "chimera_manifest.pb")
            configFile = file

            currentConfig = try {
                if (file.exists()) {
                    StrictMode.allowThreadDiskReads().use {
                        file.inputStream().use { ChimeraManifestStore.ADAPTER.decode(it) }
                    }
                } else {
                    ChimeraManifestStore()
                }
            } catch (e: Exception) {
                Log.e(TAG, "读取 ChimeraManifestStore 失败: ${e.message}", e)
                ChimeraManifestStore()
            }

            return currentConfig!!
        }
    }

    fun getFeatureConfigByName(name: String): FeatureDescriptor? = lock.read {
//        currentConfig?.featureConfig?.find { it.featureName == name }
        return@read null
    }

    fun updateConfig(autoSave: Boolean = true, transform: (ChimeraManifestStore) -> ChimeraManifestStore): ChimeraManifestStore =
        lock.write {
            val oldConfig = currentConfig ?: getChimeraManifest()
            return try {
                val newConfig = transform(oldConfig)
                currentConfig = newConfig
                if (autoSave) saveToFile(newConfig)
                newConfig
            } catch (e: Exception) {
                Log.e(TAG, "更新 ChimeraManifestStore 失败: ${e.message}", e)
                oldConfig
            }
        }

    private fun saveToFile(config: ChimeraManifestStore) {
        val file = configFile ?: return
        val tmpFile = File(file.absolutePath + ".tmp")
        try {
            StrictMode.allowThreadDiskWrites().use {
                tmpFile.outputStream().use { ChimeraManifestStore.ADAPTER.encode(it, config) }
            }
            if (!tmpFile.renameTo(file)) {
                throw IOException("无法覆盖原配置文件: ${file.path}")
            }
        } catch (e: Exception) {
            Log.e(TAG, "保存 ChimeraManifestStore 失败: ${e.message}", e)
        } finally {
            tmpFile.delete()
        }
    }

    fun reload(): ChimeraManifestStore = lock.write {
        currentConfig = null
        getChimeraManifest()
    }

    fun clear() = lock.write {
        configFile?.delete()
        currentConfig = ChimeraManifestStore()
    }

    private fun getChimeraDir(context: Context): File {
        val deviceProtectedContext = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && !context.isDeviceProtectedStorage) {
            context.createDeviceProtectedStorageContext()
        } else {
            context
        }
        val oldPolicy = StrictMode.allowThreadDiskWrites()
        try {
            return deviceProtectedContext.getDir("chimera", Context.MODE_PRIVATE).canonicalFile
        } catch (e: IOException) {
            Log.w(TAG, "获取 chimera 目录失败，使用 filesDir: ${e.message}")
            return deviceProtectedContext.filesDir
        } finally {
            StrictMode.setThreadPolicy(oldPolicy)
        }
    }

    private inline fun <T> StrictMode.ThreadPolicy.use(block: () -> T): T {
        val old = StrictMode.allowThreadDiskWrites()
        return try {
            block()
        } finally {
            StrictMode.setThreadPolicy(old)
        }
    }

//    private fun checkValidApk(chimeraManifestPB: ChimeraManifestPB): Boolean {
//        return chimeraManifestPB.chimeraManifests.all { manifest ->
//            !manifest.moduleId.isNullOrEmpty() &&
//                    (manifest.moduleVersion == null || manifest.moduleVersion > 0) &&
//                    !manifest.requiredApis.isNullOrEmpty()
//        }
//    }
//    private fun scanApksRecursive(dir: File): List<File> {
//        if (!dir.exists() || !dir.isDirectory) return emptyList()
//
//        return dir.walk()
//            .filter { it.isFile && it.extension.equals("apk", ignoreCase = true) }
//            .toList()
//    }

    fun findChimeraActivity(activityName: String): ComponentRoute? {
        val targetName = activityName.removePrefix(Constants.GMS_PACKAGE_NAME)
        return getChimeraManifest()
            .collections
            ?.activeRoutes
            ?.find { it.containerName == targetName }
    }

    fun findChimeraBoundService(serviceName: String): ComponentRoute? {
        val targetName = serviceName.removePrefix(Constants.GMS_PACKAGE_NAME)
        return getChimeraManifest()
            .collections
            ?.serviceRoutes
            ?.find { it.containerName == targetName }
    }

    fun findChimeraProvider(providerClassName: String): ComponentRoute? {
        val targetName = providerClassName.removePrefix(Constants.GMS_PACKAGE_NAME)
        return getChimeraManifest()
            .collections
            ?.providerRoutes
            ?.find { it.containerName == targetName }
    }

    fun findChimeraReceiver(receiverClassName: String): ComponentRoute? {
        val targetName = receiverClassName.removePrefix(Constants.GMS_PACKAGE_NAME)
        return getChimeraManifest()
            .collections
            ?.receiverRoutes
            ?.find { it.containerName == targetName }
    }


    private fun findRoute(currentClassName: String): ComponentRoute? {
        val manifest = getChimeraManifest()
        val key = currentClassName.removePrefix(getChimeraPrefix())
        return manifest.collections?.activeRoutes?.find { it.containerName == key }
    }

    fun findComponentByComponentName(currentClassName: String): ComponentRoute? =
        findRoute(currentClassName)

    fun findModuleByComponent(currentClassName: String): ChimeraModule? {
        val route = findRoute(currentClassName) ?: return null
        return getChimeraManifest().chimeraModules.find { it.moduleId == route.moduleId }
    }


    fun findModuleByModuleId(moduleId: String): ChimeraModule? {
        return getChimeraManifest().chimeraModules.find { it.moduleId == moduleId }
    }

    fun findModuleByModuleName(moduleName: String): ChimeraModule? {
        return getChimeraManifest().chimeraModules.find { it.moduleName == moduleName }
    }

    fun featureConfigByKey(key: String?): FeatureDescriptor? {
        if (key == null) {
            return null
        }

        val result = getChimeraManifest().featureDescriptors.find { it.featureName == key }
        if (result == null) {
            Log.d(TAG, "featureConfigByKey($key): NOT FOUND (total features: ${getChimeraManifest().featureDescriptors.size})")
        }
        return result
    }

    fun getChimeraPrefix(): String {
        return getChimeraManifest().collections?.chimeraClassNamePrefix ?: ""
    }

    fun updateModuleDownload(context: Context, moduleInfos: List<ModuleInfo>) {
        updateConfig(autoSave = true) { oldConfig ->
            val newConfig = oldConfig.newBuilder()
            val newCollections = oldConfig.collections?.newBuilder() ?: ChimeraModuleCollections.Builder()
            val newChimeraModules = oldConfig.chimeraModules.map { it.newBuilder().build() }.toMutableList()

            for (moduleInfo in moduleInfos) {
                val manifest: ChimeraModuleManifest = try {
                    val zipPath = moduleInfo.source.toUri().path ?: throw IllegalArgumentException("路径为空")
                    ZipFile(zipPath).use { zip ->
                        val entry = zip.getEntry("assets/ChimeraManifest.pb") ?: return@use null
                        zip.getInputStream(entry).use { input ->
                            val header = ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN)
                            input.read(header.array())
                            val size = header.int

                            val bytes = ByteArray(size)
                            input.read(bytes)

                            val manifest = ChimeraManifest.ADAPTER.decode(bytes)
                            manifest.chimeraModuleManifests.firstOrNull() ?: ChimeraModuleManifest()
                        }
                    } ?: ChimeraModuleManifest()
                } catch (e: Exception) {
                    Log.w(TAG, "读取 Chimera 模块失败: ${moduleInfo.source}: ${e.message}")
                    ChimeraModuleManifest()
                }

                val indices = newChimeraModules.withIndex()
                    .filter { it.value.moduleName == moduleInfo.module_name }
                    .map { it.index }

                if (indices.isNotEmpty()) {
                    Log.w(TAG, "检测到重复模块 moduleName=${moduleInfo.module_name}，将覆盖已有对象，共 ${indices.size} 个重复")
                }

                val resolvedPath = moduleInfo.source.toUri().path ?: ""
                val hasActivityBindings = manifest.activityBindings.isNotEmpty()
                val apiClassName = if (hasActivityBindings)
                    "com.google.android.gms.chimera.container.GmsModuleApi"
                else
                    "com.google.android.gms.chimera.container.DynamiteModuleApi"

                if (indices.isNotEmpty()) {
                    val firstIndex = indices.first()
                    newChimeraModules[firstIndex] = newChimeraModules[firstIndex].newBuilder().apply {
                        installedApkPath = resolvedPath
                        moduleVersion = moduleInfo.module_version
                        if (apiClassName.isNotEmpty()) moduleApiClassname = apiClassName
                    }.build()
                } else {
                    // Resolve moduleId: prefer manifest, fallback to ModuleRegistry lookup
                    val resolvedModuleId = manifest.moduleId.takeIf { !it.isNullOrEmpty() }
                        ?: com.google.android.chimera.config.registry.ModuleRegistry
                            .getModuleInfoByModuleName(moduleInfo.module_name)?.moduleId
                        ?: ""

                    val newModule = ChimeraModule.Builder().apply {
                        moduleId = resolvedModuleId
                        moduleName = moduleInfo.module_name
                        moduleVersion = moduleInfo.module_version
                        installedApkPath = resolvedPath
                        if (apiClassName.isNotEmpty()) moduleApiClassname = apiClassName
                    }.build()
                    newChimeraModules.add(newModule)
                    Log.d(TAG, "Registered module: ${moduleInfo.module_name} (moduleId=$resolvedModuleId, path=$resolvedPath)")
                }

                if (newCollections.chimeraClassNamePrefix.isEmpty()) {
                    newCollections.chimeraClassNamePrefix = manifest.chimeraClassNamePrefix
                }
                newCollections.activeRoutes += manifest.activityBindings.map {
                    ComponentRoute.build {
                        containerName = it.containerName
                        moduleChimeraName = it.moduleChimeraName
                        moduleId = manifest.moduleId
                    }
                }
                // Register service bindings from module manifest
                newCollections.serviceRoutes += manifest.boundServiceBindings.map {
                    ComponentRoute.build {
                        containerName = it.containerName
                        moduleChimeraName = it.moduleChimeraName
                        moduleId = manifest.moduleId
                    }
                }
                // Register provider bindings from module manifest
                newCollections.providerRoutes += manifest.providerBindings.map {
                    ComponentRoute.build {
                        containerName = it.containerName
                        moduleChimeraName = it.moduleChimeraName
                        moduleId = manifest.moduleId
                    }
                }
                manifest.featureDescriptors.forEach { desc ->
                    val exists = newConfig.featureDescriptors.find { it.featureName == desc.featureName }
                    var newDesc = FeatureDescriptor.build {
                        featureName = desc.featureName
                        featureVersion = desc.featureVersion
                    }
                    if (exists != null) {
                        newDesc = exists.newBuilder().apply {
                            featureVersion = desc.featureVersion
                        }.build()
                    }
                    newConfig.featureDescriptors += newDesc
                }


                newConfig.chimeraModules = newChimeraModules
            }

            newConfig.collections(newCollections.build())
//            Log.i(TAG, "downloaded: ${android.util.Base64.encodeToString(newConfig.build().encode(), 0)}")
            newConfig.build()
        }
    }



}
