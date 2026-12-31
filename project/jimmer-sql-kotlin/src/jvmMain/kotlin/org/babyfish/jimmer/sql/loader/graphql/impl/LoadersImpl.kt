package org.babyfish.jimmer.sql.loader.graphql.impl

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.TargetLevel
import org.babyfish.jimmer.meta.TypedProp
import org.babyfish.jimmer.sql.ImmutableProps
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.loader.graphql.FilterableListLoader
import org.babyfish.jimmer.sql.loader.graphql.FilterableReferenceLoader
import org.babyfish.jimmer.sql.loader.graphql.ListLoader
import org.babyfish.jimmer.sql.loader.graphql.Loaders
import org.babyfish.jimmer.sql.loader.graphql.ReferenceLoader
import org.babyfish.jimmer.sql.loader.graphql.ValueLoader
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import java.util.function.Function

open class LoadersImpl(
    private val sqlClient: JSqlClientImplementor
) : Loaders {

    override fun <S, T> value(prop: TypedProp.Scalar<S, T>): ValueLoader<S, T> =
        value(prop.unwrap())

    override fun <S, T> reference(prop: TypedProp.Reference<S, T>): ReferenceLoader<S, T> =
        reference(prop.unwrap())

    override fun <S, T> list(prop: TypedProp.ReferenceList<S, T>): ListLoader<S, T> =
        list(prop.unwrap())

    override fun <SE, ST : Table<SE>, TE, TT : Table<TE>> reference(
        sourceTableType: Class<ST>,
        block: Function<ST, TT>
    ): FilterableReferenceLoader<SE, TE, TT> =
        reference(ImmutableProps.join(sourceTableType, block))

    override fun <SE, ST : Table<SE>, TE, TT : Table<TE>> list(
        sourceTableType: Class<ST>,
        block: Function<ST, TT>
    ): FilterableListLoader<SE, TE, TT> =
        list(ImmutableProps.join(sourceTableType, block))

    open fun <S, T> value(prop: ImmutableProp): ValueLoader<S, T> {
        if (!prop.hasTransientResolver()) {
            throw IllegalArgumentException(
                "Cannot create reference loader for \"$prop\", it is not transient property with resolver"
            )
        }
        return ValueLoaderImpl<S, T>(sqlClient, prop)
    }

    open fun <SE, TE, TT : Table<TE>> reference(prop: ImmutableProp): FilterableReferenceLoader<SE, TE, TT> {
        if (!prop.isReference(TargetLevel.ENTITY)) {
            throw IllegalArgumentException(
                "Cannot create reference loader for \"$prop\", it is not entity reference association"
            )
        }
        return ReferenceLoaderImpl<SE, TE, TT>(sqlClient, prop)
    }

    open fun <SE, TE, TT : Table<TE>> list(prop: ImmutableProp): FilterableListLoader<SE, TE, TT> {
        if (!prop.isReferenceList(TargetLevel.ENTITY)) {
            throw IllegalArgumentException(
                "Cannot create list loader for \"$prop\", it is not entity list association"
            )
        }
        return ListLoaderImpl<SE, TE, TT>(sqlClient, prop)
    }
}
