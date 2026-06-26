package org.chimera.mlkit.host

import android.app.Activity
import android.view.View
import android.view.WindowInsets

fun Activity.postIfAlive(block: () -> Unit) {
    runOnUiThread { if (!isFinishing && !isDestroyed) block() }
}

fun View.applyTopSystemBarInset() {
    setOnApplyWindowInsetsListener { v, insets ->
        v.setPadding(0, insets.getInsets(WindowInsets.Type.systemBars()).top, 0, 0)
        insets
    }
}
