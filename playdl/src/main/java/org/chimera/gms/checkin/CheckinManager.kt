package org.chimera.gms.checkin

import android.content.Context
import android.util.Log
import org.chimera.gms.auth.AccountStore
import org.chimera.gms.auth.AuthRequest
import org.chimera.gms.checkin.DeviceStore.androidId
import org.chimera.gms.checkin.DeviceStore.digest
import org.chimera.gms.profile.Build
import org.chimera.gms.profile.ProfileManager
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.TimeZone
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

object CheckinManager {
    private const val TAG = "CheckinManager"
    private const val CHECKIN_URL = "https://android.clients.google.com/checkin"
    private const val USER_AGENT = "Android-Checkin/2.0 (%s %s); gzip"

    @JvmStatic
    @Synchronized
    fun checkin(context: Context, force: Boolean = false): LastCheckinInfo {
        ProfileManager.ensureInitialized(context)

        if (!force && DeviceStore.isCheckedIn(context)) {
            Log.d(TAG, "Already checked in (androidId=${context.androidId}); skipping")
            return LastCheckinInfo.read(context)
        }

        val email = AccountStore.getEmail(context)
        val masterToken = AccountStore.getMasterToken(context)
        val accountCookie: List<String> = if (!email.isNullOrEmpty() && !masterToken.isNullOrEmpty()) {
            val ac2dmToken = AuthRequest()
                .fromContext(context)
                .appIsGms()
                .callerIsGms()
                .service("ac2dm")
                .email(email)
                .token(masterToken)
                .addAccount()
                .getAccountId()
                .getResponse()
                .auth
            if (!ac2dmToken.isNullOrEmpty()) listOf("[$email]", ac2dmToken) else listOf("")
        } else {
            listOf("")
        }

        val current = LastCheckinInfo.read(context)
        val request = buildRequest(context, accountCookie, current)
        val response = postCheckin(request)

        val info = LastCheckinInfo(
            lastCheckin = response.timeMs ?: System.currentTimeMillis(),
            androidId = response.androidId ?: current.androidId,
            securityToken = response.securityToken ?: current.securityToken,
            digest = response.digest ?: current.digest,
            versionInfo = response.versionInfo ?: "",
            deviceDataVersionInfo = response.deviceDataVersionInfo ?: "",
        ).write(context)
        Log.d(TAG, "Checkin complete: androidId=${info.androidId}")
        return info
    }

    private fun buildRequest(
        context: Context,
        accountCookie: List<String>,
        current: LastCheckinInfo,
    ): CheckinRequest {
        val build = CheckinRequest.Checkin.Build.Builder()
            .fingerprint(Build.FINGERPRINT)
            .hardware(Build.HARDWARE)
            .brand(Build.BRAND)
            .radio(Build.RADIO)
            .bootloader(Build.BOOTLOADER)
            .clientId("android-google")
            .time(Build.TIME / 1000L)
            .packageVersionCode(org.chimera.gms.common.Constants.GMS_VERSION_CODE)
            .device(Build.DEVICE)
            .sdkVersion(Build.VERSION.SDK_INT)
            .model(Build.MODEL)
            .manufacturer(Build.MANUFACTURER)
            .product(Build.PRODUCT)
            .otaInstalled(false)
            .build()

        val checkinBuilder = CheckinRequest.Checkin.Builder()
            .buildData(build)
            .lastCheckinMs(current.lastCheckin)
            .cellOperator("")
            .simOperator("")
            .roaming("WIFI::")
            .userNumber(0)
        if (current.androidId == 0L) {
            checkinBuilder.event(
                listOf(
                    CheckinRequest.Checkin.Event.Builder()
                        .tag("event_log_start")
                        .timeMs(System.currentTimeMillis())
                        .build()
                )
            )
        }

        return CheckinRequest.Builder()
            .androidId(current.androidId)
            .digest(current.digest)
            .checkin(checkinBuilder.build())
            .locale(Locale.getDefault().toString())
            .timeZone(TimeZone.getDefault().id)
            .version(3)
            .fragment(if (current.androidId == 0L) 0 else 1)
            .accountCookie(accountCookie)
            .apply { if (current.securityToken != 0L) securityToken(current.securityToken) }
            .build()
    }

    private fun postCheckin(request: CheckinRequest): CheckinResponse {
        val conn = URL(CHECKIN_URL).openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.doInput = true
        conn.doOutput = true
        conn.setRequestProperty("Content-Type", "application/x-protobuffer")
        conn.setRequestProperty("Content-Encoding", "gzip")
        conn.setRequestProperty("Accept-Encoding", "gzip")
        conn.setRequestProperty("User-Agent", String.format(USER_AGENT, Build.DEVICE, Build.ID))

        conn.outputStream.use { os ->
            GZIPOutputStream(os).use { it.write(request.encode()) }
        }

        if (conn.responseCode != 200) {
            val err = runCatching { conn.errorStream?.readBytes()?.toString(Charsets.UTF_8) }.getOrNull()
            throw java.io.IOException("Checkin failed: HTTP ${conn.responseCode} $err")
        }

        val gzipped = conn.contentEncoding?.contains("gzip", ignoreCase = true) == true
        val bytes = (if (gzipped) GZIPInputStream(conn.inputStream) else conn.inputStream).use { it.readBytes() }
        return CheckinResponse.ADAPTER.decode(bytes)
    }
}
