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
        logLine("Ready. HostApplication initialized AppContext.")
        logLine("Scanned the default GMS chimera module directory on startup.")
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
                logLine("✓ Google sign-in succeeded: ${AccountStore.getEmail(this)}")
                logLine("  androidId=${DeviceStore.androidIdOf(this)}")
            } else {
                logLine("✗ Sign-in cancelled or failed")
            }
        }
    }

    private fun refreshLoginStatus() {
        val email = AccountStore.getEmail(this)
        val androidId = DeviceStore.androidIdOf(this)
        loginStatus.text = if (!email.isNullOrEmpty())
            "Signed in: $email (androidId=${if (androidId != 0L) java.lang.Long.toHexString(androidId) else "not registered"})"
        else "Not signed in to Google (sign-in required to download real modules online)"
    }

    private fun buildUi(): ViewGroup {
        val pad = (16 * resources.displayMetrics.density).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)

            isFocusableInTouchMode = true
        }

        root.addView(TextView(this).apply {
            text = "gms-MLkit Chimera Host"
            textSize = 20f
            setPadding(0, 0, 0, pad)
        })

        loginStatus = TextView(this).apply {
            setPadding(0, 0, 0, pad / 2)
        }
        root.addView(loginStatus)

        root.addView(Button(this).apply {
            text = "Sign in with Google"
            setOnClickListener {
                logLine("→ Opening Google sign-in …")
                startActivityForResult(Intent(this@LauncherActivity, LoginActivity::class.java), REQUEST_LOGIN)
            }
        })

        root.addView(Button(this).apply {
            text = "Sign out"
            setOnClickListener {
                AccountStore.clear(this@LauncherActivity)
                refreshLoginStatus()
                logLine("Signed out")
            }
        })

        root.addView(Button(this).apply {
            text = "Load & run (Document Scanning module)"
            setOnClickListener { loadAndRun() }
        })

        root.addView(Button(this).apply {
            text = "GMS dynamic module manager (download / export)"
            setOnClickListener {
                startActivity(Intent(this@LauncherActivity, ModuleManagerActivity::class.java))
            }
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
        logLine("Load & run …")
        Thread {
            val result = ModuleInstaller.installForFeatures(
                applicationContext, listOf("mlkit.docscan.ui"),
                onProgress = { line -> runOnUiThread { logLine(line) } }
            )
            runOnUiThread {
                if (result.success) {
                    logLine("✓ Module ready, launching …")
                    try {
                        startActivity(Intent().setClassName(this, proxyClassName))
                    } catch (e: Exception) {
                        logLine("✗ Launch failed: $e")
                        Log.w(TAG, "loadAndRun start failed", e)
                    }
                } else {
                    logLine("✗ Module not ready: missing=${result.missing}")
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
