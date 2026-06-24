package com.google.android.chimera

data class ModuleContextRef(
    val moduleName: String?,
    val moduleApiClassname: String,
    val chimeraModuleApk: ChimeraModuleApk,
    val moduleContext: ModuleContext,
    val classLoader: ClassLoader
): ModuleReferenceCounter {
    private var referenceCount: Int = 0
    override fun acquireReference() {
        synchronized(this) {
            referenceCount++
        }
    }

    override fun releaseReference() {
        synchronized(this) {
            referenceCount--
        }
    }
}
