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

        val requiredNames = features
            .mapNotNull { DynamicModuleRegistry.getByFeature(it)?.moduleName }
            .toSet()
        onProgress("待安装模块：$entries（必需：$requiredNames）")

        val anyMissing = entries.withIndex().any { (idx, entry) ->
            val (name, ver) = splitEntry(entry)
            !targetApk(context, name, ver, idx).let { it.exists() && it.length() > 0 }
        }

        val delivered = if (anyMissing) {
            fetchDeliveredFiles(context, entries, onProgress)
        } else {
            onProgress("全部模块已在本地磁盘，跳过在线 moduleDelivery 请求")
            emptyMap()
        }

        val installed = mutableListOf<ModuleInfo>()
        val missing = mutableListOf<String>()

        for ((idx, entry) in entries.withIndex()) {
            val (name, ver) = splitEntry(entry)
            onProgress("[${idx + 1}/${entries.size}] 正在解析 $name …")

            val apkFile = fetchModule(context, name, ver, idx, delivered[entry]) { onProgress("    $it") }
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

        val missingRequired = requiredNames.filter { it !in installedNames }
        return Result(installed.map { it.module_name }, missingRequired)
    }

    private fun fetchDeliveredFiles(
        context: Context,
        entries: List<String>,
        onProgress: (String) -> Unit
    ): Map<String, DeliveredFile> {
        if (!AccountStore.isLoggedIn(context)) {
            onProgress("未登录 Google 账号 → 跳过在线 moduleDelivery，使用本地来源")
            return emptyMap()
        }
        return try {
            val requested = entries.map {
                val (name, realVer) = splitEntry(it)

                val ver = if (DEBUG_REQUEST_VERSION_ZERO) "0" else realVer
                RequestedModule(name, ver)
            }
            onProgress("正在向 Google moduleDelivery 请求 ${requested.size} 个模块的下载地址" +
                if (DEBUG_REQUEST_VERSION_ZERO) "（调试：moduleVersionCode=0）" else "")
            val result = runBlocking {
                PlayModuleManager(context).playModuleFlow(

                    "com.google.android.gms", requested, HttpClient()
                )
            }
            when (result.status) {
                DeliveryStatus.SIGN_IN_REQUIRED -> {
                    onProgress("✗ moduleDelivery 需要登录/授权失败")
                    emptyMap()
                }
                DeliveryStatus.ERROR -> {
                    onProgress("✗ moduleDelivery 请求失败，使用本地来源")
                    emptyMap()
                }
                DeliveryStatus.SUCCESS -> {
                    onProgress("✓ moduleDelivery 返回 ${result.files.size} 个文件")

                    entries.mapNotNull { entry ->
                        val moduleName = entry.substringBefore(":")
                        val short = moduleName.substringBefore(".optional").substringBefore(".integ")
                        val file = result.files.firstOrNull {
                            it.downloadUrl != null &&
                                (it.name.contains(moduleName, true) || it.name.contains(short, true))
                        }
                        if (file != null) entry to file else null
                    }.toMap()
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "moduleDelivery failed", e)
            onProgress("✗ moduleDelivery 异常：${e.message}")
            emptyMap()
        }
    }

    private fun fetchModule(
        context: Context,
        name: String,
        ver: String,
        index: Int,
        delivered: DeliveredFile?,
        onProgress: (String) -> Unit
    ): File? {
        val apkFile = targetApk(context, name, ver, index)
        apkFile.parentFile?.mkdirs()
        if (apkFile.exists() && apkFile.length() > 0) {
            onProgress("已在本地磁盘")
            return apkFile
        }

        if (delivered?.downloadUrl != null) {
            onProgress("从 Google moduleDelivery 下载 …")
            if (httpDownload(delivered.downloadUrl!!, apkFile, onProgress)) {
                val expected = decodeBase64UrlToHex(delivered.sha256)
                val actual = sha256Hex(apkFile)
                if (expected == null || expected.equals(actual, ignoreCase = true)) {
                    onProgress("✓ moduleDelivery 下载完成${if (expected != null) "（sha256 校验通过）" else ""}")
                    return apkFile
                }
                onProgress("✗ sha256 不匹配（期望 $expected，实际 $actual），已丢弃")
                apkFile.delete()
            } else {
                onProgress("moduleDelivery 下载失败")
            }
        } else {
            onProgress("moduleDelivery 未提供 $name 的下载地址")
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

    private fun getStorageRoot(context: Context): File =
        context.createDeviceProtectedStorageContext().dataDir
}
