package com.google.android.chimera.trace

import android.util.Log

object LemonTracer {
    val callStack: ThreadLocal<MutableList<String>> = ThreadLocal.withInitial { mutableListOf<String>() }

    inline fun <T> trace(tag: String, function: String, block: () -> T): T {
        val stack = callStack.get()
        stack.add("$tag::$function")
        val indent = "  ".repeat(stack.size - 1)

        Log.i("LemonTracer", "$indent[${stack.size - 1}] ▶️ Enter: $tag::$function")
        return try {
            val result = block()
            Log.i("LemonTracer", "$indent[${stack.size - 1}] ✅ Exit: $tag::$function (success: $result)")
//            println("$indent[${stack.size - 1}] ✅ Exit: $tag::$function (success: $result)")
            result
        } catch (e: Throwable) {
            Log.i("LemonTracer", "$indent[${stack.size - 1}] ❌ Exit: $tag::$function (error: ${e.message})")
            throw e
        } finally {
            stack.removeAt(stack.lastIndex)
        }
    }

    fun log(message: String) {
        val stack = callStack.get()
        val indent = "  ".repeat(stack.size - 1)
        Log.i("LemonTracer", "$indent[${stack.size - 1}] 📜 Log: $message")
    }
}