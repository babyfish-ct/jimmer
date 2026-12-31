package org.babyfish.jimmer.compat

import org.babyfish.jimmer.ImmutableObjects
import org.babyfish.jimmer.impl.util.Classes

actual fun platformClassMatches(a: PlatformClass<*>, b: PlatformClass<*>): Boolean =
    Classes.matches(a, b)

actual fun immutableObjectIsLogicalDeleted(value: Any?): Boolean =
    ImmutableObjects.isLogicalDeleted(value)

actual fun mergeImmutableParts(vararg parts: Any?): Any? =
    ImmutableObjects.merge(*parts)
