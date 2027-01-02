package org.babyfish.jimmer.compat

import org.babyfish.jimmer.ImmutableObjects

actual fun platformClassMatches(a: PlatformClass<*>, b: PlatformClass<*>): Boolean {
    if (a === b) return true
    val an = a.getName()
    val bn = b.getName()
    return an == bn
}

actual fun immutableObjectIsLogicalDeleted(value: Any?): Boolean =
    ImmutableObjects.isLogicalDeleted(value)

actual fun mergeImmutableParts(vararg parts: Any?): Any? =
    ImmutableObjects.merge(*parts)
