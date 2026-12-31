package org.babyfish.jimmer.sql

import org.babyfish.jimmer.meta.NullOrderMode

@Retention(AnnotationRetention.BINARY)
@Target()
@java.lang.annotation.Target()
annotation class OrderedProp(
    val value: String,
    val desc: Boolean = false,
    val nullsOrder: NullOrderMode = NullOrderMode.UNSPECIFIED
)
