package com.google.android.chimera.util

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.view.ViewStub
import android.view.LayoutInflater
import java.lang.reflect.Constructor
import java.util.concurrent.ConcurrentHashMap

/**
 * Creates Views using the module's ClassLoader when the standard LayoutInflater
 * can't find the class (because it's in a dynamically loaded module APK).
 *
 * Mirrors GMS's aaub (ChimeraViewCreator).
 *
 * Used by ChimeraActivityProxy.platform_onCreateView to intercept View creation
 * during layout inflation.
 */
object ChimeraViewCreator {

    // Cache: ClassLoader → (className → Constructor)
    private val constructorCache = ConcurrentHashMap<ClassLoader, ConcurrentHashMap<String, Constructor<out View>>>()

    private val CONSTRUCTOR_SIGNATURE = arrayOf(Context::class.java, AttributeSet::class.java)

    /**
     * Try to create a View using the module ClassLoader.
     *
     * @param moduleClassLoader the module's ClassLoader
     * @param context the Context for View creation
     * @param viewName the fully-qualified View class name
     * @param attrs the XML attributes
     * @return the View instance, or null if the class is not a fully-qualified name
     *         (i.e. system Views like "TextView" should be handled by the framework)
     */
    fun createView(
        moduleClassLoader: ClassLoader,
        context: Context,
        viewName: String,
        attrs: AttributeSet
    ): View? {
        // Only handle fully-qualified class names (containing ".")
        // Simple names like "TextView", "LinearLayout" are system Views
        // that the Android framework can resolve on its own.
        if (!viewName.contains(".")) return null

        try {
            val clCache = constructorCache.getOrPut(moduleClassLoader) { ConcurrentHashMap() }

            val constructor = clCache.getOrPut(viewName) {
                val viewClass = moduleClassLoader.loadClass(viewName).asSubclass(View::class.java)
                viewClass.getConstructor(*CONSTRUCTOR_SIGNATURE).also {
                    it.isAccessible = true
                }
            }

            val view = constructor.newInstance(context, attrs)

            // ViewStub needs its LayoutInflater set explicitly so that
            // when it inflates its target layout, it uses the module's context.
            if (view is ViewStub) {
                view.layoutInflater = LayoutInflater.from(context)
            }

            return view
        } catch (_: ClassNotFoundException) {
            // Class not in module ClassLoader — let the framework handle it
            return null
        } catch (_: NoSuchMethodException) {
            // No (Context, AttributeSet) constructor
            return null
        } catch (e: Exception) {
            // Other reflection errors
            return null
        }
    }
}
