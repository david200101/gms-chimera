package com.google.android.chimera.component

import android.content.Context
import android.content.pm.ApplicationInfo
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import com.google.android.chimera.BaseFileModuleApk
import com.google.android.chimera.ModuleInfoParser
import dalvik.system.DelegateLastClassLoader
import dalvik.system.PathClassLoader
import java.util.Arrays
import java.util.Objects

class ChimeraSplitApk(
    context: Context,
    moduleType: Int,
    private val splitName: String?,
    parser: ModuleInfoParser?,
    private val splitDeliveryType: Int
): BaseFileModuleApk(context, 4, moduleType, parser) {

    companion object {
        private const val TAG = "ChimeraSplitApk"
        @JvmStatic
        fun parseSplitSourceUri(sourceUri: String?): String? {
            if (sourceUri == null) return null
            val uri = Uri.parse(sourceUri)
            val pathSegments = uri.pathSegments
            if (Objects.equals(uri.scheme, "split") && pathSegments.size == 1) {
                return pathSegments[0]
            }
            Log.e(TAG, "Bad source URI ($sourceUri) for split APK")
            return null
        }
    }

    fun getApkPath(): String {
        return "split:/$splitName"
    }

    override fun getApplicationInfo(): ApplicationInfo {
        synchronized(this) {
            val applicationInfo = appContext.applicationInfo
            return applicationInfo
        }
    }

    override fun createClassLoader(parentClassLoader: ClassLoader): ClassLoader {
        val splitPath = getArchiveFilePath()
        require(splitPath != null) {"Unable to retrieve dex path for split $splitPath" }

        val nativeLibPaths = ChimeraFileApk.buildNativeLibPaths(splitPath)
        val nativePathString = if (nativeLibPaths.isEmpty()) null else nativeLibPaths.joinToString(";")

        return when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ->
                DelegateLastClassLoader(splitPath, nativePathString, parentClassLoader, false)
            else ->
                PathClassLoader(splitPath, nativePathString, parentClassLoader)
        }
    }


    override fun getArchiveFilePath(): String? {
        val applicationInfo = appContext.applicationInfo
        val splitNames = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            applicationInfo.splitNames
        } else {
            emptyArray()
        }
        val splitSourceDirs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            applicationInfo.splitSourceDirs
        } else {
            null
        }
        if (splitNames != null && splitSourceDirs != null) {
            val splitName = this.splitName
            val index = Arrays.binarySearch(splitNames, splitName)
            if (index >= 0 && index < splitSourceDirs.size) {
                return splitSourceDirs[index]
            }
            Log.e(TAG, "Split not found: $splitName")
            return null
        }
        Log.e(TAG, "Split not found: ${this.splitName}")
        return null
    }
}