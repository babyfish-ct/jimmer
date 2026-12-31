package org.babyfish.jimmer.sql.ast.query

import org.babyfish.jimmer.lang.NewChain
import org.babyfish.jimmer.sql.ast.*
import org.babyfish.jimmer.sql.ast.embedded.AbstractTypedEmbeddedPropExpression
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.ast.table.base.*
import org.babyfish.jimmer.sql.ast.table.spi.TableExProxy
import org.babyfish.jimmer.sql.ast.table.spi.TableLike
import java.time.temporal.Temporal
import java.util.Date

interface ConfigurableBaseQuery<T : TableLike<*>> : TypedBaseQuery<T> {

    @NewChain
    fun distinct(): ConfigurableBaseQuery<T>

    @NewChain
    fun limit(limit: Int): ConfigurableBaseQuery<T>

    @NewChain
    fun offset(offset: Long): ConfigurableBaseQuery<T>

    @NewChain
    fun limit(limit: Int, offset: Long): ConfigurableBaseQuery<T>

    @NewChain
    fun hint(hint: String?): ConfigurableBaseQuery<T>

    interface Query1<S1 : Selection<*>> : ConfigurableBaseQuery<BaseTable1<S1>> {

        fun <T : Table<*>> addSelect(table: T): Query2<S1, T>

        @Suppress("UNCHECKED_CAST")
        fun <T : Table<*>, TEX : TableExProxy<*, T>> addSelect(table: TEX): Query2<S1, T> =
            addSelect(table as T)

        fun <T : AbstractTypedEmbeddedPropExpression<*>> addSelect(expr: T): Query2<S1, T>

        fun <V> addSelect(expr: Expression<V>): Query2<S1, Expression<V>>

        fun addSelect(expr: StringExpression): Query2<S1, StringExpression>

        fun <V> addSelect(expr: NumericExpression<V>): Query2<S1, NumericExpression<V>>
            where V : Number, V : Comparable<V>

        fun <V : Comparable<*>> addSelect(expr: ComparableExpression<V>): Query2<S1, ComparableExpression<V>>

        fun <V : Date> addSelect(expr: DateExpression<V>): Query2<S1, DateExpression<V>>

        fun <V> addSelect(expr: TemporalExpression<V>): Query2<S1, TemporalExpression<V>>
            where V : Temporal, V : Comparable<*>
    }

    interface Query2<S1 : Selection<*>, S2 : Selection<*>> :
        ConfigurableBaseQuery<BaseTable2<S1, S2>> {

        fun <T : Table<*>> addSelect(table: T): Query3<S1, S2, T>

        @Suppress("UNCHECKED_CAST")
        fun <T : Table<*>, TEX : TableExProxy<*, T>> addSelect(table: TEX): Query3<S1, S2, T> =
            addSelect(table as T)

        fun <T : AbstractTypedEmbeddedPropExpression<*>> addSelect(expr: T): Query3<S1, S2, T>

        fun <V> addSelect(expr: Expression<V>): Query3<S1, S2, Expression<V>>

        fun addSelect(expr: StringExpression): Query3<S1, S2, StringExpression>

        fun <V> addSelect(expr: NumericExpression<V>): Query3<S1, S2, NumericExpression<V>>
            where V : Number, V : Comparable<V>

        fun <V : Comparable<*>> addSelect(expr: ComparableExpression<V>): Query3<S1, S2, ComparableExpression<V>>

        fun <V : Date> addSelect(expr: DateExpression<V>): Query3<S1, S2, DateExpression<V>>

        fun <V> addSelect(expr: TemporalExpression<V>): Query3<S1, S2, TemporalExpression<V>>
            where V : Temporal, V : Comparable<*>
    }

    interface Query3<S1 : Selection<*>, S2 : Selection<*>, S3 : Selection<*>> :
        ConfigurableBaseQuery<BaseTable3<S1, S2, S3>> {

        fun <T : Table<*>> addSelect(table: T): Query4<S1, S2, S3, T>

        @Suppress("UNCHECKED_CAST")
        fun <T : Table<*>, TEX : TableExProxy<*, T>> addSelect(table: TEX): Query4<S1, S2, S3, T> =
            addSelect(table as T)

        fun <T : AbstractTypedEmbeddedPropExpression<*>> addSelect(expr: T): Query4<S1, S2, S3, T>

        fun <V> addSelect(expr: Expression<V>): Query4<S1, S2, S3, Expression<V>>

        fun addSelect(expr: StringExpression): Query4<S1, S2, S3, StringExpression>

        fun <V> addSelect(expr: NumericExpression<V>): Query4<S1, S2, S3, NumericExpression<V>>
            where V : Number, V : Comparable<V>

        fun <V : Comparable<*>> addSelect(expr: ComparableExpression<V>): Query4<S1, S2, S3, ComparableExpression<V>>

        fun <V : Date> addSelect(expr: DateExpression<V>): Query4<S1, S2, S3, DateExpression<V>>

        fun <V> addSelect(expr: TemporalExpression<V>): Query4<S1, S2, S3, TemporalExpression<V>>
            where V : Temporal, V : Comparable<*>
    }

