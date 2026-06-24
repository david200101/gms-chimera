package com.google.android.chimera.component

import android.content.Context
import com.google.android.chimera.ModuleContext
import com.google.android.chimera.config.ModuleApkInfo

class ContainerApk(context: Context) : InstalledApk(
    ModuleContext.getModuleContext(context)?.baseContext ?: context,
    1,
    0,
    context.packageName
) {
    private var builder: ModuleApkInfo.Builder? = null

    override fun createModuleApkInfoBuilder(): ModuleApkInfo.Builder? {
        return builder?: super.createModuleApkInfoBuilder()
    }

    override fun toString(): String {
        return "ContainerApk(${appContext.packageName})"
    }
}
