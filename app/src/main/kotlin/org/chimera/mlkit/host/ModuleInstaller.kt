package org.chimera.mlkit.host

import android.content.Context
import android.os.Build
import android.util.Log
import com.google.android.chimera.config.ChimeraConfigManager
import com.google.android.chimera.config.ChimeraModuleBootstrap
import com.google.android.chimera.config.registry.DynamicModuleRegistry
import com.google.android.gms.chimera.ModuleInfo
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipFile

/**
 * Standalone re-implementation of GMS's RequestModule.processDownloads().
 *
 * GMS fetches module APK bytes from the signed Play backend
 * (`https://play-fe.googleapis.com/fdfe/moduleDelivery`, behind a Google account +
 * the vending PlayModuleService). An unsigned standalone app cannot use that, so
 * here the bytes come from a **reachable source** instead. Everything after the
 * fetch — the on-disk layout, world-readable perms, ModuleInfo construction, and
 * registration via ChimeraConfigManager/ChimeraModuleBootstrap — is identical to
 * GMS, so the proxy resolves and loads the module exactly the same way.
 *
 * Source resolution order for a module `Name:rawVersion`:
 *   1. <externalFilesDir>/chimera_src/Name_rawVersion.apk  (then Name.apk)
 *   2. /sdcard/chimera_modules/Name_rawVersion.apk         (then Name.apk)
 *   3. assets/chimera_src/Name.apk
 *   4. <baseUrl>/Name_rawVersion.apk (then Name.apk)  — baseUrl from prefs (see [setBaseUrl])
 *
 * Drop a real MlkitDocscanUi.optional.apk (+ its dependency APKs) into one of the
 * local dirs, or host them and set a base URL, and the full
 * request → install → register → load → run path completes.
 */
object ModuleInstaller {

    private const val TAG = "ModuleInstaller"
    private const val PREFS = "chimera_module_source"
    private const val KEY_BASE_URL = "base_url"
    private const val ROUTE = "app_chimera"

