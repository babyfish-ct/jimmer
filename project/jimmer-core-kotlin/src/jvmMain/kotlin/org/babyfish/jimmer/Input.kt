package org.babyfish.jimmer

import org.babyfish.jimmer.client.ApiIgnore
import org.babyfish.jimmer.compat.PlatformClass
import org.babyfish.jimmer.compat.mergeImmutableParts

/**
 * Interface for generated input DTO class of entity type
 */
@ApiIgnore
actual interface Input<E> : View<E> {

    actual override fun toEntity(): E

    actual companion object {

        @Suppress("UNCHECKED_CAST")
        @JvmStatic
        actual fun <E : Any> toMergedEntity(vararg inputs: Input<E>?): E {
            val entities = arrayOfNulls<Any?>(inputs.size)
            for (i in inputs.indices.reversed()) {
                entities[i] = inputs[i]?.toEntity()
            }
            return mergeImmutableParts(*entities) as E
        }

        @JvmStatic
        actual fun unknownNonNullProperty(type: PlatformClass<*>, prop: String): RuntimeException =
            IllegalStateException(
                "An object whose type is \"${type.getName()}\" cannot be deserialized by Jackson. " +
                    "the property \"$prop\" must be specified it is non-null property"
            )

        @JvmStatic
        actual fun unknownNullableProperty(type: PlatformClass<*>, prop: String): RuntimeException =
            IllegalStateException(
                "An object whose type is \"${type.getName()}\" cannot be deserialized by Jackson. " +
                    "The current input has the fixed nullable property \"$prop\", " +
                    "it is not specified by JSON explicitly. " +
                    "Please either explicitly specify the property as null in the JSON, " +
                    "or specify the current input property as static, dynamic or fuzzy in the DTO language"
            )
    }
}
