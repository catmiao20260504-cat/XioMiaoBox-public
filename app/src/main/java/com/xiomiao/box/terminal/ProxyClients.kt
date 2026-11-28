package com.xiomiao.box.terminal

import java.lang.reflect.InvocationHandler
import java.lang.reflect.Proxy

internal object Pass

@Suppress("UNCHECKED_CAST")
internal fun <T> proxyOf(cls: Class<T>, handler: (name: String, args: Array<Any?>) -> Any?): T {
    val ih = InvocationHandler { proxy, m, a ->
        val args: Array<Any?> = a ?: emptyArray()
        when {
            m.declaringClass == Any::class.java -> when (m.name) {
                "hashCode" -> System.identityHashCode(proxy)
                "equals" -> proxy === args[0]
                else -> "TermProxy(${cls.simpleName})"
            }
            else -> {
                val r = handler(m.name, args)
                when {
                    m.returnType == Void.TYPE -> null
                    r === Pass -> defaultFor(m.returnType)
                    else -> r
                }
            }
        }
    }
    return Proxy.newProxyInstance(cls.classLoader, arrayOf<Class<*>>(cls), ih) as T
}

private fun defaultFor(t: Class<*>): Any? = when (t) {
    Boolean::class.javaPrimitiveType -> false
    Int::class.javaPrimitiveType -> 0
    Long::class.javaPrimitiveType -> 0L
    Float::class.javaPrimitiveType -> 1f
    Double::class.javaPrimitiveType -> 0.0
    else -> null
}