    interface Query4<
        S1 : Selection<*>,
        S2 : Selection<*>,
        S3 : Selection<*>,
        S4 : Selection<*>
    > : ConfigurableBaseQuery<BaseTable4<S1, S2, S3, S4>> {

        fun <T : Table<*>> addSelect(table: T): Query5<S1, S2, S3, S4, T>

        @Suppress("UNCHECKED_CAST")
        fun <T : Table<*>, TEX : TableExProxy<*, T>> addSelect(table: TEX): Query5<S1, S2, S3, S4, T> =
            addSelect(table as T)

        fun <T : AbstractTypedEmbeddedPropExpression<*>> addSelect(expr: T): Query5<S1, S2, S3, S4, T>

        fun <V> addSelect(expr: Expression<V>): Query5<S1, S2, S3, S4, Expression<V>>

        fun addSelect(expr: StringExpression): Query5<S1, S2, S3, S4, StringExpression>

        fun <V> addSelect(expr: NumericExpression<V>): Query5<S1, S2, S3, S4, NumericExpression<V>>
            where V : Number, V : Comparable<V>

        fun <V : Comparable<*>> addSelect(expr: ComparableExpression<V>): Query5<S1, S2, S3, S4, ComparableExpression<V>>

        fun <V : Date> addSelect(expr: DateExpression<V>): Query5<S1, S2, S3, S4, DateExpression<V>>

        fun <V> addSelect(expr: TemporalExpression<V>): Query5<S1, S2, S3, S4, TemporalExpression<V>>
            where V : Temporal, V : Comparable<*>
    }

    interface Query5<
        S1 : Selection<*>,
        S2 : Selection<*>,
        S3 : Selection<*>,
        S4 : Selection<*>,
        S5 : Selection<*>
    > : ConfigurableBaseQuery<BaseTable5<S1, S2, S3, S4, S5>> {

        fun <T : Table<*>> addSelect(table: T): Query6<S1, S2, S3, S4, S5, T>

        @Suppress("UNCHECKED_CAST")
        fun <T : Table<*>, TEX : TableExProxy<*, T>> addSelect(table: TEX): Query6<S1, S2, S3, S4, S5, T> =
            addSelect(table as T)

        fun <T : AbstractTypedEmbeddedPropExpression<*>> addSelect(expr: T): Query6<S1, S2, S3, S4, S5, T>

        fun <V> addSelect(expr: Expression<V>): Query6<S1, S2, S3, S4, S5, Expression<V>>

        fun addSelect(expr: StringExpression): Query6<S1, S2, S3, S4, S5, StringExpression>

        fun <V> addSelect(expr: NumericExpression<V>): Query6<S1, S2, S3, S4, S5, NumericExpression<V>>
            where V : Number, V : Comparable<V>

        fun <V : Comparable<*>> addSelect(expr: ComparableExpression<V>): Query6<S1, S2, S3, S4, S5, ComparableExpression<V>>

        fun <V : Date> addSelect(expr: DateExpression<V>): Query6<S1, S2, S3, S4, S5, DateExpression<V>>

        fun <V> addSelect(expr: TemporalExpression<V>): Query6<S1, S2, S3, S4, S5, TemporalExpression<V>>
            where V : Temporal, V : Comparable<*>
    }

    interface Query6<
        S1 : Selection<*>,
        S2 : Selection<*>,
        S3 : Selection<*>,
        S4 : Selection<*>,
        S5 : Selection<*>,
        S6 : Selection<*>
    > : ConfigurableBaseQuery<BaseTable6<S1, S2, S3, S4, S5, S6>> {

        fun <T : Table<*>> addSelect(table: T): Query7<S1, S2, S3, S4, S5, S6, T>

        @Suppress("UNCHECKED_CAST")
        fun <T : Table<*>, TEX : TableExProxy<*, T>> addSelect(table: TEX): Query7<S1, S2, S3, S4, S5, S6, T> =
            addSelect(table as T)

        fun <T : AbstractTypedEmbeddedPropExpression<*>> addSelect(expr: T): Query7<S1, S2, S3, S4, S5, S6, T>

        fun <V> addSelect(expr: Expression<V>): Query7<S1, S2, S3, S4, S5, S6, Expression<V>>

        fun addSelect(expr: StringExpression): Query7<S1, S2, S3, S4, S5, S6, StringExpression>

        fun <V> addSelect(expr: NumericExpression<V>): Query7<S1, S2, S3, S4, S5, S6, NumericExpression<V>>
            where V : Number, V : Comparable<V>

        fun <V : Comparable<*>> addSelect(expr: ComparableExpression<V>): Query7<S1, S2, S3, S4, S5, S6, ComparableExpression<V>>

        fun <V : Date> addSelect(expr: DateExpression<V>): Query7<S1, S2, S3, S4, S5, S6, DateExpression<V>>

        fun <V> addSelect(expr: TemporalExpression<V>): Query7<S1, S2, S3, S4, S5, S6, TemporalExpression<V>>
            where V : Temporal, V : Comparable<*>
    }

