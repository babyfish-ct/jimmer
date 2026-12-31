package org.babyfish.jimmer

import org.babyfish.jimmer.client.ApiIgnore

/**
 * Interface for generated input DTO class of entity type
 */
@ApiIgnore
interface Input<E> : View<E> {

    override fun toEntity(): E

    companion object {

        /**
         * For complex form containing UI tabs.
         */
        @Suppress("UNCHECKED_CAST")
        @JvmStatic
        fun <E : Any> toMergedEntity(vararg inputs: Input<E>?): E {
            val entities = arrayOfNulls<Any?>(inputs.size) as Array<E?>
            for (i in inputs.indices.reversed()) {
                entities[i] = inputs[i]?.toEntity()
            }
            return ImmutableObjects.merge(*entities) as E
        }

        @JvmStatic
        fun unknownNonNullProperty(type: Class<*>, prop: String): RuntimeException =
            IllegalStateException(
                "An object whose type is \"${type.name}\" cannot be deserialized by Jackson. " +
                    "the property \"$prop\" must be specified it is non-null property"
            )

        @JvmStatic
        fun unknownNullableProperty(type: Class<*>, prop: String): RuntimeException =
            IllegalStateException(
                "An object whose type is \"${type.name}\" cannot be deserialized by Jackson. " +
                    "The current input has the fixed nullable property \"$prop\", " +
                    "it is not specified by JSON explicitly. " +
                    "Please either explicitly specify the property as null in the JSON, " +
                    "or specify the current input property as static, dynamic or fuzzy in the DTO language"
            )
    }
}
