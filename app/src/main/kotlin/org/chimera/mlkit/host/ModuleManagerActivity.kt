package org.chimera.mlkit.host

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import com.google.android.chimera.config.registry.DynamicModuleRegistry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ModuleManagerActivity : Activity() {

    private val TAG = "ModuleManager"
    private val REQUEST_EXPORT = 3001
    private val REQUEST_IMPORT = 3002
    private val REQUEST_CAMERA = 4001
    private val scope = MainScope()
    private var pendingLaunch: (() -> Unit)? = null

    private val selectedForExport = linkedSetOf<String>()
    private var selectedVersion = DynamicModuleRegistry.gmsVersions.first()
    private lateinit var exportStatus: TextView
    private lateinit var exportProgress: ProgressBar
    private var pendingExport: List<String> = emptyList()
    private val rowRefreshers = mutableListOf<Pair<String, (Boolean) -> Unit>>()
    @Volatile private var refreshGen = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(buildUi())
        refreshAllStates()
    }

    override fun onResume() {
        super.onResume()
        refreshAllStates()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun refreshAllStates() {
        val rows = rowRefreshers.toList()
        if (rows.isEmpty()) return
        val gen = ++refreshGen
        scope.launch {
            val downloaded = withContext(Dispatchers.IO) {
                rows.map { ModuleInstaller.isFeatureDownloaded(applicationContext, it.first) }
            }
            if (gen == refreshGen) rows.forEachIndexed { i, row -> row.second(downloaded[i]) }
        }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun buildUi(): ViewGroup {
        val pad = dp(16)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            isFocusableInTouchMode = true
        }

        root.addView(TextView(this).apply {
            text = "GMS Dynamic Module Manager"
            textSize = 20f
            setPadding(0, 0, 0, dp(8))
        })

        root.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(TextView(this@ModuleManagerActivity).apply { text = "GMS version: " })
            addView(Spinner(this@ModuleManagerActivity).apply {
                adapter = ArrayAdapter(
                    this@ModuleManagerActivity,
                    android.R.layout.simple_spinner_dropdown_item,
                    DynamicModuleRegistry.gmsVersions.map { "${it.name} (${it.versionCode})" }
                )
                setSelection(0)
                onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
                    override fun onItemSelected(p: android.widget.AdapterView<*>?, v: View?, pos: Int, id: Long) {
                        selectedVersion = DynamicModuleRegistry.gmsVersions[pos]
                    }
                    override fun onNothingSelected(p: android.widget.AdapterView<*>?) {}
                }
            })
        })

        root.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(8), 0, 0)
            addView(Button(this@ModuleManagerActivity).apply {
                text = "Export selected as .mods"
                setOnClickListener { startExport() }
            })
            addView(Button(this@ModuleManagerActivity).apply {
                text = "Import .mods"
                setOnClickListener { startImport() }
            })
        })

        exportStatus = TextView(this).apply { setPadding(0, dp(4), 0, dp(4)) }
        root.addView(exportStatus)
        exportProgress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            visibility = View.GONE
        }
        root.addView(exportProgress)

        root.addView(View(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1))
            setBackgroundColor(0x33000000)
        })

        for (module in DynamicModuleRegistry.modules) {
            if (module.features.isEmpty()) continue
            root.addView(buildFeatureRow(module))
        }

        return ScrollView(this).apply {
            isFillViewport = true
            addView(root)
            applyTopSystemBarInset()
        }
    }

    private fun buildFeatureRow(module: DynamicModuleRegistry.DynamicModule): View {
        val feature = module.features.first()
        val pad = dp(12)
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, pad, 0, pad)
        }

        val depsView = TextView(this).apply {
            textSize = 12f
            setPadding(dp(28), dp(4), 0, dp(4))
            visibility = View.GONE
        }
        val progress = ProgressBar(this@ModuleManagerActivity, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            visibility = View.GONE
        }
        val status = TextView(this).apply {
            textSize = 12f
            setPadding(dp(28), 0, 0, 0)
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(CheckBox(this).apply {
            setOnCheckedChangeListener { _, checked ->
                if (checked) selectedForExport.add(feature) else selectedForExport.remove(feature)
                updateExportHint()
            }
        })
        header.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            addView(TextView(this@ModuleManagerActivity).apply {
                text = feature
                textSize = 15f
            })
            addView(TextView(this@ModuleManagerActivity).apply {
                val deps = DynamicModuleRegistry.getRawModulesForFeature(feature).size
                text = "${module.moduleName}  ·  $deps APK(s)"
                textSize = 12f
            })
        })
        val expandBtn = Button(this).apply { text = "Expand" }
        expandBtn.setOnClickListener {
            if (depsView.visibility == View.GONE) {
                depsView.text = buildDepsText(feature)
                depsView.visibility = View.VISIBLE
                expandBtn.text = "Collapse"
            } else {
                depsView.visibility = View.GONE
                expandBtn.text = "Expand"
            }
        }
        header.addView(expandBtn)
        card.addView(header)
        card.addView(depsView)
        card.addView(progress)

        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(28), dp(4), 0, 0)
        }
        val downloadBtn = Button(this).apply { text = "Download" }
        val runBtn = Button(this).apply { text = "Load & run" }
        val applyState: (Boolean) -> Unit = { downloaded ->
            if (downloaded) {
                downloadBtn.text = "Re-download"
                status.text = "✓ Downloaded"
            } else {
                downloadBtn.text = "Download"
                status.text = ""
            }
        }
        downloadBtn.setOnClickListener {
            runFeature(feature, progress, status, downloadBtn, runBtn, launchAfter = false)
        }
        runBtn.setOnClickListener {
            runFeature(feature, progress, status, downloadBtn, runBtn, launchAfter = true)
        }
        actions.addView(downloadBtn)
        actions.addView(runBtn)
        card.addView(actions)
        card.addView(status)
        rowRefreshers.add(feature to applyState)

        card.addView(View(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1))
            setBackgroundColor(0x22000000)
        })
        return card
    }

    private fun buildDepsText(feature: String): String {
        val entries = DynamicModuleRegistry.getRawModulesForFeature(feature)
        val sb = StringBuilder("Dependency modules (APK):\n")
        for (entry in entries) {
            val name = entry.substringBefore(":")
            val ver = entry.substringAfter(":", "0")
            val moduleId = DynamicModuleRegistry.getByModuleName(name)?.moduleId ?: "?"
            sb.append("• ").append(name).append("\n   ")
                .append(moduleId).append("\n   dl-").append(name).append("_").append(ver).append(".apk\n")
        }
        return sb.toString().trimEnd()
    }

    private fun runFeature(
        feature: String,
        progress: ProgressBar,
        status: TextView,
        downloadBtn: Button,
        runBtn: Button,
        launchAfter: Boolean
    ) {
        progress.progress = 0
        progress.visibility = View.GONE
        downloadBtn.isEnabled = false
        runBtn.isEnabled = false
        scope.launch {
            val needsDownload = withContext(Dispatchers.IO) {
                !ModuleInstaller.isFeatureDownloaded(applicationContext, feature)
            }
            if (needsDownload) progress.visibility = View.VISIBLE
            val result = withContext(Dispatchers.IO) {
                ModuleInstaller.installForFeatures(
                    applicationContext, listOf(feature),
                    onProgress = { line -> postIfAlive { status.text = line } },
                    onPercent = { p -> if (needsDownload) postIfAlive { progress.progress = p } }
                )
            }
            if (needsDownload) progress.progress = 100
            downloadBtn.isEnabled = true
            runBtn.isEnabled = true
            if (!result.success) {
                status.text = "✗ Missing: ${result.missing}"
                return@launch
            }

            val full = withContext(Dispatchers.IO) {
                ModuleInstaller.isFeatureDownloaded(applicationContext, feature)
            }
            downloadBtn.text = if (full) "Re-download" else "Download"
            if (!launchAfter) {
                status.text = if (full) "✓ Downloaded and registered"
                    else "⚠ Primary installed; some dependency APKs failed — tap Download to retry"
                return@launch
            }
            val launchClass = DynamicModuleRegistry.getByFeature(feature)?.launchActivity
            if (launchClass != null) {
                withCamera(status) {
                    try {
                        startActivity(Intent().setClassName(this@ModuleManagerActivity, launchClass))
                        status.text = if (full) "✓ Launched" else "✓ Launched (dependencies incomplete)"
                    } catch (e: Exception) {
                        status.text = "✗ Launch failed: $e"
                        Log.w(TAG, "launch failed", e)
                    }
                }
            } else {
                status.text = if (full) "✓ Loaded and registered (this feature has no standalone UI)"
                    else "✓ Loaded (dependencies incomplete)"
            }
        }
    }

    private fun withCamera(status: TextView, action: () -> Unit) {
        if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            action()
            return
        }
        pendingLaunch = action
        status.text = "Requesting camera permission …"
        requestPermissions(arrayOf(Manifest.permission.CAMERA), REQUEST_CAMERA)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQUEST_CAMERA) return
        val action = pendingLaunch
        pendingLaunch = null
        if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            action?.invoke()
        } else {
            Toast.makeText(this, "Camera permission denied — the scanner needs the camera", Toast.LENGTH_SHORT).show()
        }
    }

    private fun updateExportHint() {
        exportStatus.text = "${selectedForExport.size} feature(s) selected for export"
    }

    private fun startExport() {
        if (selectedForExport.isEmpty()) {
            Toast.makeText(this, "Please select feature(s) to export first", Toast.LENGTH_SHORT).show()
            return
        }
        pendingExport = selectedForExport.toList()
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/octet-stream"
            putExtra(Intent.EXTRA_TITLE, "Chimera_Module.mods")
        }
        startActivityForResult(intent, REQUEST_EXPORT)
    }

    private fun startImport() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
        }
        startActivityForResult(intent, REQUEST_IMPORT)
    }

    private fun importMods(uri: android.net.Uri) {
        exportProgress.progress = 0
        exportProgress.visibility = View.VISIBLE
        exportStatus.text = "Reading .mods …"
        scope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    val tmp = File.createTempFile("import", ".mods", cacheDir)
                    try {
                        contentResolver.openInputStream(uri)?.use { input ->
                            tmp.outputStream().use { input.copyTo(it) }
                        } ?: throw IllegalStateException("Cannot open input stream")
                        ModuleInstaller.importFromMods(
                            applicationContext, tmp,
                            onProgress = { line -> postIfAlive { exportStatus.text = line } },
                            onPercent = { p -> postIfAlive { exportProgress.progress = p } }
                        )
                    } finally {
                        tmp.delete()
                    }
                }
                exportProgress.progress = 100
                exportStatus.text = if (result.modules.isNotEmpty()) {
                    val tail = if (result.skipped.isNotEmpty()) "  (skipped: ${result.skipped})" else ""
                    "✓ Imported ${result.features.size} feature(s) / ${result.apkCount} APK(s)$tail"
                } else {
                    "✗ Import failed — nothing registered (skipped: ${result.skipped})"
                }
                refreshAllStates()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "import failed", e)
                exportProgress.visibility = View.GONE
                exportStatus.text = "✗ Import failed: $e"
            }
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return
        if (requestCode == REQUEST_IMPORT) {
            data?.data?.let { importMods(it) }
            return
        }
        if (requestCode != REQUEST_EXPORT) return
        val uri = data?.data ?: return
        val features = pendingExport
        exportProgress.progress = 0
        exportProgress.visibility = View.VISIBLE
        exportStatus.text = "Preparing export …"
        scope.launch {
            try {
                val exports = withContext(Dispatchers.IO) {
                    ModuleInstaller.resolveForExport(
                        applicationContext, features,
                        onProgress = { line -> postIfAlive { exportStatus.text = line } },
                        onPercent = { p -> postIfAlive { exportProgress.progress = p } }
                    )
                }
                val totalApks = exports.sumOf { it.apks.size }
                if (totalApks == 0) {
                    exportProgress.visibility = View.GONE
                    exportStatus.text = "✗ No APKs to export (load the module from installed GMS first)"
                    return@launch
                }
                withContext(Dispatchers.IO) { writeMods(uri, exports) }
                exportProgress.progress = 100
                exportStatus.text = "✓ Exported ${exports.size} feature(s) / $totalApks APK(s)"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "export failed", e)
                exportProgress.visibility = View.GONE
                exportStatus.text = "✗ Export failed: $e"
            }
        }
    }

    private fun writeMods(uri: android.net.Uri, exports: List<ModuleInstaller.FeatureExport>) {
        contentResolver.openOutputStream(uri)?.use { os ->
            ZipOutputStream(os).use { zip ->
                val written = hashSetOf<String>()
                val featuresJson = JSONArray()
                for (fe in exports) {
                    val apkNames = JSONArray()
                    for (apk in fe.apks) {
                        val entryName = "apks/${apk.moduleName}_${apk.version}.apk"
                        apkNames.put(JSONObject().apply {
                            put("entry", entryName)
                            put("moduleName", apk.moduleName)
                            put("version", apk.version)
                        })
                        if (written.add(entryName)) {
                            zip.putNextEntry(ZipEntry(entryName))
                            apk.file.inputStream().use { it.copyTo(zip, 64 * 1024) }
                            zip.closeEntry()
                        }
                    }
                    featuresJson.put(JSONObject().apply {
                        put("feature", fe.feature)
                        put("moduleId", fe.moduleId)
                        put("moduleName", fe.moduleName)
                        put("apks", apkNames)
                    })
                }
                val root = JSONObject().apply {
                    put("format", "mods/1")
                    put("gmsVersion", selectedVersion.name)
                    put("gmsVersionCode", selectedVersion.versionCode)
                    put("features", featuresJson)
                }
                zip.putNextEntry(ZipEntry("mapping.json"))
                zip.write(root.toString(2).toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
        } ?: throw IllegalStateException("Cannot open output stream")
    }
}
