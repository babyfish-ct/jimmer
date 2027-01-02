package org.babyfish.jimmer.sql.fetcher.spi

import org.babyfish.jimmer.lang.NewChain
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.fetcher.Fetcher
import org.babyfish.jimmer.sql.fetcher.FieldConfig
import org.babyfish.jimmer.sql.fetcher.IdOnlyFetchType
import org.babyfish.jimmer.sql.fetcher.impl.FetcherImpl
import java.util.function.Consumer

@Suppress("UNCHECKED_CAST")
abstract class AbstractTypedFetcher<E, T : AbstractTypedFetcher<E, T>> : FetcherImpl<E> {

    protected constructor(type: Class<E>, base: FetcherImpl<E>?) : super(type, base)

    protected constructor(
        prev: FetcherImpl<E>,
        prop: ImmutableProp,
        negative: Boolean,
        idOnlyFetchType: IdOnlyFetchType?
    ) : super(prev, prop, negative, idOnlyFetchType)

    protected constructor(
        prev: FetcherImpl<E>,
        prop: ImmutableProp,
        fieldConfig: FieldConfig<*, out Table<*>>?
    ) : super(prev, prop, fieldConfig)

    protected constructor(
        prev: FetcherImpl<E>,
        typeBranchFetcher: FetcherImpl<*>
    ) : super(prev, typeBranchFetcher)

    override fun allTableFields(): T = super.allTableFields() as T

    override fun allScalarFields(): T = super.allScalarFields() as T

    override fun allReferenceFields(): T = super.allReferenceFields() as T

    @NewChain
    override fun add(prop: String?): T = super.add(prop) as T

    @NewChain
    override fun remove(prop: String?): T = super.remove(prop) as T

    @NewChain
    override fun add(prop: String?, childFetcher: Fetcher<*>?): T =
        super.add(prop, childFetcher) as T

    @NewChain
    override fun add(
        prop: String?,
        childFetcher: Fetcher<*>?,
        loaderBlock: Consumer<out FieldConfig<*, out Table<*>>>?
    ): T = super.add(prop, childFetcher, loaderBlock) as T

    @NewChain
    override fun addRecursion(
        prop: String?,
        loaderBlock: Consumer<out FieldConfig<*, out Table<*>>>?
    ): T = super.addRecursion(prop, loaderBlock) as T

    @NewChain
    override fun add(prop: String?, referenceType: IdOnlyFetchType?): T =
        super.add(prop, referenceType) as T

    protected abstract override fun createFetcher(
        prop: ImmutableProp,
        negative: Boolean,
        idOnlyFetchType: IdOnlyFetchType?
    ): T

    protected abstract override fun createFetcher(
        prop: ImmutableProp,
        fieldConfig: FieldConfig<*, out Table<*>>?
    ): T

    protected abstract override fun createFetcher(typeBranchFetcher: FetcherImpl<*>): T
}
