package com.google.android.chimera

import android.content.Context

data class ModuleContextData(
    val context: Context,
    val referenceCounter: ModuleReferenceCounter
)
