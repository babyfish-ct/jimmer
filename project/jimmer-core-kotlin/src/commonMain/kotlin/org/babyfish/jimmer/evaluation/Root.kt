package org.babyfish.jimmer.evaluation

import org.babyfish.jimmer.meta.TargetLevel
import org.babyfish.jimmer.meta.isAssociation
import org.babyfish.jimmer.runtime.ImmutableSpi

internal open class Root<T>(var result: T, private val accumulator: Accumulator<T>) {

    open fun eval(spi: ImmutableSpi) {
        evaluate(null, spi)
    }

    private fun evaluate(ctx: Path?, spi: ImmutableSpi) {
        for (prop in spi.__type().props.values) {
            val propId = prop.id
            val isLoaded = spi.__isLoaded(propId)
            val value: Any? = if (spi.__isLoaded(propId)) spi.__get(propId) else null
            val propCtx: Path = PathImpl(
                if (ctx != null) ctx else this,
                spi,
                prop,
                -1,
                isLoaded,
                value
            )
            result = accumulator.accumulate(result, propCtx)
            if (prop.isAssociation(TargetLevel.ENTITY)) {
                if (value is List<*>) {
                    var childIndex = 0
                    for (child in value) {
                        evaluate(
                            PathImpl(
                                propCtx,
                                spi,
                                prop,
                                childIndex++,
                                isLoaded,
                                child
                            ),
                            child as ImmutableSpi
                        )
                    }
                } else if (value != null) {
                    evaluate(
                        PathImpl(
                            propCtx,
                            spi,
                            prop,
                            0,
                            isLoaded,
                            value
                        ),
                        value as ImmutableSpi
                    )
                }
            }
        }
    }
}
