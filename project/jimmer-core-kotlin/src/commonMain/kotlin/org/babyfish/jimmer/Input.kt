package org.babyfish.jimmer

import org.babyfish.jimmer.client.ApiIgnore
import org.babyfish.jimmer.compat.PlatformClass
import org.babyfish.jimmer.compat.mergeImmutableParts

/**
 * Interface for generated input DTO class of entity type
 */
@ApiIgnore
expect interface Input<E> : View<E> {

    override fun toEntity(): E

    companion object {

        fun <E : Any> toMergedEntity(vararg inputs: Input<E>?): E

        fun unknownNonNullProperty(type: PlatformClass<*>, prop: String): RuntimeException

        fun unknownNullableProperty(type: PlatformClass<*>, prop: String): RuntimeException
    }
}
