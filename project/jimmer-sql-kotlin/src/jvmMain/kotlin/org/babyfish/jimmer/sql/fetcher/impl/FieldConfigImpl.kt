package org.babyfish.jimmer.sql.fetcher.impl

import org.babyfish.jimmer.meta.EmbeddedLevel
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.TargetLevel
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.fetcher.FieldFilter
import org.babyfish.jimmer.sql.fetcher.RecursionStrategy
import org.babyfish.jimmer.sql.fetcher.ReferenceFetchType
import org.babyfish.jimmer.sql.fetcher.RecursiveListFieldConfig
import org.babyfish.jimmer.sql.fetcher.RecursiveReferenceFieldConfig

internal class FieldConfigImpl<E : Any, T : Table<E>>(
    private var prop: ImmutableProp,
    private var childFetcher: FetcherImpl<*>?
) : RecursiveReferenceFieldConfig<E, T>, RecursiveListFieldConfig<E, T> {

    private var filter: FieldFilter<T>? = null

    private var batchSize: Int = 0

    private var limit: Int = Int.MAX_VALUE

    private var offset: Int = 0

    private var fetchType: ReferenceFetchType = ReferenceFetchType.AUTO

    private var recursionStrategy: RecursionStrategy<E>? = null

    init {
        if (childFetcher != null &&
            !prop.isAssociation(TargetLevel.ENTITY) &&
            !prop.isEmbedded(EmbeddedLevel.BOTH)
        ) {
            throw IllegalArgumentException(
                "Child fetcher cannot be specified because'" +
                    prop +
                    "' is neither entity association nor embeddable"
            )
        }
    }

    override fun filter(filter: FieldFilter<T>?): FieldConfigImpl<E, T> {
        if (filter != null && prop.isReference(TargetLevel.PERSISTENT) && !prop.isNullable) {
            throw IllegalArgumentException(
                "Cannot set filter for non-null one-to-one/many-to-one property \"" + prop + "\""
            )
        }
        this.filter = filter
        return this
    }

    override fun batch(size: Int): FieldConfigImpl<E, T> {
        if (size < 0) {
            throw IllegalArgumentException("batchSize cannot be less than 0")
        }
        batchSize = size
        return this
    }

    override fun limit(limit: Int, offset: Int): FieldConfigImpl<E, T> {
        if (!prop.isReferenceList(TargetLevel.PERSISTENT)) {
            throw IllegalArgumentException(
                "Cannot set limit because current property \"" +
                    prop +
                    "\" is not list property"
            )
        }
        if (limit < 0) {
            throw IllegalArgumentException("'limit' can not be less than 0")
        }
        if (offset < 0) {
            throw IllegalArgumentException("'offset' can not be less than 0")
        }
        if (limit > Int.MAX_VALUE - offset) {
            throw IllegalArgumentException("'limit' > Integer.MAX_VALUE - offset")
        }
        this.limit = limit
        this.offset = offset
        return this
    }

    override fun fetchType(fetchType: ReferenceFetchType?): FieldConfigImpl<E, T> {
        this.fetchType = fetchType ?: ReferenceFetchType.AUTO
        return this
    }

    override fun depth(depth: Int): FieldConfigImpl<E, T> =
        recursive(DefaultRecursionStrategy.of<E>(depth))

    override fun recursive(strategy: RecursionStrategy<E>?): FieldConfigImpl<E, T> {
        if (!prop.declaringType.javaClass.isAssignableFrom(prop.targetType!!.javaClass)) {
            throw IllegalArgumentException(
                "Cannot set recursive strategy because current property \"" +
                    prop +
                    "\" is not recursive property"
            )
        }
        this.recursionStrategy = strategy
        return this
    }

    internal fun getProp(): ImmutableProp = prop

    internal fun getChildFetcher(): FetcherImpl<*>? = childFetcher

    internal fun getFilter(): FieldFilter<T>? = filter

    internal fun getBatchSize(): Int = batchSize

    internal fun getLimit(): Int = limit

    internal fun getOffset(): Int = offset

    internal fun getFetchType(): ReferenceFetchType = fetchType

    internal fun getRecursionStrategy(): RecursionStrategy<E>? = recursionStrategy

    internal fun setRecursiveTarget(fetcher: FetcherImpl<*>) {
        if (this.childFetcher != null) {
            throw IllegalStateException("childFetcher has already been set")
        }
        if (!prop.isAssociation(TargetLevel.ENTITY) ||
            !prop.declaringType.isEntity ||
            !prop.declaringType.isAssignableFrom(prop.targetType!!)
        ) {
            throw IllegalStateException("current property is not recursive")
        }
        this.childFetcher = fetcher
    }
}
