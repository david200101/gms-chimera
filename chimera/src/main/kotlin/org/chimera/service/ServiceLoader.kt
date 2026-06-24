package org.chimera.service

import android.content.Context
import com.google.android.chimera.Service

interface ServiceLoader {
    fun loadService(context: Context): Service

    companion object {
        inline fun <reified T : Service> static() = StaticServiceLoader(T::class.java)
    }
}

