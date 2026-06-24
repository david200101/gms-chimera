package com.google.android.chimera.container

object ChimeraFiltCL {
    fun get(): ClassLoader {
        var cl: ClassLoader? = try {
            ClassLoader.getSystemClassLoader()
        } catch (_: SecurityException) {
            null
        }

        if (cl == null) {
            try {
                cl = ChimeraFiltCL::class.java.classLoader
                    ?: throw NullPointerException("ClassLoader is null")
            } catch (e: Exception) {
                throw AssertionError("Cannot access own ClassLoader").initCause(e) as AssertionError
            }
        }

        try {
            while (true) {
                val parent = cl?.parent ?: break
                cl = parent
            }
        } catch (_: SecurityException) {
        }

        return cl!!
    }
}
