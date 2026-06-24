package com.google.android.gms.common.app

class GCoreApplicationContext private constructor() : BaseApplicationContext(null) {

    companion object {
        val instance: GCoreApplicationContext by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
            GCoreApplicationContext()
        }
    }
}
