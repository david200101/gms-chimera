package com.google.android.chimera.config

import android.util.Log
import java.io.IOException

object FeatureCheckUtils {
    private const val TAG = "FeatureCheckUtils"

    private fun validateFeatureList(featuresMessage: FeaturesMessage): Int {


        for (fd in featuresMessage.features) {
            Log.d("FeatureCheck", "Checking feature: ${fd.featureName}, version: ${fd.featureVersion}")

            val featureConfig = ChimeraConfigManager.featureConfigByKey(fd.featureName)
            if (featureConfig == null) {
                Log.w("FeatureCheck", "Feature not found in config: ${fd.featureName}")
                return ModuleManager.FEATURE_CHECK_UPDATE_REQUIRED
            }

            if (featureConfig.featureVersion == null || featureConfig.featureVersion < 0) {
                Log.w("FeatureCheck", "Unknown feature version for: ${fd.featureName}")
                return ModuleManager.FEATURE_CHECK_UNKNOWN_FEATURE
            }

            // 如果需要判断更新逻辑，可以在这里加
            // if (featureConfig.featureVersion < fd.version) {
            //     Log.i("FeatureCheck", "Feature needs update: ${fd.featureName}")
            //     return ModuleManager.FEATURE_CHECK_UPDATE_REQUIRED
            // }

            Log.d("FeatureCheck", "Feature check passed: ${fd.featureName}")
        }

        Log.d("FeatureCheck", "All features checked successfully")
        return ModuleManager.FEATURE_CHECK_SUCCESS
    }


    fun checkFeatureListProto(bytes: ByteArray): Int {
        val features = try {
            FeaturesMessage.ADAPTER.decode(bytes)
        } catch (e: IOException) {
            Log.d(TAG, "Failed to parse FeatureList proto: ${e.message}")
            return ModuleManager.FEATURE_CHECK_ERROR
        }

        return validateFeatureList(features)
    }
}