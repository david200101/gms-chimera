package com.google.android.chimera.component

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.res.AssetManager
import android.content.res.Resources
import android.os.Bundle
import android.os.StrictMode
import android.util.Log
import android.view.LayoutInflater
import com.google.android.chimera.ChimeraModuleContextProvider
import com.google.android.chimera.ChimeraModuleLdr
import com.google.android.chimera.ChimeraProxyCallback
import com.google.android.chimera.ChimeraComponentProxy
import com.google.android.chimera.GmsContextWrapper
import com.google.android.chimera.InstanceProvider
import com.google.android.chimera.ModuleContext
import com.google.android.chimera.android.Activity
import com.google.android.chimera.android.IChimeraActivityProxy
import com.google.android.chimera.callbacks.ChimeraFallbackActImpl
import com.google.android.chimera.config.ChimeraConfigManager
import com.google.android.chimera.config.ChimeraModuleBootstrap
import com.google.android.chimera.trace.LemonTracer
import com.google.android.chimera.trace.LemonTracer.log
import com.google.android.chimera.util.ChimeraResource
import com.google.android.chimera.util.ChimeraViewCreator
import android.util.AttributeSet
import android.view.View
import java.lang.reflect.Constructor
import java.lang.reflect.Method

abstract class ChimeraActivityProxy: BaseActivityProxy(), IChimeraActivityProxy, ChimeraModuleContextProvider {
    private val TAG = "ChimeraActivityProxy"
    var hasFeatureRequest = false
    private var isAttachingBaseContext = false
    private var activityImpl: Activity? = null
    private var layoutInflater: LayoutInflater? = null
    private lateinit var containerClassLoader: ClassLoader
    private lateinit var moduleClassLoader: ClassLoader
    private lateinit var currentClassLoader: ClassLoader
    private var hasNonConfigInstance = false

    private fun resolveDynamicComponent(): Boolean {
        return LemonTracer.trace(TAG, "resolveDynamicComponent") {
            val currentClassName = javaClass.name
            val oldPolicy = StrictMode.allowThreadDiskWrites()
            try {
                val route = ChimeraConfigManager.findComponentByComponentName(currentClassName)
                if (route == null) {
                    Log.w(TAG, "Chimera component not found for $currentClassName")
                    return@trace false
                }

                val module = ChimeraConfigManager.findModuleByComponent(currentClassName)
                if (module == null) {
                    Log.w(TAG, "Chimera module not found for $currentClassName")
                    return@trace false
                }
                val moduleVersion = module.moduleVersion.toIntOrNull() ?: 0
                val moduleData = try {
                    ChimeraModuleLdr.loadModule(this, route.moduleId, module.moduleName, moduleVersion)
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to load module for $currentClassName, falling back", e)
                    null
                }
                if (moduleData == null) {
                    Log.w(TAG, "Module not available for $currentClassName, will use fallback")
                    return@trace false
                }

                var method: Method? = null
                var constructor: Constructor<*>? = null
                try {
                    val instanceProviderClass = moduleData.context.classLoader.loadClass("${ChimeraConfigManager.getChimeraPrefix()}${route.moduleChimeraName}")
                        .asSubclass(InstanceProvider::class.java)

                    try {
                        constructor = instanceProviderClass.getConstructor()
                    } catch (_: NoSuchMethodException) {
                        try {
                            method = instanceProviderClass.getDeclaredMethod("provideInstance")
                        } catch (_: NoSuchMethodException) {
                        }
                    }

                    val callback = createInstance(
                        Activity::class.java,
                        constructor,
                        arrayOf(),
                        method
                    ) as? ChimeraProxyCallback ?: return@trace false

                    ChimeraComponentProxy.bindComponentProxy(this, this, callback, moduleData.context)
                    Log.d(TAG, "instanceProviderClass: $instanceProviderClass")
                } catch (e: ClassNotFoundException) {
                    Log.w(TAG, "instanceProviderClass error: $e", e)
                }

                return@trace true
            } finally {
                StrictMode.setThreadPolicy(oldPolicy)
            }
        }
    }

    private fun createInstance(clazz: Class<*>, constructor: Constructor<*>?, arguments: Array<Any?>, method: Method?): Any? {
        val instanceProvider = runCatching {
            constructor?.let {
                constructor.newInstance(*arguments) as InstanceProvider
            } ?: method?.let {
                method.invoke(null, null) as? InstanceProvider
            }
        }.getOrElse {
            Log.w(TAG, "Failed to instantiate: provideInstance() returned null")
            return null
        }

        if (instanceProvider == null) {
            Log.w(TAG, "Failed to instantiate: provideInstance() returned null")
            return null
        }

        return try {
            clazz.cast(instanceProvider.getChimeraImpl())
        } catch (e: ClassCastException) {
            Log.w(TAG, "Failed to cast to $clazz")
            return null
        }
    }

