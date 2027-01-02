package org.babyfish.jimmer.compat

expect fun platformClassMatches(a: PlatformClass<*>, b: PlatformClass<*>): Boolean

expect fun immutableObjectIsLogicalDeleted(value: Any?): Boolean

expect fun mergeImmutableParts(vararg parts: Any?): Any?
