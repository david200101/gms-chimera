package org.chimera.mlkit.host

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowInsets
import android.util.Log
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.chimera.gms.auth.AccountStore
import org.chimera.gms.auth.login.LoginActivity
import org.chimera.gms.checkin.DeviceStore

class LauncherActivity : Activity() {

    private val TAG = "LauncherActivity"
    private val REQUEST_LOGIN = 2001
    private lateinit var log: TextView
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

    private val logBuffer = StringBuilder()

    private fun logLine(line: String) {

        logBuffer.append(line).append('\n')
        log.text = logBuffer
        Log.d(TAG, line)
    }
}
