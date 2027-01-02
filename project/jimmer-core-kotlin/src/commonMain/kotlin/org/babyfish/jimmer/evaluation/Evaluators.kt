package org.babyfish.jimmer.evaluation

expect object Evaluators {
    fun <T> evaluate(
        immutable: Any?,
        initializedValue: T,
        accumulator: Accumulator<T>
    ): T
}
