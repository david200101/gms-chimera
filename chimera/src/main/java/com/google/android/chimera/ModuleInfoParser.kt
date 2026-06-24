package com.google.android.chimera

import android.util.Log
import androidx.annotation.Keep
import java.io.IOException
import java.util.regex.Pattern
import java.util.zip.ZipFile

class ModuleInfoParser(
    private val modName: String,
    private val modVersion: String
): ModuleInfoBase() {
    companion object {
        private const val TAG = "ChimeraModuleApk"
        private val PATTERN = Pattern.compile("^\\\\s*(.+?): \"(.*?)\"$")
        private const val MODULE_FILE = "assets/module.yaml"

        @Keep
        @JvmStatic
        fun parseFromApk(apkPath: String): ModuleInfoParser? {
            var moduleName: String? = null
            var moduleVersion: String? = null

            try {
                ZipFile(apkPath).use { zipFile ->
                    val zipEntry = zipFile.getEntry(MODULE_FILE) ?: return null
                    zipFile.getInputStream(zipEntry).bufferedReader().useLines { lines ->
                        for (line in lines) {
                            val matcher = PATTERN.matcher(line)
                            if (matcher.matches()) {
                                when (matcher.group(1)) {
                                    "module_name" -> moduleName = matcher.group(2)
                                    "module_version" -> moduleVersion = matcher.group(2)
                                }
                                if (moduleName != null && moduleVersion != null) break
                            }
                        }
                    }
                }
            } catch (e: IOException) {
                Log.w(TAG, "Failed parsing module.yaml from apk $apkPath", e)
                return null
            }

            return if (moduleName != null && moduleVersion != null) {
                ModuleInfoParser(moduleName!!, moduleVersion!!)
            } else {
                Log.w(TAG, "Failed parsing module.yaml from apk $apkPath")
                null
            }
        }
    }

    override fun getModuleName(): String = modName

    override fun getModuleVersion(): String = modVersion
}
