package org.chimera.mlkit.host

import android.content.Context
import android.util.Log
import com.google.android.chimera.config.ChimeraConfigManager
import com.google.android.chimera.config.ChimeraModuleBootstrap
import com.google.android.chimera.config.registry.DynamicModuleRegistry
import com.google.android.gms.chimera.ModuleInfo
import java.io.File
import java.io.InputStream
import java.util.zip.ZipFile

object ModuleInstaller {

    private const val TAG = "ModuleInstaller"
    private const val ROUTE = "app_chimera"

    data class Result(val installed: List<String>, val missing: List<String>) {
        val success get() = installed.isNotEmpty() && missing.isEmpty()
    }

    data class ResolvedApk(val moduleName: String, val version: String, val file: File)

    data class FeatureExport(
        val feature: String,
        val moduleId: String,
        val moduleName: String,
        val apks: List<ResolvedApk>
    )

    fun installForFeatures(
        context: Context,
        features: List<String>,
        onProgress: (String) -> Unit,
        onPercent: (Int) -> Unit = {}
    ): Result {
        val entries = features
            .flatMap { DynamicModuleRegistry.getRawModulesForFeature(it) }
            .distinct()
        if (entries.isEmpty()) {
            onProgress("No modules found for features: $features")
            return Result(emptyList(), features)
        }

        val requiredNames = features
            .mapNotNull { DynamicModuleRegistry.getByFeature(it)?.moduleName }
            .toSet()
        onProgress("Modules to install: $entries (required: $requiredNames)")

        val fetched = fetchEntries(context, entries, onProgress, onPercent)
        val installed = fetched.mapIndexed { idx, r ->
            ModuleInfo(
                source = "file://${r.file.absolutePath}",
                module_name = r.moduleName,
                module_version = r.version,
                filename = r.file.name,
                priority = idx
            )
        }

        if (installed.isNotEmpty()) {
            onProgress("Registering ${installed.size} module(s) …")
            ChimeraConfigManager.updateModuleDownload(context, installed)
            ChimeraModuleBootstrap.registerFeaturesForModules(installed.map { it.module_name })

        }
        val installedNames = installed.map { it.module_name }.toSet()

        val requestedNames = entries.map { splitEntry(it).first }.toSet()
        val missing = (requiredNames + requestedNames).filter { it !in installedNames }
        return Result(installed.map { it.module_name }, missing)
    }

    fun resolveForExport(
        context: Context,
        features: List<String>,
        onProgress: (String) -> Unit,
        onPercent: (Int) -> Unit = {}
    ): List<FeatureExport> {
        val perFeatureEntries = features.associateWith { DynamicModuleRegistry.getRawModulesForFeature(it) }
        val union = perFeatureEntries.values.flatten().distinct()
        val fetched = fetchEntries(context, union, onProgress, onPercent)
        val byEntry = fetched.associateBy { "${it.moduleName}:${it.version}" }
        return features.map { feature ->
            val module = DynamicModuleRegistry.getByFeature(feature)
            val apks = perFeatureEntries[feature].orEmpty().mapNotNull { byEntry[it] }
            FeatureExport(feature, module?.moduleId ?: "", module?.moduleName ?: "", apks)
        }
    }

    fun isFeatureDownloaded(context: Context, feature: String): Boolean {
        val entries = DynamicModuleRegistry.getRawModulesForFeature(feature)
        if (entries.isEmpty()) return false
        return entries.all { entry ->
            val (name, ver) = splitEntry(entry)
            findExistingApk(context, name, ver) != null
        }
    }

