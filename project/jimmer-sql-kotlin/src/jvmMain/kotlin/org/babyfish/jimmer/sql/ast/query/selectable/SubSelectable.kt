package org.babyfish.jimmer.sql.ast.query.selectable

import org.babyfish.jimmer.sql.ast.*
import org.babyfish.jimmer.sql.ast.query.ConfigurableSubQuery
import org.babyfish.jimmer.sql.ast.tuple.*
import java.time.temporal.Temporal
import java.util.Date

interface SubSelectable {

    fun <R> select(
        selection: Selection<R>
    ): ConfigurableSubQuery<R>

    fun select(
        selection: StringExpression
    ): ConfigurableSubQuery.Str

    fun <T : Comparable<*>> select(
        selection: ComparableExpression<T>
    ): ConfigurableSubQuery.Cmp<T>

    fun <N> select(
        selection: NumericExpression<N>
    ): ConfigurableSubQuery.Num<N>
        where N : Number, N : Comparable<N>

    fun <T : Date> select(
        selection: DateExpression<T>
    ): ConfigurableSubQuery.Dt<T>

    fun <T> select(
        selection: TemporalExpression<T>
    ): ConfigurableSubQuery.Tp<T>
        where T : Temporal, T : Comparable<*>

    fun <T1, T2> select(
        selection1: Selection<T1>,
        selection2: Selection<T2>
    ): ConfigurableSubQuery<Tuple2<T1, T2>>

    fun <T1, T2, T3> select(
        selection1: Selection<T1>,
        selection2: Selection<T2>,
        selection3: Selection<T3>
    ): ConfigurableSubQuery<Tuple3<T1, T2, T3>>

    fun <T1, T2, T3, T4> select(
        selection1: Selection<T1>,
        selection2: Selection<T2>,
        selection3: Selection<T3>,
        selection4: Selection<T4>
    ): ConfigurableSubQuery<Tuple4<T1, T2, T3, T4>>

    fun <T1, T2, T3, T4, T5> select(
        selection1: Selection<T1>,
        selection2: Selection<T2>,
        selection3: Selection<T3>,
        selection4: Selection<T4>,
        selection5: Selection<T5>
    ): ConfigurableSubQuery<Tuple5<T1, T2, T3, T4, T5>>

    fun <T1, T2, T3, T4, T5, T6> select(
        selection1: Selection<T1>,
        selection2: Selection<T2>,
        selection3: Selection<T3>,
        selection4: Selection<T4>,
        selection5: Selection<T5>,
        selection6: Selection<T6>
    ): ConfigurableSubQuery<Tuple6<T1, T2, T3, T4, T5, T6>>

    fun <T1, T2, T3, T4, T5, T6, T7> select(
        selection1: Selection<T1>,
        selection2: Selection<T2>,
        selection3: Selection<T3>,
        selection4: Selection<T4>,
        selection5: Selection<T5>,
        selection6: Selection<T6>,
        selection7: Selection<T7>
    ): ConfigurableSubQuery<Tuple7<T1, T2, T3, T4, T5, T6, T7>>

    fun <T1, T2, T3, T4, T5, T6, T7, T8> select(
        selection1: Selection<T1>,
        selection2: Selection<T2>,
        selection3: Selection<T3>,
        selection4: Selection<T4>,
        selection5: Selection<T5>,
        selection6: Selection<T6>,
        selection7: Selection<T7>,
        selection8: Selection<T8>
    ): ConfigurableSubQuery<Tuple8<T1, T2, T3, T4, T5, T6, T7, T8>>

    fun <T1, T2, T3, T4, T5, T6, T7, T8, T9> select(
        selection1: Selection<T1>,
        selection2: Selection<T2>,
        selection3: Selection<T3>,
        selection4: Selection<T4>,
        selection5: Selection<T5>,
        selection6: Selection<T6>,
        selection7: Selection<T7>,
        selection8: Selection<T8>,
        selection9: Selection<T9>
    ): ConfigurableSubQuery<Tuple9<T1, T2, T3, T4, T5, T6, T7, T8, T9>>

    fun selectString(selection: Selection<String>): ConfigurableSubQuery.Str =
        select(selection) as ConfigurableSubQuery.Str

    fun <N> selectNumber(selection: Selection<N>): ConfigurableSubQuery.Num<N>
        where N : Number, N : Comparable<N> =
        select(selection) as ConfigurableSubQuery.Num<N>

    fun <T : Comparable<T>> selectComparable(selection: Selection<T>): ConfigurableSubQuery.Cmp<T> =
        select(selection) as ConfigurableSubQuery.Cmp<T>

    fun selectCount(): ConfigurableSubQuery.Num<Long> =
        selectNumber(Expression.rowCount())
}
