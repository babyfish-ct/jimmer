package org.babyfish.jimmer.sql.ast.impl.util

internal actual fun identityHashCode(value: Any?): Int =
    value?.hashCode() ?: 0
