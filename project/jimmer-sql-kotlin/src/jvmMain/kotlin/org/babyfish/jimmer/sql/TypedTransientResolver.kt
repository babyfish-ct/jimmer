package org.babyfish.jimmer.sql

import org.babyfish.jimmer.meta.ImmutableProp
import org.jetbrains.annotations.ApiStatus

/**
 * A specialized variant of [TransientResolver]. When conditions are appropriate, it will use
 * [resolve] to provide an extra [Context] parameter, which supplies
 * the collection of entities currently being calculated, allowing access to other properties during calculation.
 *
 * You need to implement both abstract `resolve` methods to ensure that when the [Context]
 * generation conditions are not met, it can fall back to the same behavior as [TransientResolver].
 *
 * [Context] may not be generated in scenarios where caching is configured.
 *
 * This type is only for Java. If you use Kotlin, see `KTypedTransientResolver`.
 *
 * NOTE: This type is experimental and may undergo major changes or be removed in future versions.
 *
 * @param [E]  The entity type
 * @param [ID] The id type of current entity
 * @param [V]  The calculated type, there are three possibilities
 * - If the calculated property is NOT association,
 * `V` should be the property type
 * - If the calculated property is associated reference,
 * `V` should be the associated-id type
 * - If the calculated property is associated list,
 * `V` should be the type of list whose elements
 * are associated ids.
 * @author Forte Scarlet
 * @see TransientResolver
 * @since 0.9.121
 */
@ApiStatus.Experimental
interface TypedTransientResolver<E, ID, V> : TransientResolver<ID, V> {

    /**
     * When the conditions for generating [Context] are met, this method will be used
     * instead of [resolve] to perform complex property calculations.
     *
     * @param ids     A batch of ids of the current objects that are resolving calculated property,
     *                it is not null and not empty
     * @param context The context of current entities being resolved
     * @return A map contains resolved values
     */
    fun resolve(
        ids: Collection<@JvmSuppressWildcards ID>,
        context: Context<E>
    ): Map<ID, V>

    /**
     * Represents a context providing additional data related to the current entities being processed within a resolver.
     *
     * NOTE: This interface is experimental and subject to potential breaking changes or removal in future versions.
     *
     * @param [E] The type of entities contained within the context
     * @since 0.9.121
     */
    @ApiStatus.Experimental
    interface Context<E> {

        val content: Collection<out E>

        val prop: ImmutableProp
    }
}
