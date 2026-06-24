package com.google.android.chimera.component

import android.content.Context
import com.google.android.chimera.GmsContextWrapper
import com.google.android.chimera.trace.LemonTracer


private const val TAG = "GmsActivityProxy"
open class GmsActivityProxy: ChimeraActivityProxy() {

    override fun createContextWrapper(proxy: Any?, context: Context): Context {
        LemonTracer.trace(TAG, "createContextWrapper") {
            return GmsContextWrapper(context)
        }
    }
}