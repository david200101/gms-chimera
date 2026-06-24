package org.chimera.mlkit.host

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowInsets
import android.util.Log
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.google.android.chimera.config.ChimeraConfigManager
import com.google.android.gms.chimera.ModuleInfo
import org.chimera.gms.auth.AccountStore
import org.chimera.gms.auth.login.LoginActivity
import org.chimera.gms.checkin.DeviceStore
import java.io.File

class LauncherActivity : Activity() {

    private val TAG = "LauncherActivity"
    private val REQUEST_LOGIN = 2001
    private lateinit var log: TextView
    private lateinit var pathInput: EditText
    private lateinit var loginStatus: TextView

    private val proxyClassName = "com.google.android.gms.mlkit.docscan.ui.DocumentScanningActivity"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(buildUi())
        logLine("就绪。HostApplication 已初始化 AppContext。")
        logLine("启动时已扫描默认的 GMS chimera 模块目录。")
        refreshLoginStatus()
    }

    override fun onResume() {
        super.onResume()
        if (::loginStatus.isInitialized) refreshLoginStatus()
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_LOGIN) {
            refreshLoginStatus()
            if (resultCode == RESULT_OK) {
                logLine("✓ Google 登录成功：${AccountStore.getEmail(this)}")
                logLine("  androidId=${DeviceStore.androidIdOf(this)}")
            } else {
                logLine("✗ 登录已取消或失败")
            }
        }
    }

    private fun refreshLoginStatus() {
        val email = AccountStore.getEmail(this)
        val androidId = DeviceStore.androidIdOf(this)
        loginStatus.text = if (!email.isNullOrEmpty())
            "已登录：$email（androidId=${if (androidId != 0L) java.lang.Long.toHexString(androidId) else "未注册"}）"
        else "未登录 Google 账号（在线下载真实模块需要登录）"
    }

    private fun buildUi(): ViewGroup {
        val pad = (16 * resources.displayMetrics.density).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)

            isFocusableInTouchMode = true
        }

        root.addView(TextView(this).apply {
            text = "gms-MLkit Chimera 宿主"
            textSize = 20f
            setPadding(0, 0, 0, pad)
        })

        loginStatus = TextView(this).apply {
            setPadding(0, 0, 0, pad / 2)
        }
        root.addView(loginStatus)

        root.addView(Button(this).apply {
            text = "登录 Google 账号"
            setOnClickListener {
                logLine("→ 打开 Google 登录 …")
                startActivityForResult(Intent(this@LauncherActivity, LoginActivity::class.java), REQUEST_LOGIN)
            }
        })

        root.addView(Button(this).apply {
            text = "退出登录"
            setOnClickListener {
                AccountStore.clear(this@LauncherActivity)
                refreshLoginStatus()
                logLine("已退出登录")
            }
        })

        root.addView(Button(this).apply {
            text = "一键加载并运行（文档扫描模块）"
            setOnClickListener { loadAndRun() }
        })

        root.addView(Button(this).apply {
            text = "通过 ACTION_SCAN_DOCUMENT 启动（完整流程）"
            setOnClickListener { launchProxy() }
        })

        val urlInput = EditText(this).apply {
            hint = "模块来源 URL（可选，例如 https://host/modules）"
            setText(ModuleInstaller.getBaseUrl(this@LauncherActivity) ?: "")
        }
        root.addView(urlInput)
        root.addView(Button(this).apply {
            text = "保存模块来源 URL"
            setOnClickListener {
                ModuleInstaller.setBaseUrl(this@LauncherActivity, urlInput.text.toString())
                logLine("已保存来源 URL：'${urlInput.text}'")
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

        log = TextView(this)
        root.addView(log)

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

            val intent = Intent("com.google.android.gms.mlkit.ACTION_SCAN_DOCUMENT")
                .setPackage(packageName)
            startActivity(intent)
            logLine("→ 已通过 ACTION_SCAN_DOCUMENT 启动 DocumentScanningActivity")
            logLine("  （模块缺失 → 回退 → REQUEST_FEATURES_WITH_UI → 下载 → 加载）")
        } catch (e: Exception) {
            logLine("✗ 启动代理失败：$e")
            Log.w(TAG, "launchProxy failed", e)
        }
    }

    private fun loadAndRun() {
        logLine("一键加载并运行 …")
        Thread {
            val result = ModuleInstaller.installForFeatures(
                applicationContext, listOf("mlkit.docscan.ui")
            ) { line -> runOnUiThread { logLine(line) } }
            runOnUiThread {
                if (result.success) {
                    logLine("✓ 模块已就绪，正在启动 …")
                    try {
                        startActivity(Intent().setClassName(this, proxyClassName))
                    } catch (e: Exception) {
                        logLine("✗ 启动失败：$e")
                        Log.w(TAG, "loadAndRun start failed", e)
                    }
                } else {
                    logLine("✗ 模块未就绪：缺少=${result.missing}")
                }
            }
        }.start()
    }

    private fun installDocscanDirectly() {
        logLine("正在直接安装 mlkit.docscan.ui 模块 …")
        Thread {
            val result = ModuleInstaller.installForFeatures(
                applicationContext, listOf("mlkit.docscan.ui")
            ) { line -> runOnUiThread { logLine(line) } }
            runOnUiThread {
                logLine(if (result.success) "✓ 安装器执行成功；现在可启动代理"
                       else "✗ 安装未完成：缺少=${result.missing}")
            }
        }.start()
    }

    private fun registerModule(path: String) {
        if (path.isEmpty()) {
            logLine("✗ 请先输入 APK 路径")
            return
        }
        val apk = File(path)
        if (!apk.exists()) {
            logLine("✗ 文件不存在：$path")
            return
        }
        logLine("正在注册 ${apk.name} …")
        Thread {
            try {
                val info = ModuleInfo(
                    source = Uri.fromFile(apk).toString(),
                    module_name = apk.nameWithoutExtension,
                    module_version = "1"
                )
                ChimeraConfigManager.updateModuleDownload(this, listOf(info))
                ChimeraConfigManager.reload()
                runOnUiThread { logLine("✓ 已注册 ${apk.name}；现在可尝试启动代理") }
            } catch (e: Exception) {
                runOnUiThread { logLine("✗ 注册失败：$e") }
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
            runOnUiThread { logLine(sb.toString()) }
        }.start()
    }

    private val logBuffer = StringBuilder()

    private fun logLine(line: String) {

        logBuffer.append(line).append('\n')
        log.text = logBuffer
        Log.d(TAG, line)
    }
}
