package org.chimera.mlkit.host

import android.content.Context
import android.os.Build
import android.util.Log
import com.google.android.chimera.config.ChimeraConfigManager
import com.google.android.chimera.config.ChimeraModuleBootstrap
import com.google.android.chimera.config.registry.DynamicModuleRegistry
import com.google.android.finsky.zapp.DeliveredFile
import com.google.android.finsky.zapp.DeliveryStatus
import com.google.android.finsky.zapp.PlayModuleManager
import com.google.android.finsky.zapp.RequestedModule
import com.google.android.gms.chimera.ModuleInfo
import kotlinx.coroutines.runBlocking
import org.chimera.gms.auth.AccountStore
import org.chimera.vending.billing.core.HttpClient
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.zip.ZipFile

object ModuleInstaller {

    private const val TAG = "ModuleInstaller"

    private const val DEBUG_REQUEST_VERSION_ZERO = false
    private const val PREFS = "chimera_module_source"
    private const val KEY_BASE_URL = "base_url"
    private const val ROUTE = "app_chimera"

    fun setBaseUrl(context: Context, url: String?) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_BASE_URL, url?.trim()?.trimEnd('/')).apply()
    }

    fun getBaseUrl(context: Context): String? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_BASE_URL, null)
            ?.takeIf { it.isNotEmpty() }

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
            ChimeraConfigManager.reload()
        }
        val installedNames = installed.map { it.module_name }.toSet()
        val missingRequired = requiredNames.filter { it !in installedNames }
        return Result(installed.map { it.module_name }, missingRequired)
    }

    /**
     * Ensure the APKs for every selected [features] are on disk (downloading any
     * that are missing), then return the per-feature → APK mapping for export.
     * Downloads are de-duplicated across features.
     */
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

    /**
     * Resolve [entries] (moduleName:version) to on-disk APKs, downloading any that
     * are missing. Reports a coarse 0..100 [onPercent] across the whole batch.
     */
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
        val anyMissing = entries.withIndex().any { (idx, entry) ->
            val (name, ver) = splitEntry(entry)
            !(targetApk(context, name, ver, idx).let { it.exists() && it.length() > 0 }) &&
                findExistingApk(context, name, ver) == null
        }
        val delivered = if (anyMissing) {
            fetchDeliveredFiles(context, entries, onLog)
        } else {
            onLog("All modules already on disk, skipping online moduleDelivery request")
            emptyMap()
        }

        val out = mutableListOf<ResolvedApk>()
        val total = entries.size.coerceAtLeast(1)
        entries.forEachIndexed { idx, entry ->
            val (name, ver) = splitEntry(entry)
            onLog("[${idx + 1}/${entries.size}] Resolving $name …")
            val apk = fetchModule(context, name, ver, idx, delivered[entry], { onLog("    $it") }) { frac ->
                onPercent((((idx + frac) / total) * 100).toInt())
            }
            when {
                apk == null -> {
                    Log.w(TAG, "No source found for $entry")
                    onLog("    ✗ No source for $name (sign in or set a source URL)")
                }
                !isValidApk(apk) -> {
                    onLog("    ✗ $name APK invalid, deleted")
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

    private fun fetchDeliveredFiles(
        context: Context,
        entries: List<String>,
        onProgress: (String) -> Unit
    ): Map<String, DeliveredFile> {
        if (!AccountStore.isLoggedIn(context)) {
            onProgress("Not signed in to Google → skipping online moduleDelivery, using local sources")
            return emptyMap()
        }
        return try {
            val requested = entries.map {
                val (name, realVer) = splitEntry(it)

                val ver = if (DEBUG_REQUEST_VERSION_ZERO) "0" else realVer
                RequestedModule(name, ver)
            }
            onProgress("Requesting download URLs from Google moduleDelivery for ${requested.size} module(s)" +
                if (DEBUG_REQUEST_VERSION_ZERO) " (debug: moduleVersionCode=0)" else "")
            val result = runBlocking {
                PlayModuleManager(context).playModuleFlow(

                    "com.google.android.gms", requested, HttpClient()
                )
            }
            when (result.status) {
                DeliveryStatus.SIGN_IN_REQUIRED -> {
                    onProgress("✗ moduleDelivery requires sign-in / authorization failed")
                    emptyMap()
                }
                DeliveryStatus.ERROR -> {
                    onProgress("✗ moduleDelivery request failed, using local sources")
                    emptyMap()
                }
                DeliveryStatus.SUCCESS -> {
                    onProgress("✓ moduleDelivery returned ${result.files.size} file(s)")

                    // Match each requested module to one delivered file, consuming
                    // it so no two modules share a file. Longest module name first
                    // so a prefix (e.g. "MlkitDocscan") can't steal a longer
                    // module's file ("MlkitDocscanUi"); prefer a full-name match
                    // (incl. ".optional"/".integ") before the bare short name.
                    val pool = result.files.filter { it.downloadUrl != null }.toMutableList()
                    val map = HashMap<String, DeliveredFile>()
                    entries.sortedByDescending { it.substringBefore(":").length }
                        .forEach { entry ->
                            val moduleName = entry.substringBefore(":")
                            val short = moduleName.substringBefore(".optional").substringBefore(".integ")
                            var idx = pool.indexOfFirst { it.name.contains(moduleName, true) }
                            if (idx < 0) idx = pool.indexOfFirst { it.name.contains(short, true) }
                            if (idx >= 0) map[entry] = pool.removeAt(idx)
                        }
                    map
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "moduleDelivery failed", e)
            onProgress("✗ moduleDelivery exception: ${e.message}")
            emptyMap()
        }
    }

    private fun fetchModule(
        context: Context,
        name: String,
        ver: String,
        index: Int,
        delivered: DeliveredFile?,
        onProgress: (String) -> Unit,
        onFrac: (Float) -> Unit = {}
    ): File? {
        val apkFile = targetApk(context, name, ver, index)
        apkFile.parentFile?.mkdirs()
        if (apkFile.exists() && apkFile.length() > 0) {
            onProgress("Already on disk")
            return apkFile
        }

        val existing = findExistingApk(context, name, ver)
        if (existing != null) {
            onProgress("Reusing downloaded: ${existing.absolutePath}")
            return existing
        }

        // If the device's real GMS already has this exact module APK, copy it
        // directly — avoids the (often unreachable) gvt1.com CDN download. GMS
        // makes its app_chimera APKs world-readable, so our process can read them.
        val fromGms = copyFromInstalledGms(context, name, ver, apkFile, onProgress)
        if (fromGms != null) return fromGms

        if (delivered?.downloadUrl != null) {
            onProgress("Downloading from Google moduleDelivery …")
            // Prefer the HTTP Content-Length; fall back to moduleDelivery's known
            // file_size when the response is chunked (no Content-Length), so the
            // progress bar still advances instead of staying stuck at 0.
            val knownTotal = delivered.size
            if (httpDownload(delivered.downloadUrl!!, apkFile, onProgress) { read, total ->
                    val t = if (total > 0) total else knownTotal
                    if (t > 0) onFrac(read.toFloat() / t)
                }) {
                val expected = decodeBase64UrlToHex(delivered.sha256)
                val actual = sha256Hex(apkFile)
                if (expected == null || expected.equals(actual, ignoreCase = true)) {
                    onProgress("✓ moduleDelivery download complete${if (expected != null) " (sha256 verified)" else ""}")
                    return apkFile
                }
                onProgress("✗ sha256 mismatch (expected $expected, actual $actual), discarded")
                apkFile.delete()
            } else {
                onProgress("moduleDelivery download failed")
            }
        } else {
            onProgress("moduleDelivery did not provide a download URL for $name")
        }

        val baseUrl = getBaseUrl(context)
        if (baseUrl != null) {
            for (url in listOf("$baseUrl/${name}_$ver.apk", "$baseUrl/$name.apk")) {
                if (httpDownload(url, apkFile, onProgress)) return apkFile
            }
        }

        apkFile.delete()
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
        // The GMS module dir is traversable but usually NOT listable by us, so
        // listFiles() returns null. Try it first, then probe the numbered index
        // dirs (m/00000001 …) by exact path, which works with traverse-only access.
        gmsM.listFiles()?.forEach { dir ->
            File(dir, fileName).takeIf { it.isFile && it.length() > 0 }?.let { return it }
        }
        for (i in 1..256) {
            val f = File(gmsM, "%08x".format(i) + "/" + fileName)
            if (f.isFile && f.length() > 0) return f
        }
        return null
    }

    private fun httpDownload(
        url: String,
        dest: File,
        onProgress: (String) -> Unit,
        onBytes: (Long, Long) -> Unit = { _, _ -> }
    ): Boolean {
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
            val total = conn.contentLengthLong
            conn.inputStream.use { input ->
                dest.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var read = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        read += n
                        onBytes(read, total)
                    }
                }
            }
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

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

    private fun decodeBase64UrlToHex(b64: String?): String? {
        if (b64.isNullOrEmpty()) return null
        return try {
            android.util.Base64.decode(b64, android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING).toHex()
        } catch (_: Exception) {
            null
        }
    }

    private fun sha256Hex(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val r = input.read(buf)
                if (r < 0) break
                md.update(buf, 0, r)
            }
        }
        return md.digest().toHex()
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
        return root.listFiles()?.asSequence()
            ?.mapNotNull { dir -> File(dir, fileName).takeIf { it.isFile && it.length() > 0 } }
            ?.firstOrNull()
    }

    private fun getStorageRoot(context: Context): File =
        context.createDeviceProtectedStorageContext().dataDir
}