    fun setBaseUrl(context: Context, url: String?) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_BASE_URL, url?.trim()?.trimEnd('/')).apply()
    }

    fun getBaseUrl(context: Context): String? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_BASE_URL, null)
            ?.takeIf { it.isNotEmpty() }

    /** Result of an install attempt, for UI reporting. */
    data class Result(val installed: List<String>, val missing: List<String>) {
        val success get() = installed.isNotEmpty() && missing.isEmpty()
    }

    /**
     * Resolve [features] to module(s) (incl. dependencies), fetch + install each,
     * then register them so ChimeraConfigManager can route the proxy to the module.
     */
    fun installForFeatures(
        context: Context,
        features: List<String>,
        onProgress: (String) -> Unit
    ): Result {
        val entries = features
            .flatMap { DynamicModuleRegistry.getRawModulesForFeature(it) }
            .distinct()
        if (entries.isEmpty()) {
            onProgress("未找到与功能对应的模块：$features")
            return Result(emptyList(), features)
        }
        // Only the feature's PRIMARY module is required to load the Activity; the
        // download-time dependency modules (e.g. TfliteDynamite) are best-effort and
        // typically absent in an offline demo, so their absence is not a failure.
        val requiredNames = features
            .mapNotNull { DynamicModuleRegistry.getByFeature(it)?.moduleName }
            .toSet()
        onProgress("待安装模块：$entries（必需：$requiredNames）")

        val installed = mutableListOf<ModuleInfo>()
        val missing = mutableListOf<String>()

        for ((idx, entry) in entries.withIndex()) {
            val parts = entry.split(":")
            val name = parts[0]
            val ver = parts.getOrElse(1) { "0" }
            onProgress("[${idx + 1}/${entries.size}] 正在解析 $name …")

            val apkFile = fetchModule(context, name, ver, idx) { onProgress("    $it") }
            if (apkFile == null) {
                Log.w(TAG, "No source found for $entry")
                onProgress("    ✗ 找不到 $name 的来源（请放入 dl APK 或设置来源 URL）")
                missing.add(entry)
                continue
            }
            if (!isValidApk(apkFile)) {
                onProgress("    ✗ $name 的 APK 无效，已删除")
                apkFile.delete()
                missing.add(entry)
                continue
            }

            // Android W^X: the runtime refuses to load a dex/APK that is writable by
            // the loading app ("Writable dex file ... is not allowed"). Make the APK
            // strictly read-only (r--r--r--) before it is handed to the ClassLoader.
            apkFile.setWritable(false, false)
            apkFile.setExecutable(false, false)
            apkFile.parentFile?.setReadable(true, false)
            apkFile.parentFile?.setExecutable(true, false)
            apkFile.setReadable(true, false)

            installed.add(
                ModuleInfo(
                    source = "file://${apkFile.absolutePath}",
                    module_name = name,
                    module_version = ver,
                    filename = apkFile.name,
                    priority = idx
                )
            )
            onProgress("    ✓ ${apkFile.name}（${apkFile.length()} 字节）")
        }

        if (installed.isNotEmpty()) {
            onProgress("正在向 ChimeraConfigManager 注册 ${installed.size} 个模块 …")
            ChimeraConfigManager.updateModuleDownload(context, installed)
            ChimeraModuleBootstrap.registerFeaturesForModules(installed.map { it.module_name })
            ChimeraConfigManager.reload()
        }
        val installedNames = installed.map { it.module_name }.toSet()
        // Failure only if a REQUIRED (primary) module is missing.
        val missingRequired = requiredNames.filter { it !in installedNames }
        return Result(installed.map { it.module_name }, missingRequired)
    }

    /**
     * Place the module APK at GMS's exact on-disk location and return it,
     * fetching from the first reachable source. Skips re-fetch if already present.
     */
    private fun fetchModule(
        context: Context,
        name: String,
        ver: String,
        index: Int,
        onProgress: (String) -> Unit
    ): File? {
        val baseDir = File(getStorageRoot(context), "$ROUTE/m/${"%08x".format(index + 1)}")
        baseDir.mkdirs()
        val apkFile = File(baseDir, "dl-${name}_$ver.apk")
        if (apkFile.exists() && apkFile.length() > 0) {
            onProgress("已在本地磁盘")
            return apkFile
        }

        // 1 & 2: local files
        for (dir in localSourceDirs(context)) {
            for (candidate in listOf(File(dir, "${name}_$ver.apk"), File(dir, "$name.apk"))) {
                if (candidate.isFile && candidate.length() > 0) {
                    onProgress("从 ${candidate.absolutePath} 复制")
                    candidate.inputStream().use { copyTo(it, apkFile) }
                    return apkFile
                }
            }
        }

        // 3: bundled asset
        val assetName = "chimera_src/$name.apk"
        try {
            context.assets.open(assetName).use { copyTo(it, apkFile) }
            onProgress("从内置 asset $assetName 复制")
            return apkFile
        } catch (_: Exception) { /* not bundled */ }

        // 4: HTTP
        val baseUrl = getBaseUrl(context)
        if (baseUrl != null) {
            for (url in listOf("$baseUrl/${name}_$ver.apk", "$baseUrl/$name.apk")) {
                if (httpDownload(url, apkFile, onProgress)) return apkFile
            }
        }

        apkFile.delete()
        return null
    }

    private fun localSourceDirs(context: Context): List<File> = listOfNotNull(
        context.getExternalFilesDir(null)?.let { File(it, "chimera_src") },
        File("/sdcard/chimera_modules"),
        File(context.filesDir, "chimera_src")
    )

    private fun httpDownload(url: String, dest: File, onProgress: (String) -> Unit): Boolean {
        return try {
            onProgress("GET $url")
            val conn = URL(url).openConnection() as HttpURLConnection
            conn.connectTimeout = 15000
            conn.readTimeout = 30000
            conn.instanceFollowRedirects = true
            if (conn.responseCode != HttpURLConnection.HTTP_OK) {
                onProgress("HTTP ${conn.responseCode}")
                conn.disconnect()
                return false
            }
            conn.inputStream.use { copyTo(it, dest) }
            conn.disconnect()
            dest.length() > 0
        } catch (e: Exception) {
            Log.d(TAG, "http download failed: $url — ${e.message}")
            false
        }
    }

    private fun copyTo(input: InputStream, dest: File) {
        dest.outputStream().use { out -> input.copyTo(out, 64 * 1024) }
    }

    private fun isValidApk(file: File): Boolean = try {
        ZipFile(file).use { it.getEntry("AndroidManifest.xml") != null || it.getEntry("classes.dex") != null }
    } catch (_: Exception) {
        false
    }

    private fun getStorageRoot(context: Context): File =
        context.createDeviceProtectedStorageContext().dataDir
}
