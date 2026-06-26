package org.chimera.mlkit.host

import android.content.Context
import android.util.Log
import com.google.android.chimera.config.ChimeraConfigManager
import com.google.android.chimera.config.ChimeraModuleBootstrap
import com.google.android.chimera.config.registry.DynamicModuleRegistry
import com.google.android.gms.chimera.ModuleInfo
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.zip.ZipFile

object ModuleInstaller {

    private const val TAG = "ModuleInstaller"
    private const val ROUTE = "app_chimera"
    private const val COPY_BUFFER = 64 * 1024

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

    data class ImportResult(
        val features: List<String>,
        val modules: List<String>,
        val apkCount: Int,
        val skipped: List<String>
    ) {
        val success get() = modules.isNotEmpty() && skipped.isEmpty()
    }

    private data class ApkRef(val entry: String, val name: String, val version: String)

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
            src.inputStream().use { input -> dest.outputStream().use { input.copyTo(it, COPY_BUFFER) } }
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

        gmsM.listFiles()?.firstNotNullOfOrNull { dir ->
            File(dir, fileName).takeIf { it.isFile && it.length() > 0 }
        }?.let { return it }

        return (1..256).firstNotNullOfOrNull { i ->
            File(gmsM, "%08x".format(i) + "/" + fileName).takeIf { it.isFile && it.length() > 0 }
        }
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
        return root.listFiles()?.firstNotNullOfOrNull { dir ->
            File(dir, fileName).takeIf { it.isFile && it.length() > 0 }
        }
    }

    private fun getStorageRoot(context: Context): File =
        context.createDeviceProtectedStorageContext().dataDir

    fun importFromMods(
        context: Context,
        modsFile: File,
        onProgress: (String) -> Unit,
        onPercent: (Int) -> Unit = {}
    ): ImportResult = ZipFile(modsFile).use { zip ->
        val mapping = zip.getEntry("mapping.json")?.let { entry ->
            zip.getInputStream(entry).use { JSONObject(it.readBytes().decodeToString()) }
        }
        if (mapping == null) {
            onProgress("✗ Not a valid .mods file (mapping.json missing)")
            return ImportResult(emptyList(), emptyList(), 0, listOf("mapping.json missing"))
        }

        val featuresJson = mapping.optJSONArray("features") ?: JSONArray()
        val apkRefs = linkedMapOf<String, ApkRef>()
        val featureEntries = mutableListOf<Pair<String, List<String>>>()
        for (i in 0 until featuresJson.length()) {
            val fo = featuresJson.optJSONObject(i) ?: continue
            val apksArr = fo.optJSONArray("apks") ?: JSONArray()
            val entries = (0 until apksArr.length()).mapNotNull { j ->
                parseApkRef(apksArr.opt(j))?.also { apkRefs[it.entry] = it }?.entry
            }
            featureEntries.add(fo.optString("feature") to entries)
        }

        if (apkRefs.isEmpty()) {
            onProgress("✗ No APK entries found in .mods")
            return ImportResult(emptyList(), emptyList(), 0, listOf("no apks"))
        }

        val extracted = linkedMapOf<String, ResolvedApk>()
        val skipped = mutableListOf<String>()
        val total = apkRefs.size
        var nextIndex = maxApkDirIndex(context)
        apkRefs.values.forEachIndexed { idx, ref ->
            onProgress("[${idx + 1}/$total] Importing ${ref.name} …")
            val zipEntry = zip.getEntry(ref.entry)
            val existing = findExistingApk(context, ref.name, ref.version)
            val reusable = existing?.takeIf { it.parentFile?.name?.toIntOrNull(16) != null }
            when {
                reusable != null -> {
                    extracted[ref.entry] = ResolvedApk(ref.name, ref.version, reusable)
                    onProgress("    ✓ already present: ${reusable.name}")
                }
                zipEntry == null -> {
                    onProgress("    ✗ Missing in archive: ${ref.entry}")
                    skipped += ref.name
                }
                else -> {
                    existing?.let { it.setWritable(true, false); it.delete() }
                    val dest = targetApk(context, ref.name, ref.version, nextIndex++)
                    dest.parentFile?.mkdirs()
                    try {
                        zip.getInputStream(zipEntry).use { input ->
                            dest.outputStream().use { input.copyTo(it, COPY_BUFFER) }
                        }
                        if (isValidApk(dest)) {
                            dest.setWritable(false, false)
                            dest.setExecutable(false, false)
                            dest.setReadable(true, false)
                            dest.parentFile?.setReadable(true, false)
                            dest.parentFile?.setExecutable(true, false)
                            extracted[ref.entry] = ResolvedApk(ref.name, ref.version, dest)
                            onProgress("    ✓ ${dest.name} (${dest.length()} bytes)")
                        } else {
                            dest.delete()
                            onProgress("    ✗ Invalid APK: ${ref.name}")
                            skipped += ref.name
                        }
                    } catch (e: Exception) {
                        Log.w(TAG, "import extract failed for ${ref.entry}", e)
                        dest.delete()
                        skipped += ref.name
                    }
                }
            }
            onPercent(((idx + 1).toFloat() / total * 100).toInt())
        }

        if (extracted.isEmpty()) return ImportResult(emptyList(), emptyList(), 0, skipped.distinct())

        val moduleInfos = extracted.values.mapIndexed { idx, r ->
            ModuleInfo(
                source = "file://${r.file.absolutePath}",
                module_name = r.moduleName,
                module_version = r.version,
                filename = r.file.name,
                priority = idx
            )
        }
        onProgress("Registering ${moduleInfos.size} module(s) …")
        ChimeraConfigManager.updateModuleDownload(context, moduleInfos)
        val moduleNames = moduleInfos.map { it.module_name }
        ChimeraModuleBootstrap.registerFeaturesForModules(moduleNames)

        val importedFeatures = featureEntries
            .filter { (feature, entries) -> feature.isNotEmpty() && entries.isNotEmpty() && entries.all { it in extracted } }
            .map { it.first }

        ImportResult(importedFeatures, moduleNames, extracted.size, skipped.distinct())
    }

    private fun parseApkRef(raw: Any?): ApkRef? = when (raw) {
        is JSONObject -> raw.optString("entry").takeIf { it.isNotEmpty() }?.let { entry ->
            ApkRef(
                entry,
                raw.optString("moduleName").ifEmpty { entryName(entry) },
                raw.optString("version").ifEmpty { entryVersion(entry) }
            )
        }
        is String -> raw.takeIf { it.isNotEmpty() }?.let { ApkRef(it, entryName(it), entryVersion(it)) }
        else -> null
    }

    private fun entryBase(entry: String): String =
        entry.substringAfterLast('/').removeSuffix(".apk")

    private fun entryName(entry: String): String =
        entryBase(entry).let { it.substringBeforeLast('_', it) }

    private fun entryVersion(entry: String): String =
        entryBase(entry).substringAfterLast('_', "0")

    private fun maxApkDirIndex(context: Context): Int {
        val root = File(getStorageRoot(context), "$ROUTE/m")
        return root.listFiles { f -> f.isDirectory }
            ?.mapNotNull { it.name.toIntOrNull(16) }
            ?.maxOrNull() ?: 0
    }
}
