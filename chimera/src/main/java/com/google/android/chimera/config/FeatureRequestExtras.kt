package com.google.android.chimera

import android.content.Intent
import android.os.Bundle
import com.google.android.chimera.annotation.ChimeraApiVersion

@ChimeraApiVersion(added = 107L)
class FeatureRequestExtras {
    companion object {
        const val DOWNLOAD_RESULT_ERROR = 1
        const val DOWNLOAD_RESULT_FAILURE = 2
        const val DOWNLOAD_RESULT_OFFLINE = 4
        const val DOWNLOAD_RESULT_TIMEOUT = 3
        const val DOWNLOAD_RESULT_USER_CANCELED = 5
    }

    @ChimeraApiVersion(added = 107L)
    @Retention(AnnotationRetention.SOURCE)
    annotation class DownloadResult

    class RequestBuilder {
        private var sessionId: String? = null

        private fun createBundle(): Bundle {
            val bundle = Bundle(2)
            bundle.putString("session_id", sessionId)
            return bundle
        }

        fun addToBundle(bundle: Bundle) {
            bundle.putBundle("chimera.feature_request_bundle", createBundle())
        }

        fun addToIntent(intent: Intent) {
            intent.putExtra("chimera.feature_request_bundle", createBundle())
        }

        fun setSessionId(sessionId: String): RequestBuilder {
            this.sessionId = sessionId
            return this
        }
    }

    class RequestReader(intent: Intent) {
        private val bundle: Bundle? = intent.getBundleExtra("chimera.feature_request_bundle")

        fun getSessionId(): String? {
            return bundle?.getString("session_id")
        }

        fun hasFeatureRequest(): Boolean {
            return bundle != null
        }
    }

    class ResultBuilder {
        private var downloadStatus: Int = 0
        private var moduleDownloadActivityDurationMillis: Long = 0
        private var moduleDownloadActivityForegroundDurationMillis: Long = 0

        fun addToIntent(intent: Intent) {
            val bundle = Bundle().apply {
                putInt("download_status", downloadStatus)
                putLong("module_download_activity_duration_millis", moduleDownloadActivityDurationMillis)
                putLong("module_download_activity_foreground_duration_millis", moduleDownloadActivityForegroundDurationMillis)
            }
            intent.putExtra("chimera.feature_response_bundle", bundle)
        }

        fun setDownloadResult(value: Int) = apply { downloadStatus = value }

        fun setModuleDownloadActivityDurationMillis(value: Long) = apply { moduleDownloadActivityDurationMillis = value }

        fun setModuleDownloadActivityForegroundDurationMillis(value: Long) = apply { moduleDownloadActivityForegroundDurationMillis = value }
    }

    class ResultReader private constructor(private val bundle: Bundle) {

        companion object {
            fun fromIntent(intent: Intent?): ResultReader? {
                val bundle = intent?.getBundleExtra("chimera.feature_response_bundle") ?: return null
                return ResultReader(bundle)
            }
        }

        fun getDownloadResultCode(): Int = bundle.getInt("download_status", 1)

        fun getModuleDownloadActivityDurationMillis(): Long = bundle.getLong("module_download_activity_duration_millis", 0L)

        fun getModuleDownloadActivityForegroundDurationMillis(): Long = bundle.getLong("module_download_activity_foreground_duration_millis", 0L)
    }
}
