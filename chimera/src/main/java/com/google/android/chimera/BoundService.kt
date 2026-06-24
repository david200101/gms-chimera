package com.google.android.chimera

import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ResolveInfo
import android.net.Uri
import android.util.Log
import androidx.annotation.Keep
import com.google.android.chimera.annotation.ChimeraApiVersion
import com.google.android.chimera.config.ChimeraConfigManager
import com.google.android.chimera.config.InvalidConfigException
import org.chimera.common.Constants

@ChimeraApiVersion(added = 0L)
@Keep
open class BoundService: ContextWrapper(null) {

    companion object {
        private const val TAG = "BoundService"

        @JvmStatic
        fun getStartIntent(context: Context, action: String): Intent? {
            Log.d(TAG, "getStartIntent: action: $action context: $context")
            val intent = Intent("com.google.android.chimera.BoundService.START").setData(Uri.fromParts("chimera-action", action, null))
            val prefix = Constants.GMS_PACKAGE_NAME
            try {
                val boundServiceProxy = ChimeraConfigManager.findChimeraBoundService(
                    action.removePrefix(prefix)
                )
                if (boundServiceProxy?.moduleChimeraName == null) {
                    Log.w(TAG, "No bound service route for action: $action")
                    return null
                }
                intent.setClassName(context, "$prefix${boundServiceProxy.moduleChimeraName}")
                Log.d(TAG, "BoundServiceProxy intent: $intent ${intent.data?.getSchemeSpecificPart()}")
                return intent
            } catch (e: IndexOutOfBoundsException) {
                Log.w(TAG, "Possible corrupt config", e);
                return null;
            }
        }
    }

    override fun attachBaseContext(base: Context?) {
        super.attachBaseContext(base)
    }

    fun getBoundService(): BoundService {
        return this
    }
}
