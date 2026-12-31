package org.babyfish.jimmer.sql.fetcher.impl

import org.babyfish.jimmer.lang.NewChain
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.fetcher.Fetcher
import org.babyfish.jimmer.sql.fetcher.FieldConfig
import org.babyfish.jimmer.sql.fetcher.IdOnlyFetchType
import org.babyfish.jimmer.sql.compat.PlatformConsumer

interface FetcherImplementor<E> : Fetcher<E> {

    override fun allScalarFields(): FetcherImplementor<E>

    override fun allTableFields(): FetcherImplementor<E>

    @NewChain
    override fun add(prop: String?): FetcherImplementor<E>

    @NewChain
    override fun add(
        prop: String?,
        childFetcher: Fetcher<*>?
    ): FetcherImplementor<E>

    @NewChain
    override fun add(
        prop: String?,
        childFetcher: Fetcher<*>?,
        loaderBlock: PlatformConsumer<out FieldConfig<*, out Table<*>>>?
    ): FetcherImplementor<E>

    @NewChain
    override fun addRecursion(
        prop: String?,
        loaderBlock: PlatformConsumer<out FieldConfig<*, out Table<*>>>?
    ): FetcherImplementor<E>

    @NewChain
    override fun add(prop: String?, referenceType: IdOnlyFetchType?): FetcherImplementor<E>

    @NewChain
    override fun remove(prop: String?): FetcherImplementor<E>

    @NewChain
    fun __forType(typeBranchFetcher: Fetcher<*>?): FetcherImplementor<E>

    fun __getTypeBranchFetcherMap(): Map<ImmutableType, Fetcher<*>>

    /**
     * Are all fetched properties simple fields?
     * @return Checked result
     */
    fun __isSimpleFetcher(): Boolean

    fun __contains(prop: String): Boolean
}
