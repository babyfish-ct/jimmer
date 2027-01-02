package org.babyfish.jimmer.sql.fetcher.impl

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.fetcher.Fetcher
import org.babyfish.jimmer.sql.fetcher.Field
import org.babyfish.jimmer.sql.fetcher.FieldFilter
import org.babyfish.jimmer.sql.fetcher.RecursionStrategy
import org.babyfish.jimmer.sql.fetcher.ReferenceFetchType
import org.babyfish.jimmer.sql.meta.FormulaTemplate
import java.util.Objects

internal class FieldImpl(
    override val entityType: ImmutableType,
    override val prop: ImmutableProp,
    override val filter: FieldFilter<*>?,
    override val batchSize: Int,
    override val limit: Int,
    override val offset: Int,
    override val recursionStrategy: RecursionStrategy<*>?,
    override val fetchType: ReferenceFetchType,
    private val childFetcherImpl: FetcherImpl<*>?,
    override val isImplicit: Boolean,
    override val isRawId: Boolean
) : Field {

    override val childFetcher: Fetcher<*>?
        get() = childFetcherImpl

    override val isSimpleField: Boolean = determineIsSimpleField()

    private var recursiveParent: Fetcher<*>? = null

    private var recursionResolved: Field? = null

    constructor(base: FieldImpl, childFetcher: FetcherImpl<*>?) : this(
        base.entityType,
        base.prop,
        base.filter,
        base.batchSize,
        base.limit,
        base.offset,
        base.recursionStrategy,
        base.fetchType,
        childFetcher,
        base.isImplicit,
        base.isRawId
    )

    override fun getChildFetcher(resolveRecursion: Boolean): Fetcher<*>? {
        if (resolveRecursion && recursiveParent != null) {
            return recursiveParent
        }
        return childFetcherImpl
    }

    override fun resolveRecursion(): Field {
        var rr = recursionResolved
        if (rr == null) {
            val parent = recursiveParent
            rr = if (parent != null) parent.fieldMap[prop.name] else this
            recursionResolved = rr
        }
        return rr!!
    }

    override fun hashCode(): Int {
        var result = entityType.hashCode()
        result = 31 * result + prop.hashCode()
        result = 31 * result + (filter?.hashCode() ?: 0)
        result = 31 * result + batchSize
        result = 31 * result + limit
        result = 31 * result + offset
        result = 31 * result + (recursionStrategy?.hashCode() ?: 0)
        result = 31 * result + (childFetcherImpl?.hashCode() ?: 0)
        result = 31 * result + if (isSimpleField) 1 else 0
        result = 31 * result + if (isImplicit) 1 else 0
        result = 31 * result + if (isRawId) 1 else 0
        return result
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other == null || javaClass != other.javaClass) return false
        other as FieldImpl
        if (batchSize != other.batchSize) return false
        if (limit != other.limit) return false
        if (offset != other.offset) return false
        if (isSimpleField != other.isSimpleField) return false
        if (isImplicit != other.isImplicit) return false
        if (isRawId != other.isRawId) return false
        if (entityType != other.entityType) return false
        if (prop != other.prop) return false
        if (!Objects.equals(filter, other.filter)) return false
        if (!Objects.equals(recursionStrategy, other.recursionStrategy)) return false
        return Objects.equals(childFetcherImpl, other.childFetcherImpl)
    }

    override fun toString(): String {
        val writer = FetcherWriter()
        writer.write(this)
        return writer.toString()
    }

    internal fun initializeRecursiveParent(recursiveParent: Fetcher<*>) {
        if (this.recursiveParent != null) {
            throw IllegalStateException("The recursive parent has been set")
        }
        this.recursiveParent = recursiveParent
    }

    private fun determineIsSimpleField(): Boolean {
        if (prop.isColumnDefinition) {
            val cf = childFetcherImpl
            return cf == null || (
                cf.fieldMap.size == 1 &&
                    cf.__getTypeBranchFetcherMap().isEmpty() &&
                    cf.fieldMap.values.iterator().next().prop.isId
                )
        }
        return prop.sqlTemplate is FormulaTemplate
    }
}
