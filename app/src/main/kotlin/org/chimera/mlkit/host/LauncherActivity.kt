package org.chimera.mlkit.host

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.util.Log
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class LauncherActivity : Activity() {

    private val TAG = "LauncherActivity"
    private val REQUEST_CAMERA = 4001
    private val scope = MainScope()
    private lateinit var log: TextView

    private val proxyClassName = "com.google.android.gms.mlkit.docscan.ui.DocumentScanningActivity"

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(buildUi())
        logLine("Ready. Modules are sourced by copying from the installed GMS.")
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

        root.addView(Button(this).apply {
            text = "Load & run (Document Scanning module)"
            setOnClickListener { loadAndRun() }
        })

        root.addView(Button(this).apply {
            text = "GMS dynamic module manager (copy / export)"
            setOnClickListener {
                startActivity(Intent(this@LauncherActivity, ModuleManagerActivity::class.java))
            }
        })

        log = TextView(this)
        root.addView(log)

        return ScrollView(this).apply {
            isFillViewport = true
            addView(root)
            applyTopSystemBarInset()
            post { root.requestFocus(); scrollTo(0, 0) }
        }
    }

    private fun loadAndRun() {
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            logLine("Requesting camera permission …")
            requestPermissions(arrayOf(Manifest.permission.CAMERA), REQUEST_CAMERA)
            return
        }
        logLine("Load & run …")
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                ModuleInstaller.installForFeatures(
                    applicationContext, listOf("mlkit.docscan.ui"),
                    onProgress = { line -> postIfAlive { logLine(line) } }
                )
            }
            if (result.success) {
                logLine("✓ Module ready, launching …")
                try {
                    startActivity(Intent().setClassName(this@LauncherActivity, proxyClassName))
                } catch (e: Exception) {
                    logLine("✗ Launch failed: $e")
                    Log.w(TAG, "loadAndRun start failed", e)
                }
            } else {
                logLine("✗ Module not ready: missing=${result.missing}")
            }
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQUEST_CAMERA) return
        if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            logLine("✓ Camera permission granted")
            loadAndRun()
        } else {
            logLine("✗ Camera permission denied — the scanner needs the camera to run")
        }
    }

    private fun logLine(line: String) {
        log.append("$line\n")
        Log.d(TAG, line)
    }
}
