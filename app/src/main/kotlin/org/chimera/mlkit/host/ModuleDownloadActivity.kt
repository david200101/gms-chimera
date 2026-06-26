package org.chimera.mlkit.host

import android.app.Activity
import android.os.Bundle
import android.util.Log
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import com.google.android.chimera.config.FeaturesMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ModuleDownloadActivity : Activity() {

    private val TAG = "ModuleDownloadActivity"
    private val scope = MainScope()
    private lateinit var status: TextView

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(buildUi())

        val features = readRequestedFeatures()
        append("Requested features: $features")
        if (features.isEmpty()) {
            append("Nothing to do, returning.")
            setResult(RESULT_CANCELED)
            finish()
            return
        }

        scope.launch {
            val result = try {
                withContext(Dispatchers.IO) {
                    ModuleInstaller.installForFeatures(applicationContext, features, onProgress = { line ->
                        postIfAlive { append(line) }
                    })
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "install failed", e)
                append("✗ install error: $e")
                ModuleInstaller.Result(emptyList(), features)
            }
            if (result.success) {
                append("✓ Done. Returning to proxy to load the module …")
                setResult(RESULT_OK)
            } else {
                append("✗ Incomplete. installed=${result.installed} missing=${result.missing}")
                append("Provide the module APK (see README) and retry.")
                setResult(RESULT_CANCELED)
            }
            finish()
        }
    }

    private fun readRequestedFeatures(): List<String> {
        val bytes = intent?.getByteArrayExtra("chimera.FEATURE_LIST")
        if (bytes != null) {
            try {
                return FeaturesMessage.ADAPTER.decode(bytes)
                    .features.mapNotNull { it.featureName }.filter { it.isNotEmpty() }
            } catch (e: Exception) {
                Log.w(TAG, "Failed to decode FEATURE_LIST", e)
            }
        }
        return emptyList()
    }

    private fun buildUi(): ViewGroup {
        val pad = (16 * resources.displayMetrics.density).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            gravity = Gravity.CENTER_HORIZONTAL
        }
        root.addView(TextView(this).apply { text = "Downloading modules…" })
        root.addView(ProgressBar(this))
        status = TextView(this)
        root.addView(status)
        return root
    }

    private fun append(line: String) {
        status.append(line + "\n")
        Log.d(TAG, line)
    }
}
