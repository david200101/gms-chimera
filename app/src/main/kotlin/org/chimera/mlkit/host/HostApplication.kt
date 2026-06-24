package org.chimera.mlkit.host

import android.app.Application
import android.util.Log
import com.google.android.chimera.config.ChimeraModuleBootstrap
import com.google.android.gms.common.app.AppContext

/**
 * The "container" application. In GMS this role is played by GmsApplication;
 * the Chimera kernel reaches the host process exclusively through
 * [AppContext]/GCoreApplicationContext, so all the host has to do is publish
 * itself there. [ChimeraModuleBootstrap.ensureInitialized] is also invoked
 * lazily from every proxy's attachBaseContext(), so calling it here is only an
 * eager warm-up (it scans the chimera module dir and registers found APKs).
 */
class HostApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        AppContext.init(this)
        try {
            ChimeraModuleBootstrap.ensureInitialized(this)
        } catch (e: Exception) {
            Log.w("HostApplication", "Chimera bootstrap failed (continuing)", e)
        }
    }
}
