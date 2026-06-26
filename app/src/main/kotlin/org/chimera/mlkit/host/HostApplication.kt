package org.chimera.mlkit.host

import android.app.Application
import android.util.Log
import com.google.android.chimera.config.ChimeraModuleBootstrap
import com.google.android.gms.common.app.AppContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class HostApplication : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        AppContext.init(this)
        appScope.launch {
            try {
                ChimeraModuleBootstrap.ensureInitialized(this@HostApplication)
            } catch (e: Exception) {
                Log.w("HostApplication", "Chimera bootstrap failed (continuing)", e)
            }
        }
    }
}
