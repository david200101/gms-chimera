package com.google.android.finsky.zapp

import android.content.Context
import android.util.Log
import com.android.vending.AUTH_TOKEN_SCOPE
import org.chimera.gms.auth.AccountStore
import org.chimera.gms.auth.AuthRequest
import org.chimera.gms.auth.AuthResponse
import org.chimera.gms.checkin.CheckinManager
import org.chimera.gms.checkin.DeviceStore

data class PlayAuthData(val email: String, val authToken: String, val androidId: Long)

object AuthDataProvider {
    private const val TAG = "AuthDataProvider"
    private const val EXPIRY_MARGIN_MS = 60_000L
    private const val DEFAULT_TTL_MS = 60 * 60 * 1000L

    fun getAuthData(context: Context, forceRefresh: Boolean = false): PlayAuthData? {
        val email = AccountStore.getEmail(context)
        val masterToken = AccountStore.getMasterToken(context)
        if (email.isNullOrEmpty() || masterToken.isNullOrEmpty()) {
            Log.w(TAG, "No signed-in account")
            return null
        }

        val androidId = ensureAndroidId(context)
        if (androidId == 0L) {
            Log.e(TAG, "No androidId available (checkin required)")
            return null
        }

        if (!forceRefresh) {
            val cached = AccountStore.getAuthToken(context)
            val expiry = AccountStore.getAuthExpiry(context)
            if (!cached.isNullOrEmpty() &&
                (expiry == 0L || System.currentTimeMillis() < expiry - EXPIRY_MARGIN_MS)) {
                return PlayAuthData(email, cached, androidId)
            }
        }

        val response = try {
            AuthRequest()
                .fromContext(context)
                .appIsGms()
                .callerIsGms()
                .service(AUTH_TOKEN_SCOPE)
                .email(email)
                .token(masterToken)
                .addAccount()
                .hasPermission(true)
                .getResponse()
        } catch (e: Exception) {
            Log.e(TAG, "Token exchange failed", e)
            return null
        }

        val authToken = response.auth
        if (authToken.isNullOrEmpty()) {
            Log.e(TAG, "Empty service token")
            return null
        }
        AccountStore.saveAuthToken(context, authToken, expiryMillisOf(response))
        return PlayAuthData(email, authToken, androidId)
    }

    fun refresh(context: Context): PlayAuthData? {
        AccountStore.clearAuthToken(context)
        return getAuthData(context, forceRefresh = true)
    }

    private fun ensureAndroidId(context: Context): Long {
        val existing = DeviceStore.androidIdOf(context)
        if (existing != 0L) return existing
        return try {
            CheckinManager.checkin(context, force = true).androidId
        } catch (e: Exception) {
            Log.e(TAG, "Checkin failed", e)
            0L
        }
    }

    private fun expiryMillisOf(response: AuthResponse): Long = when {
        response.expiresInDurationSec > 0 -> System.currentTimeMillis() + response.expiresInDurationSec * 1000L
        response.expiry > 0 -> response.expiry * 1000L
        else -> System.currentTimeMillis() + DEFAULT_TTL_MS
    }
}
