package org.chimera.mlkit.host

import android.app.Activity
import android.os.Build
import android.view.View
import android.view.WindowInsets

fun Activity.postIfAlive(block: () -> Unit) {
    runOnUiThread { if (!isFinishing && !isDestroyed) block() }
}

fun View.applyTopSystemBarInset() {
    setOnApplyWindowInsetsListener { v, insets ->
        val top = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R)
            insets.getInsets(WindowInsets.Type.systemBars()).top
        else @Suppress("DEPRECATION") insets.systemWindowInsetTop
        v.setPadding(0, top, 0, 0)
        insets
    }
}