    @SuppressLint("MissingSuperCall")
    override fun onCreate(savedInstanceState: Bundle?) {
        LemonTracer.trace(TAG, "onCreate") {
            if (savedInstanceState == null) {
                hasFeatureRequest = true
            }

            val moduleState = extractModuleState(savedInstanceState)

            setBundleClassLoader(moduleState)
            getChimeraActivity().public_onCreate(moduleState)
        }
    }
    override fun createContextWrapper(proxy: Any?, context: Context): Context {
        LemonTracer.trace(TAG, "createContextWrapper") {
            return GmsContextWrapper(context)
        }
    }

    override fun attachBaseContext(newBase: Context) {
        LemonTracer.trace(TAG, "attachBaseContext") {
            try {
                isAttachingBaseContext = true
                super.attachBaseContext(newBase)
                ChimeraModuleBootstrap.ensureInitialized(newBase)
                if (!resolveDynamicComponent()) {
                    val applicationContext = newBase.applicationContext
                    val moduleContext = ModuleContext(
                        newBase,
                        ModuleContext.createApkApplicationContext(
                            applicationContext,
                            ContainerApk(newBase),
                            null,
                            applicationContext.classLoader,
                            emptyMap()
                        ),
                        "",
                        -1,
                        null,
                        null,
                    )

                    log("initializeProxy from attachBaseContext")
                    ChimeraComponentProxy.bindComponentProxy(this, this, getChimeraFallbackActImpl(), moduleContext)
                }
            } finally {
                isAttachingBaseContext = false
            }
        }
    }

    open fun getChimeraFallbackActImpl(): ChimeraFallbackActImpl {
        return ChimeraFallbackActImpl()
    }

    override fun getChimeraActivity(): Activity {
        return checkNotNull(activityImpl) { "Activity impl has not been set!" }
    }

    override fun clearFeatureRequest() {
        hasFeatureRequest = false
    }

    override fun hasFeatureRequest(): Boolean {
        return hasFeatureRequest
    }

    override fun getTheme(): Resources.Theme {
        return if (isAttachingBaseContext) {
            super.getTheme()
        } else {
            getChimeraActivity().theme
        }
    }

    override fun setTheme(resid: Int) {
        val newResId = findModuleThemeResId(getChimeraActivity(), resid)
        super.setTheme(newResId)
        getChimeraActivity().setTheme(newResId)
    }

    private fun findModuleThemeResId(activity: Activity, resId: Int): Int {
        if (resId == 0) return 0

        var currentResId = resId
        val visited = mutableSetOf<Int>()

        while (!visited.contains(currentResId)) {
            try {
                val moduleResId = ChimeraResource.getResourceId(
                    moduleClassLoader, activity.resources, super.getResources(), currentResId
                )
                if (moduleResId != 0) return moduleResId
            } catch (_: android.content.res.Resources.NotFoundException) {

            }

            visited.add(currentResId)
            currentResId = getThemeFallback(currentResId)
        }

        Log.w(TAG, "Failed to find module theme for container theme: $resId (tried: $visited)")
        return 0
    }

    protected open fun getThemeFallback(themeResId: Int): Int = themeResId

    override fun platform_getReferrer(): android.net.Uri? {
        val referrer = super.platform_getReferrer()
        Log.d(TAG, "platform_getReferrer: $referrer, callingPackage=$callingPackage, callingActivity=$callingActivity")

        if (referrer != null) {
            val host = referrer.host
            Log.d(TAG, "platform_getReferrer: host=$host")
            if (host != null) {
                try {
                    val appInfo = applicationContext.packageManager.getApplicationInfo(host, 0x100000)
                    Log.d(TAG, "platform_getReferrer: getApplicationInfo OK: ${appInfo.packageName}")
                } catch (e: Exception) {
                    Log.w(TAG, "platform_getReferrer: getApplicationInfo FAILED: $e")
                }
            }
        }

        if (referrer != null) return referrer

        val intentReferrer = intent?.getParcelableExtra<android.net.Uri>("android.intent.extra.REFERRER")
        if (intentReferrer != null) {
            Log.d(TAG, "platform_getReferrer: using intent extra referrer: $intentReferrer")
            return intentReferrer
        }

        val referrerName = intent?.getStringExtra("android.intent.extra.REFERRER_NAME")
        if (referrerName != null) {
            Log.d(TAG, "platform_getReferrer: using intent extra referrer name: $referrerName")
            return android.net.Uri.parse(referrerName)
        }

        val pkg = callingPackage
        if (pkg != null) {
            val uri = android.net.Uri.parse("android-app://$pkg")
            Log.d(TAG, "platform_getReferrer: constructed from callingPackage: $uri")
            return uri
        }

        Log.w(TAG, "platform_getReferrer: no referrer available")
        return null
    }

    override fun getAssets(): AssetManager {
        return this.resources.assets
    }

    override fun getAttributionTag(): String? {
        return super.getAttributionTag()
    }

    override fun getClassLoader(): ClassLoader {
        return if (this.isAttachingBaseContext) super.getClassLoader() else this.currentClassLoader
    }

