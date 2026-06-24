package com.google.android.chimera.callbacks

import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.annotation.RequiresApi
import com.google.android.chimera.FeatureRequestExtras
import com.google.android.chimera.android.Activity
import com.google.android.chimera.android.IChimeraActivityProxy
import com.google.android.chimera.config.FeatureDescriptor
import com.google.android.chimera.config.ModuleManager
import com.google.android.chimera.trace.LemonTracer
import java.util.regex.Pattern

private val TAG: String = ChimeraFallbackActImpl::class.java.simpleName
open class ChimeraFallbackActImpl: Activity() {

    private var featureList: ModuleManager.FeatureList? = null
    private var featureResult: FeatureRequestExtras.ResultBuilder? = null
    private var isFinished = false

    companion object {
        private val FEATURE_PATTERN = Pattern.compile("([\\w\\.]+)(?::(\\*|(?:\\d+)))?")
    }

    private fun finishWithResult(data: Intent?) {
        if (data == null) {
            setResult(0)
        } else {
            setResult(0, data)
        }
        finish()
    }

    private fun handleActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode == 1) {
            if (resultCode != 0) {
                (getContainerActivity() as IChimeraActivityProxy?)?.clearFeatureRequest()
                val intent = getIntent() ?: return

                val requestReader = FeatureRequestExtras.RequestReader(intent)
                if (!requestReader.hasFeatureRequest()) return

                val resultReader = FeatureRequestExtras.ResultReader.fromIntent(data) ?: return
                featureResult = FeatureRequestExtras.ResultBuilder().apply {
                    setDownloadResult(resultReader.getDownloadResultCode())
                }
            }
            return
        } else if (requestCode == 2) {
            if (resultCode == 0) {
                finishWithResult(data)
                return
            }

            (getContainerActivity() as IChimeraActivityProxy?)?.clearFeatureRequest()
            isFinished = true
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        LemonTracer.trace(TAG, "onActivityResult") {
            handleActivityResult(requestCode, resultCode, data)
        }
    }

    @RequiresApi(Build.VERSION_CODES.N)
    override fun onCreate(bundle: Bundle?) {
        LemonTracer.trace(TAG, "onCreate") {
            super.onCreate(bundle)
            Log.d(TAG, "onCreate ${getContainerActivity().javaClass.getName()}")

            val componentName = ComponentName(this, getContainerActivity().javaClass.getName())
            val bundle = try {
                val activityInfo = packageManager.getActivityInfo(componentName, PackageManager.MATCH_DISABLED_COMPONENTS or PackageManager.GET_META_DATA)
                activityInfo.metaData ?: Bundle.EMPTY
            } catch (e: PackageManager.NameNotFoundException) {
                Log.e(TAG, "Failed to fetch <meta-data> for $componentName");
                Bundle.EMPTY
            }

            featureList = null

            val requestedFeatures = bundle.getString("chimera.requested_features")
            Log.d(TAG, "Requested features: $requestedFeatures")

            val list: ArrayList<FeatureDescriptor> = ArrayList()
            if (!requestedFeatures.isNullOrEmpty()) {
                requestedFeatures.split(",").forEach { descriptor ->
                    val matcher = FEATURE_PATTERN.matcher(descriptor)
                    if (!matcher.matches()) {
                        Log.e("FeatureMgr", "Malformed feature descriptor: $requestedFeatures")
                        return@trace
                    }

                    val version = when (val s = matcher.group(2)) {
                        null -> 0L
                        "*" -> -1L
                        else -> s.toLongOrNull() ?: run {
                            Log.e("FeatureMgr", "Malformed feature version: $s")
                            0L
                        }
                    }

                    Log.d(TAG, "Feature ${matcher.group(1)}: $version")
                    list.add(FeatureDescriptor.Builder()
                        .featureName(matcher.group(1))
                        .featureVersion(version)
                        .build())
                }
            }

            featureList = if (list.isEmpty()) null else ModuleManager.FeatureList.fromDescriptors(list)
        }
    }

    override fun onResume() {
        LemonTracer.trace(TAG, "onResume") {
            super.onResume()

            if (isFinished) {
                (getContainerActivity() as IChimeraActivityProxy?)?.clearFeatureRequest()
                Log.d(TAG, "isFinished:$isFinished recreate()")
                recreate()
                return@trace
            }

            val hasFeatureRequest = (getContainerActivity() as IChimeraActivityProxy?)?.hasFeatureRequest() == true
            val featureList = this.featureList
            val requiresExtractedAsset = getIntent()?.getStringExtra("chimera.requiresExtractedAsset")

            if (featureList == null) {
                if (hasFeatureRequest) {
                    if (requiresExtractedAsset != null) {
                        val intent = Intent("com.google.android.chimera.container.EXTRACT_MODULE_WITH_UI")
                            .putExtra("asset_name", requiresExtractedAsset)
                            .putExtras(getIntent() ?: Intent())

                        startActivityForResult(intent, 2)
                        return@trace
                    }
                }

                val intent = featureResult?.let { result ->
                    Intent().apply { result.addToIntent(this) }
                }

                finishWithResult(intent)
                return@trace
            }

            val featureState = ModuleManager.get(this).checkFeaturesAreAvailable(featureList)
            if (featureState == ModuleManager.FEATURE_CHECK_SUCCESS) {
                (getContainerActivity() as IChimeraActivityProxy?)?.clearFeatureRequest()
                Log.d(TAG, "FEATURE_CHECK_SUCCESS recreate()")
                recreate()
                return@trace
            }

            if (hasFeatureRequest && (featureState == ModuleManager.FEATURE_CHECK_UNKNOWN_FEATURE ||
                        featureState == ModuleManager.FEATURE_CHECK_UPDATE_REQUIRED)) {
                // gms-MLkit: in GMS this targets "com.google.android.gms"; here the
                // download handler lives in our own host app, so target our package
                // (the host published itself via AppContext at startup).
                val intent = Intent("com.google.android.chimera.container.REQUEST_FEATURES_WITH_UI")
                    .setPackage(com.google.android.gms.common.app.AppContext.get().packageName)
                    .putExtra("chimera.FEATURE_LIST", featureList.getProtoBytes())
                    .putExtras(getIntent() ?: Intent())

                Log.d(TAG, "Requesting features with UI startActivityForResult $intent ${android.util.Base64.encodeToString(featureList.getProtoBytes(), 11)}")
                startActivityForResult(intent, 1)
                return@trace
            }

            if (hasFeatureRequest && requiresExtractedAsset != null) {
                val intent = Intent("com.google.android.chimera.container.EXTRACT_MODULE_WITH_UI")
                    .putExtra("asset_name", requiresExtractedAsset)
                    .putExtras(getIntent() ?: Intent())

                startActivityForResult(intent, 2)
                return@trace
            }

            featureResult?.let { result ->
                Intent().also { intent ->
                    result.addToIntent(intent)
                    finishWithResult(intent)
                }
            } ?: finishWithResult(null)
            return@trace
        }
    }

}