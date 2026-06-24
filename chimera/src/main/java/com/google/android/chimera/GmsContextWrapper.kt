package com.google.android.chimera

import android.annotation.SuppressLint
import android.app.BroadcastOptions
import android.content.BroadcastReceiver
import android.content.ComponentCallbacks
import android.content.ComponentName
import android.content.Context
import android.content.ContextParams
import android.content.ContextWrapper
import android.content.Intent
import android.content.ServiceConnection
import android.content.SharedPreferences
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.UserHandle
import android.view.Display
import androidx.annotation.RequiresApi
import com.google.android.chimera.trace.LemonTracer
import java.util.concurrent.Executor

class GmsContextWrapper(
    private val wrappedContext: Context,
    skipInternalOrImplicitChecks:Boolean = false
): ContextWrapper(wrappedContext) {
    private val TAG = "GmsContextWrapper"

    companion object {
        private fun getDefaultBundle(bundle: Bundle?): Bundle? {
            return if (bundle == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                BroadcastOptions.makeBasic().apply {
                    setShareIdentityEnabled(true)
                }.toBundle()
            } else {
                bundle
            }
        }
    }

    override fun getApplicationContext(): Context {
        return GmsContextWrapper(wrappedContext.applicationContext)
    }

    override fun registerComponentCallbacks(callback: ComponentCallbacks?) {
        super.getApplicationContext().registerComponentCallbacks(callback)
    }

    override fun unregisterComponentCallbacks(callback: ComponentCallbacks?) {
        super.getApplicationContext().unregisterComponentCallbacks(callback)
    }

    override fun getSharedPreferences(name: String?, mode: Int): SharedPreferences {
        return super.getSharedPreferences(name, mode)
    }

    override fun startActivity(intent: Intent?) {
        super.startActivity(intent)
    }

    override fun startActivity(intent: Intent?, options: Bundle?) {
        super.startActivity(intent, options)
    }

    override fun startActivities(intents: Array<out Intent>?) {
        super.startActivities(intents)
    }

    override fun startActivities(intents: Array<out Intent>?, options: Bundle?) {
        super.startActivities(intents, options)
    }

    override fun sendBroadcast(intent: Intent?) {
        LemonTracer.trace(TAG, "sendBroadcast") {
            wrappedContext.sendBroadcast(intent)
        }
    }

    override fun sendBroadcast(intent: Intent?, receiverPermission: String?) {
        LemonTracer.trace(TAG, "sendBroadcast") {
            wrappedContext.sendBroadcast(intent, receiverPermission)
        }
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    override fun sendBroadcast(intent: Intent, receiverPermission: String?, options: Bundle?) {
        LemonTracer.trace(TAG, "sendBroadcast") {
            wrappedContext.sendBroadcast(intent, receiverPermission, getDefaultBundle(options))
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    override fun sendBroadcastWithMultiplePermissions(intent: Intent, receiverPermissions: Array<out String>) {
        LemonTracer.trace(TAG, "sendBroadcast") {
            wrappedContext.sendBroadcastWithMultiplePermissions(intent, receiverPermissions)
        }
    }

    override fun sendOrderedBroadcast(intent: Intent?, receiverPermission: String?) {
        LemonTracer.trace(TAG, "sendOrderedBroadcast") {
            wrappedContext.sendOrderedBroadcast(intent, receiverPermission)
        }
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    override fun sendOrderedBroadcast(intent: Intent, receiverPermission: String?, options: Bundle?) {
        LemonTracer.trace(TAG, "sendOrderedBroadcast") {
            wrappedContext.sendOrderedBroadcast(intent, receiverPermission, options)
        }
    }

    override fun sendOrderedBroadcast(intent: Intent, receiverPermission: String?, resultReceiver: BroadcastReceiver?, scheduler: Handler?, initialCode: Int, initialData: String?, initialExtras: Bundle?) {
        LemonTracer.trace(TAG, "sendOrderedBroadcast") {
            wrappedContext.sendOrderedBroadcast(intent, receiverPermission, resultReceiver, scheduler, initialCode, initialData, initialExtras)
        }
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    override fun sendOrderedBroadcast(intent: Intent, receiverPermission: String?, options: Bundle?, resultReceiver: BroadcastReceiver?, scheduler: Handler?, initialCode: Int, initialData: String?, initialExtras: Bundle?) {
        LemonTracer.trace(TAG, "sendOrderedBroadcast") {
            wrappedContext.sendOrderedBroadcast(intent, receiverPermission, options, resultReceiver, scheduler, initialCode, initialData, initialExtras)
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    override fun sendOrderedBroadcast(intent: Intent, receiverPermission: String?, receiverAppOp: String?, resultReceiver: BroadcastReceiver?, scheduler: Handler?, initialCode: Int, initialData: String?, initialExtras: Bundle?) {
        LemonTracer.trace(TAG, "sendOrderedBroadcast") {
            wrappedContext.sendOrderedBroadcast(intent, receiverPermission, receiverAppOp, resultReceiver, scheduler, initialCode, initialData, initialExtras)
        }
    }

    @SuppressLint("MissingPermission")
    override fun sendBroadcastAsUser(intent: Intent?, user: UserHandle?) {
        LemonTracer.trace(TAG, "sendBroadcast") {
            wrappedContext.sendBroadcastAsUser(intent, user)
        }
    }

    @SuppressLint("MissingPermission")
    override fun sendBroadcastAsUser(intent: Intent?, user: UserHandle?, receiverPermission: String?) {
        LemonTracer.trace(TAG, "sendBroadcast") {
            wrappedContext.sendBroadcastAsUser(intent, user, receiverPermission)
        }
    }

    @SuppressLint("MissingPermission")
    override fun sendOrderedBroadcastAsUser(intent: Intent?, user: UserHandle?, receiverPermission: String?, resultReceiver: BroadcastReceiver?, scheduler: Handler?, initialCode: Int, initialData: String?, initialExtras: Bundle?) {
        LemonTracer.trace(TAG, "sendOrderedBroadcast") {
            wrappedContext.sendOrderedBroadcastAsUser(intent, user, receiverPermission, resultReceiver, scheduler, initialCode, initialData, initialExtras)
        }
    }

    override fun startService(service: Intent?): ComponentName? {
        LemonTracer.trace(TAG, "startService") {
            return wrappedContext.startService(service)
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    override fun startForegroundService(service: Intent?): ComponentName? {
        LemonTracer.trace(TAG, "startForegroundService") {
            return wrappedContext.startForegroundService(service)
        }
    }

    override fun bindService(service: Intent, conn: ServiceConnection, flags: Int): Boolean {
        LemonTracer.trace(TAG, "bindService") {
            return wrappedContext.bindService(service, conn, flags)
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    override fun bindService(service: Intent, flags: Int, executor: Executor, conn: ServiceConnection): Boolean {
        LemonTracer.trace(TAG, "bindService") {
            return wrappedContext.bindService(service, flags, executor, conn)
        }
    }

    override fun createPackageContext(packageName: String?, flags: Int): Context {
        LemonTracer.trace(TAG, "createPackageContext") {
            return wrappedContext.createPackageContext(packageName, flags)
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    override fun createContextForSplit(splitName: String?): Context {
        LemonTracer.trace(TAG, "createPackageContext") {
            return wrappedContext.createContextForSplit(splitName)
        }
    }

    override fun createConfigurationContext(overrideConfiguration: Configuration): Context {
        LemonTracer.trace(TAG, "createConfigurationContext") {
            return wrappedContext.createConfigurationContext(overrideConfiguration)
        }
    }

    override fun createDisplayContext(display: Display): Context {
        LemonTracer.trace(TAG, "createDisplayContext") {
            return wrappedContext.createDisplayContext(display)
        }
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    override fun createDeviceContext(deviceId: Int): Context {
        LemonTracer.trace(TAG, "createDeviceContext") {
            return wrappedContext.createDeviceContext(deviceId)
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    override fun createWindowContext(type: Int, options: Bundle?): Context {
        LemonTracer.trace(TAG, "createWindowContext") {
            return wrappedContext.createWindowContext(type, options)
        }
    }

    @RequiresApi(Build.VERSION_CODES.S)
    override fun createWindowContext(display: Display, type: Int, options: Bundle?): Context {
        LemonTracer.trace(TAG, "createWindowContext") {
            return wrappedContext.createWindowContext(display, type, options)
        }
    }

    @RequiresApi(Build.VERSION_CODES.S)
    override fun createContext(contextParams: ContextParams): Context {
        LemonTracer.trace(TAG, "createContext") {
            return wrappedContext.createContext(contextParams)
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    override fun createAttributionContext(attributionTag: String?): Context {
        LemonTracer.trace(TAG, "createAttributionContext") {
            return wrappedContext.createAttributionContext(attributionTag)
        }
    }

    @RequiresApi(Build.VERSION_CODES.N)
    override fun createDeviceProtectedStorageContext(): Context {
        LemonTracer.trace(TAG, "createDeviceProtectedStorageContext") {
            return wrappedContext.createDeviceProtectedStorageContext()
        }
    }

}
