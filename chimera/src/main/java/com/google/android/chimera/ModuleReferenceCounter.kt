package com.google.android.chimera

interface ModuleReferenceCounter {
    fun acquireReference()
    fun releaseReference()
}
