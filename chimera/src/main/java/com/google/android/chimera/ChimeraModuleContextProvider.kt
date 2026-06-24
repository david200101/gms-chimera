package com.google.android.chimera

import android.content.Context

interface ChimeraModuleContextProvider {

    fun createContextWrapper(proxy: Any?, baseContext: Context): Context

    fun createModuleContext(module: Any?, moduleClass: Class<*>?, baseContext: Context): Context

    fun setProxyWrapper(proxy: Any?, context: Context)

    fun setProxyWrapper(moduleName: String?, proxy: Any?, context: Context)
}
