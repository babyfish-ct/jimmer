package org.babyfish.jimmer.sql.fetcher.impl

import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.compat.PlatformConsumer
import org.babyfish.jimmer.sql.fetcher.FieldConfig
import org.babyfish.jimmer.sql.fetcher.Fetcher
import org.babyfish.jimmer.sql.fetcher.Fetchers
import org.babyfish.jimmer.sql.fetcher.IdOnlyFetchType
import kotlin.reflect.KClass

/**
 * Native implementation of the mutable fetcher builder backed by the common
 * immutable [Fetcher] implementation.
 */
class FetcherImpl<E : Any> private constructor(
    private val delegate: Fetcher<E>,
    private val typeBranches: Map<ImmutableType, Fetcher<*>> = emptyMap()
) : FetcherImplementor<E> {

    constructor(type: KClass<E>) : this(Fetchers.of(ImmutableType.get(type)))

    override val javaClass
        get() = delegate.javaClass

    override val immutableType
        get() = delegate.immutableType

    override val fieldMap
        get() = delegate.fieldMap

    override fun allScalarFields(): FetcherImplementor<E> =
        wrap(delegate.allScalarFields())

    override fun allReferenceFields(): Fetcher<E> =
        delegate.allReferenceFields()

    override fun allTableFields(): FetcherImplementor<E> =
        wrap(delegate.allTableFields())

    override fun add(prop: String?): FetcherImplementor<E> =
        wrap(delegate.add(prop))

    override fun add(prop: String?, childFetcher: Fetcher<*>?): FetcherImplementor<E> =
        wrap(delegate.add(prop, childFetcher))

    override fun add(
        prop: String?,
        childFetcher: Fetcher<*>?,
        loaderBlock: PlatformConsumer<out FieldConfig<*, out Table<*>>>?
    ): FetcherImplementor<E> =
        wrap(delegate.add(prop, childFetcher, loaderBlock))

    override fun addRecursion(
        prop: String?,
        loaderBlock: PlatformConsumer<out FieldConfig<*, out Table<*>>>?
    ): FetcherImplementor<E> =
        wrap(delegate.addRecursion(prop, loaderBlock))

    override fun add(prop: String?, referenceType: IdOnlyFetchType?): FetcherImplementor<E> =
        wrap(delegate.add(prop, referenceType))

    override fun remove(prop: String?): FetcherImplementor<E> =
        wrap(delegate.remove(prop))

    override fun toString(multiLine: Boolean): String =
        delegate.toString(multiLine)

    override fun toString(): String = delegate.toString()

    override fun __forType(typeBranchFetcher: Fetcher<*>?): FetcherImplementor<E> {
        if (typeBranchFetcher == null) return this
        val branches = LinkedHashMap(typeBranches)
        branches[typeBranchFetcher.immutableType] = typeBranchFetcher
        return FetcherImpl(delegate, branches)
    }

    override fun __getTypeBranchFetcherMap(): Map<ImmutableType, Fetcher<*>> = typeBranches

    override fun __isSimpleFetcher(): Boolean =
        delegate.fieldMap.values.all { it.isSimpleField }

    override fun __contains(prop: String): Boolean =
        delegate.fieldMap.containsKey(prop)

    private fun wrap(fetcher: Fetcher<E>): FetcherImplementor<E> =
        if (fetcher === delegate && typeBranches.isEmpty()) this else FetcherImpl(fetcher, typeBranches)
}