    private fun fetchEntries(
        context: Context,
        entries: List<String>,
        onLog: (String) -> Unit,
        onPercent: (Int) -> Unit
    ): List<ResolvedApk> {
        val out = mutableListOf<ResolvedApk>()
        val total = entries.size.coerceAtLeast(1)
        entries.forEachIndexed { idx, entry ->
            val (name, ver) = splitEntry(entry)
            onLog("[${idx + 1}/${entries.size}] Resolving $name …")
            val apk = fetchModule(context, name, ver, idx) { onLog("    $it") }
            when {
                apk == null -> {
                    Log.w(TAG, "No source found for $entry")
                    onLog("    ✗ Not found in installed GMS for $name")
                }
                !isValidApk(apk) -> {
                    onLog("    ✗ $name APK invalid, deleted")
                    apk.setWritable(true, false)
                    apk.delete()
                }
                else -> {
                    apk.setWritable(false, false)
                    apk.setExecutable(false, false)
                    apk.parentFile?.setReadable(true, false)
                    apk.parentFile?.setExecutable(true, false)
                    apk.setReadable(true, false)
                    out.add(ResolvedApk(name, ver, apk))
                    onLog("    ✓ ${apk.name} (${apk.length()} bytes)")
                }
            }
            onPercent(((idx + 1).toFloat() / total * 100).toInt())
        }
        return out
    }

    private fun fetchModule(
        context: Context,
        name: String,
        ver: String,
        index: Int,
        onProgress: (String) -> Unit
    ): File? {
        val apkFile = targetApk(context, name, ver, index)
        if (apkFile.exists() && apkFile.length() > 0) {
            onProgress("Already on disk")
            return apkFile
        }

        val existing = findExistingApk(context, name, ver)
        if (existing != null) {
            onProgress("Reusing: ${existing.absolutePath}")
            return existing
        }

        apkFile.parentFile?.mkdirs()
        val fromGms = copyFromInstalledGms(context, name, ver, apkFile, onProgress)
        if (fromGms != null) return fromGms

        apkFile.delete()
        apkFile.parentFile?.takeIf { it.list()?.isEmpty() == true }?.delete()
        return null
    }

    private fun copyFromInstalledGms(
        context: Context,
        name: String,
        ver: String,
        dest: File,
        onProgress: (String) -> Unit
    ): File? {
        val src = findInInstalledGms(context, name, ver) ?: return null
        return try {
            onProgress("Copying from installed GMS: ${src.absolutePath}")
            src.inputStream().use { copyTo(it, dest) }
            if (dest.length() > 0) dest else { dest.delete(); null }
        } catch (e: Exception) {
            Log.d(TAG, "copy from installed GMS failed: ${e.message}")
            null
        }
    }

    private fun findInInstalledGms(context: Context, name: String, ver: String): File? {
        val userDe = getStorageRoot(context).parentFile ?: return null
        val gmsM = File(userDe, "com.google.android.gms/$ROUTE/m")
        val fileName = "dl-${name}_$ver.apk"

        gmsM.listFiles()?.forEach { dir ->
            File(dir, fileName).takeIf { it.isFile && it.length() > 0 }?.let { return it }
        }
        for (i in 1..256) {
            val f = File(gmsM, "%08x".format(i) + "/" + fileName)
            if (f.isFile && f.length() > 0) return f
        }
        return null
    }

    private fun copyTo(input: InputStream, dest: File) {
        dest.outputStream().use { out -> input.copyTo(out, 64 * 1024) }
    }

    private fun isValidApk(file: File): Boolean = try {
        ZipFile(file).use { it.getEntry("AndroidManifest.xml") != null || it.getEntry("classes.dex") != null }
    } catch (_: Exception) {
        false
    }

    private fun splitEntry(entry: String): Pair<String, String> =
        entry.substringBefore(":") to entry.substringAfter(":", "0")

    private fun targetApk(context: Context, name: String, ver: String, index: Int): File =
        File(getStorageRoot(context), "$ROUTE/m/${"%08x".format(index + 1)}/dl-${name}_$ver.apk")

    private fun findExistingApk(context: Context, name: String, ver: String): File? {
        val root = File(getStorageRoot(context), "$ROUTE/m")
        val fileName = "dl-${name}_$ver.apk"
        return root.listFiles()?.asSequence()?.firstNotNullOfOrNull { dir ->
            File(
                dir,
                fileName
            ).takeIf { it.isFile && it.length() > 0 }
        }
    }

    private fun getStorageRoot(context: Context): File =
        context.createDeviceProtectedStorageContext().dataDir
}
