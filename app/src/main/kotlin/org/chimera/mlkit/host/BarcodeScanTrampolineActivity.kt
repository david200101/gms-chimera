package org.chimera.mlkit.host

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.util.Log
import android.widget.Toast

class BarcodeScanTrampolineActivity : Activity() {

    private val REQUEST_CAMERA = 4002
    private val proxyClassName = "com.google.android.gms.mlkit.barcode.ui.PlatformBarcodeScanningActivityProxy"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            forwardToProxy()
        } else {
            requestPermissions(arrayOf(Manifest.permission.CAMERA), REQUEST_CAMERA)
        }
    }

    private fun forwardToProxy() {
        try {
            startActivity(Intent(intent).setClassName(this, proxyClassName))
        } catch (e: Exception) {
            Log.w("BarcodeScanTrampoline", "forward to barcode proxy failed", e)
            Toast.makeText(this, "Failed to launch barcode scanner: $e", Toast.LENGTH_SHORT).show()
        }
        finish()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQUEST_CAMERA) return
        if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            forwardToProxy()
        } else {
            Toast.makeText(this, "Camera permission denied — the scanner needs the camera", Toast.LENGTH_SHORT).show()
            finish()
        }
    }
}
