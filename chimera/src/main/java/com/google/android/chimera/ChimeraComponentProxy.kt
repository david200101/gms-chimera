package com.google.android.chimera

import android.content.Context
import com.google.android.chimera.trace.LemonTracer

class ChimeraComponentProxy {
    companion object {

        @JvmStatic
        fun bindComponentProxy(provider: ChimeraModuleContextProvider, obj: Any, callback: ChimeraProxyCallback, context: Context) {
            LemonTracer.trace("ChimeraServiceProxyResolver", "initializeProxy ${context.classLoader}") {
                val moduleContext = provider.createModuleContext(obj, callback.javaClass, context)
                callback.setProxyCallbacks(obj, moduleContext)
                provider.setProxyWrapper(callback, moduleContext)
            }
        }
    }
}
