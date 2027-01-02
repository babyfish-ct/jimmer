package org.babyfish.jimmer.sql

import org.babyfish.jimmer.lang.Ref
import org.babyfish.jimmer.sql.cache.PropCacheInvalidator
import org.babyfish.jimmer.sql.loader.TransientResolverContext
import org.jetbrains.annotations.ApiStatus
import java.sql.Connection
import java.util.SortedMap

/**
 * Only for java, kotlin developers should use `KTransientResolver`
 *
 * @param [ID] The id type of current entity
 * @param [V] The calculated type, there are three possibilities
 * - If the calculated property is NOT association,
 * `V` should be the property type
 * - If the calculated property is associated reference,
 * `V` should be the associated-id type
 * - If the calculated property is associated list,
 * `V` should be the type of list whose elements
 * are associated ids.
 */
interface TransientResolver<ID, V> : PropCacheInvalidator {

    /**
     * @param ids A batch of ids of the current objects that are resolving calculated property,
     *            it is not null and not empty
     * @return A map contains resolved values
     */
    fun resolve(ids: Collection<@JvmSuppressWildcards ID>): Map<ID, V>

    /**
     * Resolve transient values with the current calculation context.
     *
     * This method is binary compatible for existing resolvers because it has a default
     * implementation that delegates to [resolve].
     *
     * @param ids A batch of ids of the current objects that are resolving calculated property,
     *            it is not null and not empty
     * @param ctx The current transient resolver context, including connection and property metadata.
     * @return A map contains resolved values
     */
    @ApiStatus.Experimental
    fun resolve(
        ids: Collection<@JvmSuppressWildcards ID>,
        ctx: TransientResolverContext
    ): Map<ID, V> = resolve(ids)

    /**
     * Please ignore this method if the current calculated property
     * returns nullable type or LIST of entity objects
     * @return Then default value, null will be ignored by jimmer.
     */
    fun getDefaultValue(): V? = null

    /**
     * Please ignore this method if cache for current calculated property is not enabled.
     * @return The reference wrapper of parameterMap
     * - If the `Ref` wrapper itself is null, it means there is some filter but not cacheable filter
     * - If the `Ref` wrapper itself is not null,
     * it means there is no filter(wrapped value is null) or
     * there is a cacheable filter(wrapped value is not null)
     */
    fun getParameterMapRef(): Ref<SortedMap<String, Any>?>? = Ref.empty()

    companion object {

        /**
         * Get the database connection should be used,
         * it can be ignored if the current resolver is injected by spring
         * and the spring-transaction is enabled.
         * @return the database connection should be used, never return null.
         * @exception IllegalStateException cannot retrieve the current connection.
         */
        @JvmStatic
        fun currentConnection(): Connection {
            val ctx = TransientResolverContext.peek()
                ?: throw IllegalStateException("The current thread is not resolving transient resolver")
            return ctx.connection
        }
    }
}
