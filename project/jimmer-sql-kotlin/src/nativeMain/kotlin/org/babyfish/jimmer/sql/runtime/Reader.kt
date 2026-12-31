package org.babyfish.jimmer.sql.runtime

import kotlin.jvm.JvmStatic
import org.babyfish.jimmer.runtime.DraftContext
import org.babyfish.jimmer.runtime.DraftSpi
import org.babyfish.jimmer.sql.ast.tuple.*
import org.babyfish.jimmer.sql.db.DbResultSet

/**
 * Native result reader contract over the database-neutral [DbResultSet].
 */
interface Reader<T> {

    fun read(rs: DbResultSet, ctx: Context): T

    fun skip(ctx: Context) {}

    class Context(
        draftContext: DraftContext?,
        @Suppress("UNUSED_PARAMETER") sqlClient: SqlClientImplementor
    ) {
        private var draftContext: DraftContext? = draftContext
        private var col: Int = 0

        fun draftContext(): DraftContext {
            var dc = draftContext
            if (dc == null) {
                dc = DraftContext(null)
                draftContext = dc
            }
            return dc
        }

        fun col(): Int = ++col

        fun addCol(delta: Int) {
            col += delta
        }

        fun resetCol() {
            col = 0
        }

        fun resolve(spi: DraftSpi): Any? = draftContext().resolveObject(spi)
    }

