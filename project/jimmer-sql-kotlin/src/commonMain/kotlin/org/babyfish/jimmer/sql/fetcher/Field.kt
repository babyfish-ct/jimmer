package org.babyfish.jimmer.sql.fetcher

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType

interface Field {

    /**
     * If the declaring type of [prop] has id property,
     * the returned type is declaring type of [prop],
     * otherwise(Interface decorated by MappedSuperclass and have no id property)
     * the returned type is the type that contain id property.
     */
    val entityType: ImmutableType

    val prop: ImmutableProp

    val filter: FieldFilter<*>?

    val batchSize: Int

    val limit: Int

    val offset: Int

    val recursionStrategy: RecursionStrategy<*>?

    val fetchType: ReferenceFetchType

    val childFetcher: Fetcher<*>?

    fun getChildFetcher(resolveRecursion: Boolean): Fetcher<*>?

    /**
     * Whether the property is a direct mapping to a database column(s)
     * or a formula property based on `SQL` expression(Not java/kotlin expression).
     */
    val isSimpleField: Boolean

    val isImplicit: Boolean

    val isRawId: Boolean

    fun resolveRecursion(): Field
}
