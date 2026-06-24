package com.google.android.finsky.zapp

import android.accounts.Account
import android.content.Context
import android.util.Log
import androidx.core.content.pm.PackageInfoCompat
import com.android.vending.buildRequestHeaders
import com.google.android.finsky.DeviceSyncInfo
import com.google.android.finsky.PlayModuleDeliveryRequest
import com.google.android.finsky.PlayModuleDeliveryResponse
import com.google.android.finsky.SyncResponse
import com.google.android.finsky.playmoduleInfo
import org.chimera.gms.common.Constants
import org.chimera.vending.billing.core.HttpClient

data class RequestedModule(val moduleName: String, val moduleVersionCode: String)

data class DeliveredFile(
    val name: String,
    val size: Long,
    val sha256: String?,
    val downloadUrl: String?,
    val versionCode: Long,
    val versionCodeStr: String?,
)

enum class DeliveryStatus { SUCCESS, SIGN_IN_REQUIRED, ERROR }

data class ModuleDeliveryResult(val status: DeliveryStatus, val files: List<DeliveredFile>)

class PlayModuleManager(private val context: Context) {
    private val TAG = "PlayModuleManager"

    private val deliveryUrl = "https://play-fe.googleapis.com/fdfe/moduleDelivery"

    suspend fun playModuleFlow(
        callingPackage: String,
        modules: List<RequestedModule>,
        httpClient: HttpClient,

        patchFormats: List<Long> = listOf(1, 2, 3, 5),
        compressionFormats: List<Long> = listOf(2, 1),
    ): ModuleDeliveryResult {
        var auth = AuthDataProvider.getAuthData(context)
            ?: return ModuleDeliveryResult(DeliveryStatus.SIGN_IN_REQUIRED, emptyList())

        val moduleInfos = modules.map {
            playmoduleInfo.Builder()
                .moduleName(it.moduleName)
                .moduleVersionCode(it.moduleVersionCode)
                .build()
        }

        val appVersionCode = try {
            PackageInfoCompat.getLongVersionCode(context.packageManager.getPackageInfo(callingPackage, 0)).toInt()
        } catch (e: Exception) {
            Constants.GMS_VERSION_CODE
        }

        val payload = PlayModuleDeliveryRequest.Builder()
            .packageName(callingPackage)
            .versionCode(appVersionCode)
            .modules(moduleInfos)
            .patchFormats(patchFormats)
            .compressionFormats(compressionFormats)
            .enabled(true)
            .build()
        Log.d(TAG, "moduleDelivery request -> $payload")

        var lastError: Exception? = null
        for (attempt in 0..1) {

            syncDeviceInfo(httpClient, auth.email, auth.authToken, auth.androidId)

            val response = try {
                httpClient.post(
                    url = deliveryUrl,
                    headers = buildRequestHeaders(auth.authToken, auth.androidId),
                    payload = payload,
                    adapter = PlayModuleDeliveryResponse.ADAPTER,
                )
            } catch (e: Exception) {
                lastError = e
                Log.e(TAG, "moduleDelivery request failed (attempt ${attempt + 1})", e)
                if (attempt == 0) {
                    val refreshed = AuthDataProvider.refresh(context)
                    if (refreshed != null) {
                        auth = refreshed
                        continue
                    }
                }
                return ModuleDeliveryResult(DeliveryStatus.ERROR, emptyList())
            }
            Log.d(TAG, "moduleDelivery response -> $response")

            val files = response.file_group?.module?.files?.mapNotNull { file ->
                val name = file.file_name ?: return@mapNotNull null
                DeliveredFile(
                    name = name,
                    size = file.file_size?.toLong() ?: 0L,
                    sha256 = file.file_hash,
                    downloadUrl = file.download_url,
                    versionCode = file.version_code ?: 0L,
                    versionCodeStr = file.version_code_str,
                )
            } ?: emptyList()

            return ModuleDeliveryResult(DeliveryStatus.SUCCESS, files)
        }
        Log.e(TAG, "moduleDelivery failed after token refresh", lastError)
        return ModuleDeliveryResult(DeliveryStatus.ERROR, emptyList())
    }

    private val syncUrl = "https://play-fe.googleapis.com/fdfe/sync"
    private val SYNC_INTERVAL = 24 * 60 * 60 * 1000L

    private suspend fun syncDeviceInfo(httpClient: HttpClient, email: String, authToken: String, androidId: Long) {
        val prefs = context.getSharedPreferences("device_sync", Context.MODE_PRIVATE)
        val last = prefs.getLong("${email}_last", 0)
        if (last > System.currentTimeMillis() - SYNC_INTERVAL) {
            Log.d(TAG, "syncDeviceInfo: skipped (synced within 24h)")
            return
        }
        try {
            val account = Account(email, "com.google")
            httpClient.post(
                url = syncUrl,
                headers = buildRequestHeaders(authToken, androidId),
                payload = DeviceSyncInfo.buildSyncRequest(context, androidId, account),
                adapter = SyncResponse.ADAPTER,
            )
            prefs.edit().putLong("${email}_last", System.currentTimeMillis()).apply()
            Log.d(TAG, "syncDeviceInfo: sync success")
        } catch (e: Exception) {
            Log.w(TAG, "syncDeviceInfo: sync failed", e)
        }
    }
}
