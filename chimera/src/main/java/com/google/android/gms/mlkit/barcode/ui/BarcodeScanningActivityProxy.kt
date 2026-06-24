package com.google.android.gms.mlkit.barcode.ui

import androidx.annotation.Keep
import com.google.android.chimera.component.GmsActivityProxy

/**
 * Chimera Activity Proxy for the MLKit Barcode Scanner API (ACTION_SCAN_BARCODE).
 * Loads BarcodeScanningActivity from the dynamic module APK.
 * Shows Google four-color reticle corners (blue/yellow/red/green).
 */
@Keep
class BarcodeScanningActivityProxy : GmsActivityProxy()
