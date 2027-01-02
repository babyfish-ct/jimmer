package org.babyfish.jimmer.sql.ast.query

import org.babyfish.jimmer.sql.ast.SelectionExecutable
import org.babyfish.jimmer.sql.ast.impl.query.MergedTypedRootQueryImpl
import org.babyfish.jimmer.sql.ast.impl.query.TypedRootQueryImplementor
import org.babyfish.jimmer.sql.exception.EmptyResultException
import org.babyfish.jimmer.sql.exception.TooManyResultsException
import java.sql.Connection
import java.util.Optional
import java.util.function.Consumer
import java.util.function.Function

interface TypedRootQuery<R> : SelectionExecutable<R> {

    /**
     * @deprecated Please view the static method `union(TypedRootQuery[])`
     */
    @Deprecated("Please view the static method union(TypedRootQuery[])")
    fun union(other: TypedRootQuery<R>): TypedRootQuery<R> =
        TypedRootQuery.union(this, other)

    /**
     * @deprecated Please view the static method `unionAll(TypedRootQuery[])`
     */
    @Deprecated("Please view the static method unionAll(TypedRootQuery[])")
    fun unionAll(other: TypedRootQuery<R>): TypedRootQuery<R> =
        TypedRootQuery.unionAll(this, other)

    /**
     * @deprecated Please view the static method `minus(TypedRootQuery[])`
     */
    @Deprecated("Please view the static method minus(TypedRootQuery[])")
    fun minus(other: TypedRootQuery<R>): TypedRootQuery<R> =
        TypedRootQuery.minus(this, other)

    /**
     * @deprecated Please view the static method `intersect(TypedRootQuery[])`
     */
    @Deprecated("Please view the static method intersect(TypedRootQuery[])")
    fun intersect(other: TypedRootQuery<R>): TypedRootQuery<R> =
        TypedRootQuery.intersect(this, other)

    fun fetchOne(): R = fetchOne(null)

    fun fetchOne(con: Connection?): R {
        val list = if (this is TypedRootQueryImplementor<*>) {
            (this as TypedRootQueryImplementor<R>).withLimit(2).execute(con)
        } else {
            execute(con)
        }
        if (list.isEmpty()) {
            throw EmptyResultException()
        }
        if (list.size > 1) {
            throw TooManyResultsException()
        }
        return list[0]
    }

    fun fetchOneOrNull(): R? = fetchOneOrNull(null)

    fun fetchOneOrNull(con: Connection?): R? {
        val list = if (this is TypedRootQueryImplementor<*>) {
            (this as TypedRootQueryImplementor<R>).withLimit(2).execute(con)
        } else {
            execute(con)
        }
        if (list.isEmpty()) {
            return null
        }
        if (list.size > 1) {
            throw TooManyResultsException()
        }
        return list[0]
    }

    fun fetchFirst(): R = fetchFirst(null)

    fun fetchFirst(con: Connection?): R {
        val list = if (this is TypedRootQueryImplementor<*>) {
            (this as TypedRootQueryImplementor<R>).withLimit(1).execute(con)
        } else {
            execute(con)
        }
        if (list.isEmpty()) {
            throw EmptyResultException()
        }
        return list[0]
    }

    fun fetchFirstOrNull(): R? = fetchFirstOrNull(null)

    fun fetchFirstOrNull(con: Connection?): R? {
        val list = if (this is TypedRootQueryImplementor<*>) {
            (this as TypedRootQueryImplementor<R>).withLimit(1).execute(con)
        } else {
            execute(con)
        }
        if (list.isEmpty()) {
            return null
        }
        return list[0]
    }

    @Suppress("UNCHECKED_CAST")
    fun fetchOptional(): Optional<R> =
        Optional.ofNullable(fetchOneOrNull()) as Optional<R>

    @Suppress("UNCHECKED_CAST")
    fun fetchOptional(con: Connection?): Optional<R> =
        Optional.ofNullable(fetchOneOrNull(con)) as Optional<R>

    fun <X> map(mapper: Function<R, X>): List<X> = map(null, mapper)

    fun <X> map(con: Connection?, mapper: Function<R, X>): List<X>

    fun forEach(consumer: Consumer<R>) {
        forEach(null, -1, consumer)
    }

    fun forEach(con: Connection?, consumer: Consumer<R>) {
        forEach(con, -1, consumer)
    }

    fun forEach(batchSize: Int, consumer: Consumer<R>) {
        forEach(null, batchSize, consumer)
    }

    fun forEach(con: Connection?, batchSize: Int, consumer: Consumer<R>)

    companion object {

        @JvmStatic
        @SafeVarargs
        fun <R> union(vararg queries: TypedRootQuery<R>): TypedRootQuery<R> =
            MergedTypedRootQueryImpl.of("union", *queries)

        @JvmStatic
        @SafeVarargs
        fun <R> unionAll(vararg queries: TypedRootQuery<R>): TypedRootQuery<R> =
            MergedTypedRootQueryImpl.of("union all", *queries)

        @JvmStatic
        @SafeVarargs
        fun <R> minus(vararg queries: TypedRootQuery<R>): TypedRootQuery<R> =
            MergedTypedRootQueryImpl.of("minus", *queries)

        @JvmStatic
        @SafeVarargs
        fun <R> intersect(vararg queries: TypedRootQuery<R>): TypedRootQuery<R> =
            MergedTypedRootQueryImpl.of("intersect", *queries)
    }
}