    interface Query7<
        S1 : Selection<*>,
        S2 : Selection<*>,
        S3 : Selection<*>,
        S4 : Selection<*>,
        S5 : Selection<*>,
        S6 : Selection<*>,
        S7 : Selection<*>
    > : ConfigurableBaseQuery<BaseTable7<S1, S2, S3, S4, S5, S6, S7>> {

        fun <T : Table<*>> addSelect(table: T): Query8<S1, S2, S3, S4, S5, S6, S7, T>

        @Suppress("UNCHECKED_CAST")
        fun <T : Table<*>, TEX : TableExProxy<*, T>> addSelect(table: TEX): Query8<S1, S2, S3, S4, S5, S6, S7, T> =
            addSelect(table as T)

        fun <T : AbstractTypedEmbeddedPropExpression<*>> addSelect(expr: T): Query8<S1, S2, S3, S4, S5, S6, S7, T>

        fun <V> addSelect(expr: Expression<V>): Query8<S1, S2, S3, S4, S5, S6, S7, Expression<V>>

        fun addSelect(expr: StringExpression): Query8<S1, S2, S3, S4, S5, S6, S7, StringExpression>

        fun <V> addSelect(expr: NumericExpression<V>): Query8<S1, S2, S3, S4, S5, S6, S7, NumericExpression<V>>
            where V : Number, V : Comparable<V>

        fun <V : Comparable<*>> addSelect(expr: ComparableExpression<V>): Query8<S1, S2, S3, S4, S5, S6, S7, ComparableExpression<V>>

        fun <V : Date> addSelect(expr: DateExpression<V>): Query8<S1, S2, S3, S4, S5, S6, S7, DateExpression<V>>

        fun <V> addSelect(expr: TemporalExpression<V>): Query8<S1, S2, S3, S4, S5, S6, S7, TemporalExpression<V>>
            where V : Temporal, V : Comparable<*>
    }

    interface Query8<
        S1 : Selection<*>,
        S2 : Selection<*>,
        S3 : Selection<*>,
        S4 : Selection<*>,
        S5 : Selection<*>,
        S6 : Selection<*>,
        S7 : Selection<*>,
        S8 : Selection<*>
    > : ConfigurableBaseQuery<BaseTable8<S1, S2, S3, S4, S5, S6, S7, S8>> {

        fun <T : Table<*>> addSelect(table: T): Query9<S1, S2, S3, S4, S5, S6, S7, S8, T>

        @Suppress("UNCHECKED_CAST")
        fun <T : Table<*>, TEX : TableExProxy<*, T>> addSelect(table: TEX): Query9<S1, S2, S3, S4, S5, S6, S7, S8, T> =
            addSelect(table as T)

        fun <T : AbstractTypedEmbeddedPropExpression<*>> addSelect(expr: T): Query9<S1, S2, S3, S4, S5, S6, S7, S8, T>

        fun <V> addSelect(expr: Expression<V>): Query9<S1, S2, S3, S4, S5, S6, S7, S8, Expression<V>>

        fun addSelect(expr: StringExpression): Query9<S1, S2, S3, S4, S5, S6, S7, S8, StringExpression>

        fun <V> addSelect(expr: NumericExpression<V>): Query9<S1, S2, S3, S4, S5, S6, S7, S8, NumericExpression<V>>
            where V : Number, V : Comparable<V>

        fun <V : Comparable<*>> addSelect(expr: ComparableExpression<V>): Query9<S1, S2, S3, S4, S5, S6, S7, S8, ComparableExpression<V>>

        fun <V : Date> addSelect(expr: DateExpression<V>): Query9<S1, S2, S3, S4, S5, S6, S7, S8, DateExpression<V>>

        fun <V> addSelect(expr: TemporalExpression<V>): Query9<S1, S2, S3, S4, S5, S6, S7, S8, TemporalExpression<V>>
            where V : Temporal, V : Comparable<*>
    }

    interface Query9<
        S1 : Selection<*>,
        S2 : Selection<*>,
        S3 : Selection<*>,
        S4 : Selection<*>,
        S5 : Selection<*>,
        S6 : Selection<*>,
        S7 : Selection<*>,
        S8 : Selection<*>,
        S9 : Selection<*>
    > : ConfigurableBaseQuery<BaseTable9<S1, S2, S3, S4, S5, S6, S7, S8, S9>>
}
