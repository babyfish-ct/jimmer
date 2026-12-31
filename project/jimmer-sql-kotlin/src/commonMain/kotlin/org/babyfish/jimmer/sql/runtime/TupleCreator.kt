package org.babyfish.jimmer.sql.runtime

fun interface TupleCreator<T> {

    fun createTuple(args: Array<Any?>): T
}
