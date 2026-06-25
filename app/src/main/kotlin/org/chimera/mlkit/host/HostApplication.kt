package org.chimera.mlkit.host

import android.app.Application
import android.util.Log
import com.google.android.chimera.config.ChimeraModuleBootstrap
import com.google.android.gms.common.app.AppContext

class HostApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        AppContext.init(this)

        Thread {
            try {
                ChimeraModuleBootstrap.ensureInitialized(this)
            } catch (e: Exception) {
                Log.w("HostApplication", "Chimera bootstrap failed (continuing)", e)
            }
        }.start()
    }
}
