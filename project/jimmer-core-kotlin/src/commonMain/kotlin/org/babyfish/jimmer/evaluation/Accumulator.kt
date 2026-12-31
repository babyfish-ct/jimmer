package org.babyfish.jimmer.evaluation

fun interface Accumulator<T> {

    fun accumulate(base: T, ctx: Path): T
}
