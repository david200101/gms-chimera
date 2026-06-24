package org.chimera.mlkit.host

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowInsets
import android.text.method.ScrollingMovementMethod
import android.util.Log
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.google.android.chimera.config.ChimeraConfigManager
import com.google.android.gms.chimera.ModuleInfo
import java.io.File

/**
 * Minimal host UI that drives the extracted Chimera kernel.
 *
 *  • "Launch DocumentScanningActivity" starts the proxy Activity declared in the
 *    manifest. ChimeraActivityProxy.attachBaseContext() then resolves + loads the
 *    real module APK and forwards the lifecycle. With no module registered it
 *    logs a warning and falls back (ChimeraFallbackActImpl).
 *
 *  • "Register module APK" feeds an APK path into ChimeraConfigManager exactly
 *    like the GMS download pipeline would: it reads assets/ChimeraManifest.pb out
 *    of the APK, registers the module + its activity routes, after which the proxy
 *    can resolve and load it. Point this at a real MlkitDocscanUi module APK.
 *
 *  • "Dump config" prints the currently registered modules and routes.
 */
class LauncherActivity : Activity() {

    private val TAG = "LauncherActivity"
    private lateinit var log: TextView
    private lateinit var pathInput: EditText

    private val proxyClassName = "com.google.android.gms.mlkit.docscan.ui.DocumentScanningActivity"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(buildUi())
        append("就绪。HostApplication 已初始化 AppContext。")
        append("启动时已扫描默认的 GMS chimera 模块目录。")
    }

    private fun buildUi(): ViewGroup {
        val pad = (16 * resources.displayMetrics.density).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            // Intercept initial focus so the EditTexts don't auto-focus and make
            // the ScrollView jump down past the top buttons.
            isFocusableInTouchMode = true
        }

        root.addView(TextView(this).apply {
            text = "gms-MLkit Chimera 宿主"
            textSize = 20f
            setPadding(0, 0, 0, pad)
        })

        root.addView(Button(this).apply {
            text = "一键加载并运行（文档扫描模块）"
            setOnClickListener { loadAndRun() }
        })

        root.addView(Button(this).apply {
            text = "通过 ACTION_SCAN_DOCUMENT 启动（完整流程）"
            setOnClickListener { launchProxy() }
        })

        // Optional: HTTP base URL the installer fetches module APKs from.
        val urlInput = EditText(this).apply {
            hint = "模块来源 URL（可选，例如 https://host/modules）"
            setText(ModuleInstaller.getBaseUrl(this@LauncherActivity) ?: "")
        }
        root.addView(urlInput)
        root.addView(Button(this).apply {
            text = "保存模块来源 URL"
            setOnClickListener {
                ModuleInstaller.setBaseUrl(this@LauncherActivity, urlInput.text.toString())
                append("已保存来源 URL：'${urlInput.text}'")
            }
        })

        root.addView(Button(this).apply {
            text = "立即安装文档扫描模块（测试安装器）"
            setOnClickListener { installDocscanDirectly() }
        })

        pathInput = EditText(this).apply {
            hint = "/模块 APK 的路径/MlkitDocscanUi.apk"
        }
        root.addView(pathInput)

        root.addView(Button(this).apply {
            text = "从路径注册模块 APK"
            setOnClickListener { registerModule(pathInput.text.toString().trim()) }
        })

        root.addView(Button(this).apply {
            text = "打印 Chimera 配置"
            setOnClickListener { dumpConfig() }
        })

        log = TextView(this).apply {
            setTextIsSelectable(true)
        }
        root.addView(log)
        // Wrap the whole column in one scroll view so every control (incl. the
        // top buttons) is reachable on any screen size; pin it to the top and
        // inset below the status bar (targetSdk 35 windows are edge-to-edge).
        return ScrollView(this).apply {
            isFillViewport = true
            addView(root)
            setOnApplyWindowInsetsListener { v, insets ->
                val top = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R)
                    insets.getInsets(WindowInsets.Type.systemBars()).top
                else @Suppress("DEPRECATION") insets.systemWindowInsetTop
                v.setPadding(0, top, 0, 0)
                insets
            }
            post { root.requestFocus(); scrollTo(0, 0) }
        }
    }

    private fun launchProxy() {
        try {
            // Faithful entry point: the same action GMS declares for the proxy.
            val intent = Intent("com.google.android.gms.mlkit.ACTION_SCAN_DOCUMENT")
                .setPackage(packageName)
            startActivity(intent)
            append("→ 已通过 ACTION_SCAN_DOCUMENT 启动 DocumentScanningActivity")
            append("  （模块缺失 → 回退 → REQUEST_FEATURES_WITH_UI → 下载 → 加载）")
        } catch (e: Exception) {
            append("✗ 启动代理失败：$e")
            Log.w(TAG, "launchProxy failed", e)
        }
    }

    /**
     * One tap: ensure the module is installed+registered, then start the proxy.
     * Because the module is now registered in this process, the proxy's
     * resolveDynamicComponent() succeeds immediately and loads + runs the real
     * module Activity directly — no fallback / download round-trip.
     */
    private fun loadAndRun() {
        append("一键加载并运行 …")
        Thread {
            val result = ModuleInstaller.installForFeatures(
                applicationContext, listOf("mlkit.docscan.ui")
            ) { line -> runOnUiThread { append(line) } }
            runOnUiThread {
                if (result.success) {
                    append("✓ 模块已就绪，正在启动 …")
                    try {
                        startActivity(Intent().setClassName(this, proxyClassName))
                    } catch (e: Exception) {
                        append("✗ 启动失败：$e")
                        Log.w(TAG, "loadAndRun start failed", e)
                    }
                } else {
                    append("✗ 模块未就绪：缺少=${result.missing}")
                }
            }
        }.start()
    }

    private fun installDocscanDirectly() {
        append("正在直接安装 mlkit.docscan.ui 模块 …")
        Thread {
            val result = ModuleInstaller.installForFeatures(
                applicationContext, listOf("mlkit.docscan.ui")
            ) { line -> runOnUiThread { append(line) } }
            runOnUiThread {
                append(if (result.success) "✓ 安装器执行成功；现在可启动代理"
                       else "✗ 安装未完成：缺少=${result.missing}")
            }
        }.start()
    }

    private fun registerModule(path: String) {
        if (path.isEmpty()) {
            append("✗ 请先输入 APK 路径")
            return
        }
        val apk = File(path)
        if (!apk.exists()) {
            append("✗ 文件不存在：$path")
            return
        }
        append("正在注册 ${apk.name} …")
        Thread {
            try {
                val info = ModuleInfo(
                    source = Uri.fromFile(apk).toString(),
                    module_name = apk.nameWithoutExtension,
                    module_version = "1"
                )
                ChimeraConfigManager.updateModuleDownload(this, listOf(info))
                ChimeraConfigManager.reload()
                runOnUiThread { append("✓ 已注册 ${apk.name}；现在可尝试启动代理") }
            } catch (e: Exception) {
                runOnUiThread { append("✗ 注册失败：$e") }
                Log.w(TAG, "registerModule failed", e)
            }
        }.start()
    }

    private fun dumpConfig() {
        Thread {
            val sb = StringBuilder("── Chimera 配置 ──\n")
            try {
                val route = ChimeraConfigManager.findComponentByComponentName(proxyClassName)
                sb.append("代理对应的路由：$route\n")
                val module = ChimeraConfigManager.findModuleByComponent(proxyClassName)
                sb.append("代理对应的模块：${module?.moduleName} -> ${module?.installedApkPath}\n")
                sb.append("chimera 前缀：'${ChimeraConfigManager.getChimeraPrefix()}'\n")
            } catch (e: Exception) {
                sb.append("打印出错：$e\n")
            }
            runOnUiThread { append(sb.toString()) }
        }.start()
    }

    private fun append(line: String) {
        log.append(line + "\n")
        Log.d(TAG, line)
    }
}
