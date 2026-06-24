package org.chimera.gms.checkin

import android.content.Context
import org.chimera.gms.checkin.DeviceStore.androidId
import org.chimera.gms.checkin.DeviceStore.deviceDataVersionInfo
import org.chimera.gms.checkin.DeviceStore.digest
import org.chimera.gms.checkin.DeviceStore.lastCheckin
import org.chimera.gms.checkin.DeviceStore.securityToken
import org.chimera.gms.checkin.DeviceStore.versionInfo

data class LastCheckinInfo(
    @JvmField val lastCheckin: Long = 0,
    @JvmField val androidId: Long = 0,
    @JvmField val securityToken: Long = 0,
    @JvmField val digest: String = DeviceStore.INITIAL_DIGEST,
    @JvmField val versionInfo: String = "",
    @JvmField val deviceDataVersionInfo: String = "",
) {
    fun getAndroidId(): Long = androidId
    fun getSecurityToken(): Long = securityToken

    fun write(context: Context): LastCheckinInfo {
        context.androidId = androidId
        context.securityToken = securityToken
        context.digest = digest
        context.lastCheckin = lastCheckin
        context.versionInfo = versionInfo
        context.deviceDataVersionInfo = deviceDataVersionInfo
        return this
    }

    companion object {
        @JvmStatic
        fun read(context: Context): LastCheckinInfo = LastCheckinInfo(
            lastCheckin = context.lastCheckin,
            androidId = context.androidId,
            securityToken = context.securityToken,
            digest = context.digest,
            versionInfo = context.versionInfo,
            deviceDataVersionInfo = context.deviceDataVersionInfo,
        )
    }
}
