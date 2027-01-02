package org.babyfish.jimmer.sql.ast.query

import org.babyfish.jimmer.sql.ast.impl.query.MergedBaseQueryImpl
import org.babyfish.jimmer.sql.ast.impl.query.RecursiveBaseQueryCreator
import org.babyfish.jimmer.sql.ast.table.spi.TableLike

interface TypedBaseQuery<T : TableLike<*>> {

    fun asBaseTable(): T

    fun asCteBaseTable(): T

    companion object {

        @JvmStatic
        @SafeVarargs
        fun <T : TableLike<*>> union(vararg queries: TypedBaseQuery<T>): TypedBaseQuery<T> =
            MergedBaseQueryImpl.of("union", *queries)

        @JvmStatic
        @SafeVarargs
        fun <T : TableLike<*>> unionAll(vararg queries: TypedBaseQuery<T>): TypedBaseQuery<T> =
            MergedBaseQueryImpl.of("union all", *queries)

        @JvmStatic
        @SafeVarargs
        fun <T : TableLike<*>> unionAllRecursively(
            query: TypedBaseQuery<T>,
            vararg recursiveBaseQueryCreators: RecursiveBaseQueryCreator<T>
        ): TypedBaseQuery<T> =
            MergedBaseQueryImpl.of(query, *recursiveBaseQueryCreators)

        @JvmStatic
        @SafeVarargs
        fun <T : TableLike<*>> minus(vararg queries: TypedBaseQuery<T>): TypedBaseQuery<T> =
            MergedBaseQueryImpl.of("minus", *queries)

        @JvmStatic
        @SafeVarargs
        fun <T : TableLike<*>> intersect(vararg queries: TypedBaseQuery<T>): TypedBaseQuery<T> =
            MergedBaseQueryImpl.of("intersect", *queries)
    }
}
