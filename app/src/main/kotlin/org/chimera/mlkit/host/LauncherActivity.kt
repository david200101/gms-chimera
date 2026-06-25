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

class LauncherActivity : Activity() {

    private val TAG = "LauncherActivity"
    private val REQUEST_CAMERA = 4001
    private lateinit var log: TextView

    private val proxyClassName = "com.google.android.gms.mlkit.docscan.ui.DocumentScanningActivity"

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
        Thread {
            val result = ModuleInstaller.installForFeatures(
                applicationContext, listOf("mlkit.docscan.ui"),
                onProgress = { line -> postIfAlive { logLine(line) } }
            )
            postIfAlive {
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

    private val logBuffer = StringBuilder()

    private fun logLine(line: String) {
        logBuffer.append(line).append('\n')
        log.text = logBuffer
        Log.d(TAG, line)
    }
}
