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

/**
 * Standalone counterpart to GMS's ModuleDownloadChimeraActivity. It receives
 * `com.google.android.chimera.container.REQUEST_FEATURES_WITH_UI` from
 * ChimeraFallbackActImpl, resolves the requested features to module APK(s),
 * installs them via [ModuleInstaller], and returns RESULT_OK. The fallback then
 * re-checks features (now SUCCESS) and recreate()s the proxy, which loads the
 * freshly-installed module and runs the real implementation.
 */
class ModuleDownloadActivity : Activity() {

    private val TAG = "ModuleDownloadActivity"
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(buildUi())

        val features = readRequestedFeatures()
        append("请求的功能：$features")
        if (features.isEmpty()) {
            append("无需处理，返回。")
            setResult(RESULT_CANCELED)
            finish()
            return
        }

        Thread {
            val result = try {
                ModuleInstaller.installForFeatures(applicationContext, features) { line ->
                    runOnUiThread { append(line) }
                }
            } catch (e: Exception) {
                Log.e(TAG, "install failed", e)
                runOnUiThread { append("✗ install error: $e") }
                ModuleInstaller.Result(emptyList(), features)
            }
            runOnUiThread {
                if (result.success) {
                    append("✓ 完成。返回代理以加载模块 …")
                    setResult(RESULT_OK)
                } else {
                    append("✗ 未完成。已安装=${result.installed} 缺少=${result.missing}")
                    append("请提供模块 APK（见 README）后重试。")
                    setResult(RESULT_CANCELED)
                }
                finish()
            }
        }.start()
    }

    /** Decode the FeaturesMessage proto the fallback put in chimera.FEATURE_LIST. */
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
        root.addView(TextView(this).apply { text = "正在下载模块…" })
        root.addView(ProgressBar(this))
        status = TextView(this).apply { setTextIsSelectable(true) }
        root.addView(status)
        return root
    }

    private fun append(line: String) {
        status.append(line + "\n")
        Log.d(TAG, line)
    }
}