    override fun getResources(): Resources {
        return if (this.isAttachingBaseContext) super.getResources() else this.getChimeraActivity().resources
    }

    override fun getSystemService(serviceName: String): Any? {
        if (!isAttachingBaseContext && "layout_inflater".equals(serviceName)) {
            if (layoutInflater == null) {
                layoutInflater = (super.getSystemService(serviceName) as LayoutInflater).cloneInContext(getChimeraActivity())
            }
            return layoutInflater
        }
        return super.getSystemService(serviceName)
    }

    override fun platform_onCreateView(parent: View?, name: String, context: Context, attrs: AttributeSet): View? {
        if ("fragment" == name) {
            Log.w(TAG, "Chimera does not support inflating fragments via XML at this time.")
            return null
        }
        if (this::moduleClassLoader.isInitialized) {
            val view = ChimeraViewCreator.createView(moduleClassLoader, context, name, attrs)
            if (view != null) return view
        }
        return super.platform_onCreateView(parent, name, context, attrs)
    }

    override fun platform_onCreateView(name: String, context: Context, attrs: AttributeSet): View? {
        if ("fragment" == name) {
            Log.w(TAG, "Chimera does not support inflating fragments via XML at this time.")
            return null
        }
        if (this::moduleClassLoader.isInitialized) {
            val view = ChimeraViewCreator.createView(moduleClassLoader, context, name, attrs)
            if (view != null) return view
        }
        return super.platform_onCreateView(name, context, attrs)
    }

    @SuppressLint("MissingSuperCall")
    override fun onSaveInstanceState(outState: Bundle) {
        val moduleState = Bundle()
        getChimeraActivity().public_onSaveInstanceState(moduleState)
        outState.putBundle("_chimera_module_state", moduleState)
        outState.putBoolean("_chimera_attempt_ftr_req", hasFeatureRequest)
    }

    override fun onRestoreInstanceState(savedInstanceState: Bundle) {
        val moduleState = extractModuleState(savedInstanceState)
        if (moduleState == null) {

            super.platform_onRestoreInstanceState(Bundle())
            return
        }
        getChimeraActivity().public_onRestoreInstanceState(moduleState)
    }

    override fun onPostCreate(savedInstanceState: Bundle?) {
        val moduleState = if (savedInstanceState != null) extractModuleState(savedInstanceState) else null
        getChimeraActivity().public_onPostCreate(moduleState)
    }

    private fun extractModuleState(savedInstanceState: Bundle?): Bundle? {
        if (savedInstanceState == null) return null
        return savedInstanceState.getBundle("_chimera_module_state")
    }

    private fun setBundleClassLoader(bundle: Bundle?) {
        if (bundle != null && this::moduleClassLoader.isInitialized) {
            bundle.classLoader = moduleClassLoader
        }
    }

    private fun setIntentClassLoader(intent: Intent?) {
        if (intent != null && this::moduleClassLoader.isInitialized) {
            intent.setExtrasClassLoader(moduleClassLoader)
        }
    }

    override fun platform_getIntent(): Intent? {
        val intent = super.platform_getIntent()
        setIntentClassLoader(intent)
        return intent
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        val activity = getChimeraActivity()
        if (data != null) {
            setIntentClassLoader(data)

            if (data.hasExtra("_chimera_fallback_only") && activity !is ChimeraFallbackActImpl) {
                return
            }
        }
        activity.public_onActivityResult(requestCode, resultCode, data)
    }

    override fun onNewIntent(intent: Intent?) {
        setIntentClassLoader(intent)
        getChimeraActivity().public_onNewIntent(intent)
    }

    @Suppress("DEPRECATION")
    override fun platform_overridePendingTransition(enterAnim: Int, exitAnim: Int) {
        if (this::containerClassLoader.isInitialized) {
            val containerRes = super.getResources()
            val moduleRes = getChimeraActivity().resources
            super.platform_overridePendingTransition(
                ChimeraResource.getResourceId(containerClassLoader, containerRes, moduleRes, enterAnim),
                ChimeraResource.getResourceId(containerClassLoader, containerRes, moduleRes, exitAnim)
            )
        } else {
            super.platform_overridePendingTransition(enterAnim, exitAnim)
        }
    }

    override fun createModuleContext(module: Any?, moduleClass: Class<*>?, context: Context): Context {
        return createContextWrapper(module, context)
    }

    override fun setProxyWrapper(proxy: Any?, context: Context) {
        checkNotNull(activityImpl == null) { "Activity impl has been set!" }
        activityImpl = proxy as Activity
        activityProxyWrapper = proxy
        moduleClassLoader = context.classLoader
        checkNotNull(javaClass.classLoader) { "Container ClassLoader not been set!" }
        containerClassLoader = javaClass.classLoader
        currentClassLoader = moduleClassLoader
    }

    override fun setProxyWrapper(moduleName: String?, proxy: Any?, context: Context) {
        this.setProxyWrapper(proxy, context)
    }

}
