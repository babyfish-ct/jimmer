package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.meta.EmbeddedLevel
import org.babyfish.jimmer.meta.immutablePropIsColumnDefinition
import org.babyfish.jimmer.meta.isEmbedded
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.PropId
import org.babyfish.jimmer.runtime.ImmutableSpi
import kotlin.jvm.JvmStatic

open class EmbeddableObjects {

    companion object {
        @JvmStatic
        fun isCompleted(embedded: Any?): Boolean {
            if (embedded !is ImmutableSpi) {
                throw IllegalArgumentException("The argument must be embeddable type")
            }
            return isCompleted(embedded)
        }

        private fun isCompleted(spi: ImmutableSpi): Boolean {
            val type: ImmutableType = spi.__type()
            if (type.isEntity) {
                return isCompleted(spi, type.idProp)
            }
            for (prop in type.props.values) {
                if (immutablePropIsColumnDefinition(prop) && !isCompleted(spi, prop)) {
                    return false
                }
            }
            return true
        }

        private fun isCompleted(spi: ImmutableSpi, prop: ImmutableProp): Boolean {
            val propId: PropId = prop.id
            if (!spi.__isLoaded(propId)) {
                return false
            }
            if (prop.isEmbedded(EmbeddedLevel.SCALAR)) {
                val childSpi = spi.__get(propId) as ImmutableSpi?
                if (childSpi != null && !isCompleted(childSpi)) {
                    return false
                }
            }
            return true
        }
    }
}
