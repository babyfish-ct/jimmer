package org.babyfish.jimmer.sql.loader.graphql

import org.babyfish.jimmer.meta.TypedProp
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.compat.PlatformClass
import org.babyfish.jimmer.sql.compat.PlatformFunction

/**
 * This interface is designed for Spring-GraphQL;
 *
 * - If you use GraphQL, please use this interface, not ObjectFetcher
 * - If you do not use GraphQL, please use Object Fetcher, not this interface
 */
interface Loaders {

    fun <S, T> value(prop: TypedProp.Scalar<S, T>): ValueLoader<S, T>

    fun <S, T> reference(prop: TypedProp.Reference<S, T>): ReferenceLoader<S, T>

    fun <S, T> list(prop: TypedProp.ReferenceList<S, T>): ListLoader<S, T>

    fun <SE, ST : Table<SE>, TE, TT : Table<TE>> reference(
        sourceTableType: PlatformClass<ST>,
        block: PlatformFunction<ST, TT>
    ): FilterableReferenceLoader<SE, TE, TT>

    fun <SE, ST : Table<SE>, TE, TT : Table<TE>> list(
        sourceTableType: PlatformClass<ST>,
        block: PlatformFunction<ST, TT>
    ): FilterableListLoader<SE, TE, TT>
}
