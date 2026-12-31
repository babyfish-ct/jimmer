package org.babyfish.jimmer.sql.event

fun interface EntityListener<E> {

    fun onChange(e: EntityEvent<E>)
}
