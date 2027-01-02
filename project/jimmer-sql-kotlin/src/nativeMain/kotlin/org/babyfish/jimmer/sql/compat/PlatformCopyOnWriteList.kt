package org.babyfish.jimmer.sql.compat

actual fun <E> jCopyOnWriteList(): MutableList<E> = mutableListOf()
