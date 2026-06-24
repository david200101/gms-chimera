package com.google.android.gms.mlkit.barcode.ui

import androidx.annotation.Keep
import com.google.android.chimera.component.GmsActivityProxy

/**
 * Chimera Activity Proxy for the Code Scanner API (SCAN_QR_CODE).
 * Loads PlatformBarcodeScanningActivity from the dynamic module APK.
 * Shows white reticle corners.
 */
@Keep
class PlatformBarcodeScanningActivityProxy : GmsActivityProxy()
