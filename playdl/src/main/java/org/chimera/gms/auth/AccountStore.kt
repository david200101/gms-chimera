package org.chimera.gms.auth

import android.content.Context

object AccountStore {
    private const val PREFS = "account"
    private const val KEY_EMAIL = "email"
    private const val KEY_MASTER_TOKEN = "master_token"
    private const val KEY_ACCOUNT_ID = "account_id"

    private const val KEY_AUTH_TOKEN = "auth_token"
    private const val KEY_AUTH_EXPIRY = "auth_expiry"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun save(context: Context, email: String, masterToken: String, accountId: String?) {

        prefs(context).edit()
            .putString(KEY_EMAIL, email)
            .putString(KEY_MASTER_TOKEN, masterToken)
            .putString(KEY_ACCOUNT_ID, accountId)
            .remove(KEY_AUTH_TOKEN)
            .remove(KEY_AUTH_EXPIRY)
            .apply()
    }

    fun clear(context: Context) {
        prefs(context).edit().clear().apply()
    }

    fun getEmail(context: Context): String? = prefs(context).getString(KEY_EMAIL, null)

    fun getMasterToken(context: Context): String? = prefs(context).getString(KEY_MASTER_TOKEN, null)

    fun getAccountId(context: Context): String? = prefs(context).getString(KEY_ACCOUNT_ID, null)

    fun isLoggedIn(context: Context): Boolean =
        !getEmail(context).isNullOrEmpty() && !getMasterToken(context).isNullOrEmpty()

    fun saveAuthToken(context: Context, token: String, expiryMillis: Long) {
        prefs(context).edit()
            .putString(KEY_AUTH_TOKEN, token)
            .putLong(KEY_AUTH_EXPIRY, expiryMillis)
            .apply()
    }

    fun getAuthToken(context: Context): String? = prefs(context).getString(KEY_AUTH_TOKEN, null)

    fun getAuthExpiry(context: Context): Long = prefs(context).getLong(KEY_AUTH_EXPIRY, 0L)

    fun clearAuthToken(context: Context) {
        prefs(context).edit().remove(KEY_AUTH_TOKEN).remove(KEY_AUTH_EXPIRY).apply()
    }
}
