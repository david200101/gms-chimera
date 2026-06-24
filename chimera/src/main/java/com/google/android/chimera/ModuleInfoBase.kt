package com.google.android.chimera

import java.util.Objects

abstract class ModuleInfoBase {

    abstract fun getModuleName(): String

    abstract fun getModuleVersion(): String

    final override fun equals(other: Any?): Boolean {
        return if (other is ModuleInfoBase) {
            Objects.equals(this.getModuleName(), other.getModuleName()) &&
                    Objects.equals(this.getModuleVersion(), other.getModuleVersion())
        } else {
            false
        }
    }

    final override fun hashCode(): Int {
        return Objects.hash(getModuleName(), getModuleVersion())
    }

    final override fun toString(): String {
        return "[${getModuleName()}:${getModuleVersion()}]"
    }
}
