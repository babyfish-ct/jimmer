package org.babyfish.jimmer.evaluation

import org.babyfish.jimmer.runtime.ImmutableSpi

actual object Evaluators {

    @JvmStatic
    actual fun <T> evaluate(
        immutable: Any?,
        initializedValue: T,
        accumulator: Accumulator<T>
    ): T {
        if (immutable !is ImmutableSpi) {
            throw IllegalArgumentException("The argument \"immutable\" is not immutable object")
        }
        val root = Root(initializedValue, accumulator)
        root.eval(immutable)
        return root.result
    }
}
