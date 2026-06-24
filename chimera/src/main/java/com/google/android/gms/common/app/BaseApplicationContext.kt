package com.google.android.gms.common.app

import android.content.Context
import android.content.ContextWrapper
import androidx.annotation.Keep
import java.util.concurrent.ConcurrentMap

@Keep
abstract class BaseApplicationContext: ContextWrapper {
    companion object {
        private const val APP_CONTEXT_ATTRIBUTION_TAG = "apkappcontext"
        private const val TAG = "BaseAppContext"
    }

    private var baseContext: Context?
    private val cronetEngineLock = Any()
    private val cronetEngineLockHttp1Only: Any? = null
    private var globalGmsState: BaseApplicationContext?
    private var inSafeBoot = false

    private val lazyCronetEngineLock = Any()
    private val lazyCronetEngineLockHttp1Only = Any()
    private lateinit var lockMap: Map<String, ConcurrentMap<String, Function<Any>>>

    constructor(base: Context?): this(base, null)

    constructor(context: Context?, baseApplicationContext: BaseApplicationContext?) : super(context) {
        inSafeBoot = false
        baseContext = context
        globalGmsState = baseApplicationContext
        lockMap = baseApplicationContext?.lockMap ?: HashMap()
    }

    public override fun attachBaseContext(base: Context?) {
        super.attachBaseContext(base)
        this.baseContext = base
    }

    override fun createAttributionContext(attributionTag: String?): Context {
        return ApplicationContextWrapper(this, super.createAttributionContext(attributionTag))
    }

    override fun createDeviceProtectedStorageContext(): Context {
        return ApplicationContextWrapper(this, super.createDeviceProtectedStorageContext())
    }

    fun getApplicationVersionCode(): Int {
        return 253434029
    }

    fun getApplicationVersionName(): String {
        return "25.34.34 (190400-{{cl}})"
    }

    override fun getBaseContext(): Context? {
        return baseContext
    }

    protected fun getGlobalState(): BaseApplicationContext? {
        return this.globalGmsState
    }



    fun getInSafeBoot(): Boolean {
        return this.inSafeBoot
    }


    fun setInSafeBoot() {
        this.inSafeBoot = true
    }

    fun watchForLeaks(object0: Any?) {
    }

    class ApplicationContextWrapper(private val originalContext: Context, base: Context) :
        ContextWrapper(base) {
        override fun getApplicationContext(): Context {
            return originalContext
        }

        override fun createAttributionContext(attributionTag: String?): Context {
            return ApplicationContextWrapper(originalContext, super.createAttributionContext(attributionTag))
        }

        override fun createDeviceProtectedStorageContext(): Context {
            return ApplicationContextWrapper(originalContext, super.createDeviceProtectedStorageContext())
        }
    }
}