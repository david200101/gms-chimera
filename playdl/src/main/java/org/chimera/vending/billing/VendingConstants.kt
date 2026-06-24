package org.chimera.vending.billing

import android.net.Uri
import org.chimera.gms.profile.Build

const val VENDING_VERSION_CODE = 83061810L
const val VENDING_VERSION_NAME = "30.6.18-21 [0] [PR] 450795914"

fun getUserAgent(): String {
    return "Android-Finsky/${Uri.encode(VENDING_VERSION_NAME)} (api=3,versionCode=$VENDING_VERSION_CODE,sdk=${Build.VERSION.SDK_INT},device=${Build.DEVICE},hardware=${Build.HARDWARE},product=${Build.PRODUCT},platformVersionRelease=${Build.VERSION.RELEASE},model=${Uri.encode(Build.MODEL)},buildId=${Build.ID},isWideScreen=0,supportedAbis=${Build.SUPPORTED_ABIS.joinToString(";")})"
}
