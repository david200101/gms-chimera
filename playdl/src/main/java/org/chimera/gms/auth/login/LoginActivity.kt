package org.chimera.gms.auth.login

import android.annotation.SuppressLint
import android.app.Activity
import android.net.Uri
import android.os.Build.VERSION.SDK_INT
import android.os.Bundle
import android.util.Log
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast
import org.json.JSONArray
import org.chimera.gms.auth.AccountStore
import org.chimera.gms.auth.AuthRequest
import org.chimera.gms.checkin.CheckinManager
import org.chimera.gms.checkin.LastCheckinInfo
import org.chimera.gms.common.Constants
import org.chimera.gms.profile.Build
import org.chimera.gms.profile.ProfileManager
import java.util.Locale

class LoginActivity : Activity() {
    companion object {
        private const val TAG = "GmsAuthLogin"
        private const val EMBEDDED_SETUP_URL = "https://accounts.google.com/EmbeddedSetup"
        private const val PROGRAMMATIC_AUTH_URL = "https://accounts.google.com/o/oauth2/programmatic_auth"
        private const val GOOGLE_SUITE_URL = "https://accounts.google.com/signin/continue"
        private const val MAGIC_USER_AGENT = " MinuteMaid"
        private const val COOKIE_OAUTH_TOKEN = "oauth_token"
    }

    private lateinit var webView: WebView
    private var finished = false

    @SuppressLint("SetJavaScriptEnabled", "AddJavascriptInterface")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ProfileManager.ensureInitialized(this)

        webView = WebView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        setContentView(webView)

        prepareWebViewSettings(webView.settings)
        webView.addJavascriptInterface(JsBridge(), "mm")
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true)

        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, url: String?) {
                val uri = Uri.parse(view.url ?: return)
                if ("close" == uri.fragment) closeWeb(false)
                if (url != null && url.startsWith(GOOGLE_SUITE_URL)) closeWeb(false)
                if (url != null && url.startsWith(PROGRAMMATIC_AUTH_URL)) closeWeb(true)
            }
        }

        CookieManager.getInstance().removeAllCookies { loadLoginPage() }
    }

    private fun toast(message: String) {
        runOnUiThread { Toast.makeText(this, message, Toast.LENGTH_SHORT).show() }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun prepareWebViewSettings(settings: WebSettings) {
        settings.userAgentString = Build.generateWebViewUserAgentString(settings.userAgentString) + MAGIC_USER_AGENT
        settings.javaScriptEnabled = true
        settings.setSupportMultipleWindows(false)
        settings.saveFormData = false
        settings.allowFileAccess = false
        settings.databaseEnabled = false
        settings.setNeedInitialFocus(false)
        settings.useWideViewPort = false
        settings.setSupportZoom(false)
        settings.javaScriptCanOpenWindowsAutomatically = false
    }

    private fun loadLoginPage() {
        val locale = Locale.getDefault()
        val url = Uri.parse(EMBEDDED_SETUP_URL).buildUpon()
            .appendQueryParameter("source", "android")
            .appendQueryParameter("xoauth_display_name", "Android Device")
            .appendQueryParameter("lang", locale.language)
            .appendQueryParameter("cc", locale.country.lowercase(Locale.US))
            .appendQueryParameter("langCountry", locale.toString().lowercase(Locale.US))
            .appendQueryParameter("hl", locale.toString().replace("_", "-"))
            .appendQueryParameter("tmpl", "new_account")
            .build().toString()
        webView.loadUrl(url)
    }

    private fun closeWeb(programmaticAuth: Boolean) {
        if (finished) return
        val cookies = CookieManager.getInstance().getCookie(
            if (programmaticAuth) PROGRAMMATIC_AUTH_URL else EMBEDDED_SETUP_URL
        ) ?: return showError("Failed to obtain sign-in cookie")
        val oauthToken = cookies.split(";")
            .firstOrNull { it.trim().startsWith("$COOKIE_OAUTH_TOKEN=") }
            ?.substringAfter("=")
        if (oauthToken.isNullOrEmpty()) return showError("oauth_token not found")
        retrieveMasterToken(oauthToken)
    }

    private fun retrieveMasterToken(oauthToken: String) {
        finished = true
        Thread {
            try {
                val request = AuthRequest()
                    .fromContext(this)
                    .appIsGms()
                    .callerIsGms()
                    .service("ac2dm")
                    .token(oauthToken)
                    .addAccount()
                    .getAccountId()
                    .droidguardResults("null")
                request.isAccessToken = true
                val response = request.getResponse()
                val email = response.email
                val masterToken = response.token
                if (email.isNullOrEmpty() || masterToken.isNullOrEmpty()) {
                    runOnUiThread { showError("Sign-in failed: server did not return a master token") }
                    finished = false
                    return@Thread
                }
                AccountStore.save(this, email, masterToken, response.accountId)
                Log.d(TAG, "Registering device (checkin)…")
                try {
                    CheckinManager.checkin(this, force = true)
                } catch (e: Exception) {
                    Log.w(TAG, "Checkin after login failed (continuing)", e)
                }
                Log.d(TAG, "Login complete: $email, androidId=${LastCheckinInfo.read(this).androidId}")
                setResult(RESULT_OK)

                runOnUiThread { finish() }
            } catch (e: Exception) {
                Log.w(TAG, "retrieveMasterToken failed", e)
                runOnUiThread { showError("Sign-in failed: $e") }
                finished = false
            }
        }.start()
    }

    private fun showError(message: String) {
        toast("✗ $message")
    }

    override fun onBackPressed() {
        setResult(RESULT_CANCELED)
        super.onBackPressed()
    }

    private inner class JsBridge {
        @JavascriptInterface fun showView() {  }
        @JavascriptInterface fun closeView() { closeWeb(false) }
        @JavascriptInterface fun skipLogin() { runOnUiThread { setResult(RESULT_CANCELED); finish() } }
        @JavascriptInterface fun getAccounts(): String {
            val json = JSONArray()
            AccountStore.getEmail(this@LoginActivity)?.let { json.put(it) }
            return json.toString()
        }
        @JavascriptInterface fun getAndroidId(): String? {
            val androidId = LastCheckinInfo.read(this@LoginActivity).androidId
            return if (androidId == 0L || androidId == -1L) null else java.lang.Long.toHexString(androidId)
        }
        @JavascriptInterface fun getAuthModuleVersionCode(): Int = Constants.GMS_VERSION_CODE
        @JavascriptInterface fun getPlayServicesVersionCode(): Int = Constants.GMS_VERSION_CODE
        @JavascriptInterface fun getBuildVersionSdk(): Int = Build.VERSION.SDK_INT
        @JavascriptInterface fun log(tag: String?, msg: String?) { Log.d(TAG, "JS log: $tag $msg") }
    }
}
