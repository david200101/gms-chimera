package com.google.android.gms.common.app

import android.app.Application
import android.content.Context

class GmsApplication: Application() {
    private val TAG = "GmsApplication"
    val coreApplication = GCoreApplicationContext.instance

    public override fun attachBaseContext(base: Context?) {
        super.attachBaseContext(base)
        coreApplication.attachBaseContext(base)

        AppContext.init(this)
    }
}
