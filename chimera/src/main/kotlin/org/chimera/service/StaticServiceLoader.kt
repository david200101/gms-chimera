package org.chimera.service

import android.content.Context
import com.google.android.chimera.Service

class StaticServiceLoader<T : Service>(private val serviceClass: Class<T>) : ServiceLoader {
    override fun loadService(context: Context): Service {
        return serviceClass.getDeclaredConstructor().newInstance()
    }
}