    companion object {

        @JvmStatic
        fun <T1, T2> tuple(
            reader1: Reader<T1>,
            reader2: Reader<T2>
        ): Reader<Tuple2<T1, T2>> = object : Reader<Tuple2<T1, T2>> {
            override fun skip(ctx: Context) {
                reader1.skip(ctx)
                reader2.skip(ctx)
            }

            override fun read(rs: DbResultSet, ctx: Context): Tuple2<T1, T2> =
                Tuple2(reader1.read(rs, ctx), reader2.read(rs, ctx))
        }

        @JvmStatic
        fun <T1, T2, T3> tuple(
            reader1: Reader<T1>,
            reader2: Reader<T2>,
            reader3: Reader<T3>
        ): Reader<Tuple3<T1, T2, T3>> = object : Reader<Tuple3<T1, T2, T3>> {
            override fun skip(ctx: Context) {
                reader1.skip(ctx)
                reader2.skip(ctx)
                reader3.skip(ctx)
            }

            override fun read(rs: DbResultSet, ctx: Context): Tuple3<T1, T2, T3> =
                Tuple3(reader1.read(rs, ctx), reader2.read(rs, ctx), reader3.read(rs, ctx))
        }

        @JvmStatic
        fun <T1, T2, T3, T4> tuple(
            reader1: Reader<T1>,
            reader2: Reader<T2>,
            reader3: Reader<T3>,
            reader4: Reader<T4>
        ): Reader<Tuple4<T1, T2, T3, T4>> = object : Reader<Tuple4<T1, T2, T3, T4>> {
            override fun skip(ctx: Context) {
                reader1.skip(ctx)
                reader2.skip(ctx)
                reader3.skip(ctx)
                reader4.skip(ctx)
            }

            override fun read(rs: DbResultSet, ctx: Context): Tuple4<T1, T2, T3, T4> =
                Tuple4(reader1.read(rs, ctx), reader2.read(rs, ctx), reader3.read(rs, ctx), reader4.read(rs, ctx))
        }

        @JvmStatic
        fun <T1, T2, T3, T4, T5> tuple(
            reader1: Reader<T1>,
            reader2: Reader<T2>,
            reader3: Reader<T3>,
            reader4: Reader<T4>,
            reader5: Reader<T5>
        ): Reader<Tuple5<T1, T2, T3, T4, T5>> = object : Reader<Tuple5<T1, T2, T3, T4, T5>> {
            override fun skip(ctx: Context) {
                reader1.skip(ctx)
                reader2.skip(ctx)
                reader3.skip(ctx)
                reader4.skip(ctx)
                reader5.skip(ctx)
            }

            override fun read(rs: DbResultSet, ctx: Context): Tuple5<T1, T2, T3, T4, T5> =
                Tuple5(reader1.read(rs, ctx), reader2.read(rs, ctx), reader3.read(rs, ctx), reader4.read(rs, ctx), reader5.read(rs, ctx))
        }

        @JvmStatic
        fun <T1, T2, T3, T4, T5, T6> tuple(
            reader1: Reader<T1>,
            reader2: Reader<T2>,
            reader3: Reader<T3>,
            reader4: Reader<T4>,
            reader5: Reader<T5>,
            reader6: Reader<T6>
        ): Reader<Tuple6<T1, T2, T3, T4, T5, T6>> = object : Reader<Tuple6<T1, T2, T3, T4, T5, T6>> {
            override fun skip(ctx: Context) {
                reader1.skip(ctx)
                reader2.skip(ctx)
                reader3.skip(ctx)
                reader4.skip(ctx)
                reader5.skip(ctx)
                reader6.skip(ctx)
            }

            override fun read(rs: DbResultSet, ctx: Context): Tuple6<T1, T2, T3, T4, T5, T6> =
                Tuple6(reader1.read(rs, ctx), reader2.read(rs, ctx), reader3.read(rs, ctx), reader4.read(rs, ctx), reader5.read(rs, ctx), reader6.read(rs, ctx))
        }

        @JvmStatic
        fun <T1, T2, T3, T4, T5, T6, T7> tuple(
            reader1: Reader<T1>,
            reader2: Reader<T2>,
            reader3: Reader<T3>,
            reader4: Reader<T4>,
            reader5: Reader<T5>,
            reader6: Reader<T6>,
            reader7: Reader<T7>
        ): Reader<Tuple7<T1, T2, T3, T4, T5, T6, T7>> = object : Reader<Tuple7<T1, T2, T3, T4, T5, T6, T7>> {
            override fun skip(ctx: Context) {
                reader1.skip(ctx)
                reader2.skip(ctx)
                reader3.skip(ctx)
                reader4.skip(ctx)
                reader5.skip(ctx)
                reader6.skip(ctx)
                reader7.skip(ctx)
            }

            override fun read(rs: DbResultSet, ctx: Context): Tuple7<T1, T2, T3, T4, T5, T6, T7> =
                Tuple7(reader1.read(rs, ctx), reader2.read(rs, ctx), reader3.read(rs, ctx), reader4.read(rs, ctx), reader5.read(rs, ctx), reader6.read(rs, ctx), reader7.read(rs, ctx))
        }

        @JvmStatic
        fun <T1, T2, T3, T4, T5, T6, T7, T8> tuple(
            reader1: Reader<T1>,
            reader2: Reader<T2>,
            reader3: Reader<T3>,
            reader4: Reader<T4>,
            reader5: Reader<T5>,
            reader6: Reader<T6>,
            reader7: Reader<T7>,
            reader8: Reader<T8>
        ): Reader<Tuple8<T1, T2, T3, T4, T5, T6, T7, T8>> = object : Reader<Tuple8<T1, T2, T3, T4, T5, T6, T7, T8>> {
            override fun skip(ctx: Context) {
                reader1.skip(ctx)
                reader2.skip(ctx)
                reader3.skip(ctx)
                reader4.skip(ctx)
                reader5.skip(ctx)
                reader6.skip(ctx)
                reader7.skip(ctx)
                reader8.skip(ctx)
            }

            override fun read(rs: DbResultSet, ctx: Context): Tuple8<T1, T2, T3, T4, T5, T6, T7, T8> =
                Tuple8(reader1.read(rs, ctx), reader2.read(rs, ctx), reader3.read(rs, ctx), reader4.read(rs, ctx), reader5.read(rs, ctx), reader6.read(rs, ctx), reader7.read(rs, ctx), reader8.read(rs, ctx))
        }

        @JvmStatic
        fun <T1, T2, T3, T4, T5, T6, T7, T8, T9> tuple(
            reader1: Reader<T1>,
            reader2: Reader<T2>,
            reader3: Reader<T3>,
            reader4: Reader<T4>,
            reader5: Reader<T5>,
            reader6: Reader<T6>,
            reader7: Reader<T7>,
            reader8: Reader<T8>,
            reader9: Reader<T9>
        ): Reader<Tuple9<T1, T2, T3, T4, T5, T6, T7, T8, T9>> = object : Reader<Tuple9<T1, T2, T3, T4, T5, T6, T7, T8, T9>> {
            override fun skip(ctx: Context) {
                reader1.skip(ctx)
                reader2.skip(ctx)
                reader3.skip(ctx)
                reader4.skip(ctx)
                reader5.skip(ctx)
                reader6.skip(ctx)
                reader7.skip(ctx)
                reader8.skip(ctx)
                reader9.skip(ctx)
            }

            override fun read(rs: DbResultSet, ctx: Context): Tuple9<T1, T2, T3, T4, T5, T6, T7, T8, T9> =
                Tuple9(reader1.read(rs, ctx), reader2.read(rs, ctx), reader3.read(rs, ctx), reader4.read(rs, ctx), reader5.read(rs, ctx), reader6.read(rs, ctx), reader7.read(rs, ctx), reader8.read(rs, ctx), reader9.read(rs, ctx))
        }
    }
}
