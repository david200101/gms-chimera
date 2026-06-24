package com.google.android.chimera.android

interface IChimeraActivityProxy: IActivityProxy {
    fun getChimeraActivity(): Activity

    fun clearFeatureRequest()

    fun hasFeatureRequest(): Boolean

    fun getSystemService(serviceName: String): Any?
}
