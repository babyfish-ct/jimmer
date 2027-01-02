package org.babyfish.jimmer.sql.ast.impl.base

import org.babyfish.jimmer.sql.ast.ComparableExpression
import org.babyfish.jimmer.sql.ast.DateExpression
import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.NumericExpression
import org.babyfish.jimmer.sql.ast.PropExpression
import org.babyfish.jimmer.sql.ast.Selection
import org.babyfish.jimmer.sql.ast.StringExpression
import org.babyfish.jimmer.sql.ast.TemporalExpression
import org.babyfish.jimmer.sql.ast.embedded.AbstractTypedEmbeddedPropExpression
import org.babyfish.jimmer.sql.ast.impl.ComparableExpressionImplementor
import org.babyfish.jimmer.sql.ast.impl.DateExpressionImplementor
import org.babyfish.jimmer.sql.ast.impl.ExpressionImplementor
import org.babyfish.jimmer.sql.ast.impl.NumericExpressionImplementor
import org.babyfish.jimmer.sql.ast.impl.StringExpressionImplementor
import org.babyfish.jimmer.sql.ast.impl.TemporalExpressionImplementor
import org.babyfish.jimmer.sql.ast.impl.table.TableImplementor
import org.babyfish.jimmer.sql.ast.table.BaseTable
import org.babyfish.jimmer.sql.ast.table.spi.PropExpressionImplementor
import org.babyfish.jimmer.sql.ast.table.spi.TableProxy
import java.time.LocalDate
import java.time.temporal.Temporal
import java.util.Date

class BaseTableSelections private constructor() {

    companion object {

        @JvmStatic
        @Suppress("UNCHECKED_CAST")
        fun <T : Selection<*>> of(
            selection: T,
            baseTable: BaseTable,
            index: Int
        ): T {
            if (selection is TableProxy<*>) {
                return of(selection, baseTable, index) as T
            }
            if (selection is TableImplementor<*>) {
                return of(selection, baseTable, index) as T
            }
            if (selection is Expression<*>) {
                return of(selection as Expression<Any?>, baseTable, index) as T
            }
            throw IllegalArgumentException("base query can only select table or expression")
        }

        @JvmStatic
        @Suppress("UNCHECKED_CAST")
        fun <T : TableProxy<*>> of(
            table: T,
            baseTable: BaseTable,
            index: Int
        ): T {
            return table.__baseTableOwner(BaseTableOwner(baseTable, index)) as T
        }

        @JvmStatic
        fun of(
            table: TableImplementor<*>,
            baseTable: BaseTable,
            index: Int
        ): TableImplementor<*> =
            table.baseTableOwner(BaseTableOwner(baseTable, index))

        @JvmStatic
        @Suppress("UNCHECKED_CAST")
        fun <T> of(
            expr: Expression<T>,
            baseTable: BaseTable,
            index: Int
        ): Expression<T> {
            if (expr is ComparableExpression<*>) {
                return of(expr, baseTable, index) as Expression<T>
            }
            return BaseTableExpression(expr as ExpressionImplementor<T>, BaseTableOwner(baseTable, index))
        }

        @JvmStatic
        @Suppress("UNCHECKED_CAST")
        fun <T : Comparable<*>> of(
            expr: ComparableExpression<T>,
            baseTable: BaseTable,
            index: Int
        ): ComparableExpression<T> {
            val owner = BaseTableOwner(baseTable, index)
            if (expr is StringExpression) {
                return BaseTableExpression.Str(expr as StringExpressionImplementor, owner) as ComparableExpression<T>
            }
            if (expr is NumericExpression<*>) {
                return BaseTableExpression.Num(expr as NumericExpressionImplementor<Int>, owner) as ComparableExpression<T>
            }
            if (expr is DateExpression<*>) {
                return BaseTableExpression.Dt(expr as DateExpressionImplementor<Date>, owner) as ComparableExpression<T>
            }
            if (expr is TemporalExpression<*>) {
                return BaseTableExpression.Tp(expr as TemporalExpressionImplementor<LocalDate>, owner) as ComparableExpression<T>
            }
            return BaseTableExpression.Cmp(expr as ComparableExpressionImplementor<T>, owner)
        }

        @JvmStatic
        fun of(
            expr: StringExpression,
            baseTable: BaseTable,
            index: Int
        ): StringExpression {
            val owner = BaseTableOwner(baseTable, index)
            return BaseTableExpression.Str(expr as StringExpressionImplementor, owner)
        }

        @JvmStatic
        fun <N> of(
            expr: NumericExpression<N>,
            baseTable: BaseTable,
            index: Int
        ): NumericExpression<N> where N : Number, N : Comparable<N> {
            val owner = BaseTableOwner(baseTable, index)
            return BaseTableExpression.Num(expr as NumericExpressionImplementor<N>, owner)
        }

        @JvmStatic
        fun <T : Date> of(
            expr: DateExpression<T>,
            baseTable: BaseTable,
            index: Int
        ): DateExpression<T> {
            val owner = BaseTableOwner(baseTable, index)
            return BaseTableExpression.Dt(expr as DateExpressionImplementor<T>, owner)
        }

        @JvmStatic
        fun <T> of(
            expr: TemporalExpression<T>,
            baseTable: BaseTable,
            index: Int
        ): TemporalExpression<T> where T : Temporal, T : Comparable<*> {
            val owner = BaseTableOwner(baseTable, index)
            return BaseTableExpression.Tp(expr as TemporalExpressionImplementor<T>, owner)
        }

        @JvmStatic
        fun <T> of(
            expr: PropExpression<T>,
            baseTable: BaseTable,
            index: Int
        ): PropExpression<T> = of(expr, BaseTableOwner(baseTable, index))

        @JvmStatic
        @Suppress("UNCHECKED_CAST")
        fun <T> of(
            expr: PropExpression<T>,
            owner: BaseTableOwner
        ): PropExpression<T> {
            if (expr is AbstractTypedEmbeddedPropExpression<*>) {
                return expr.__baseTableOwner(owner) as PropExpression<T>
            }
            if (expr is PropExpression.Cmp<*>) {
                return of(expr, owner) as PropExpression<T>
            }
            return BaseTablePropExpression(expr as PropExpressionImplementor<T>, owner)
        }

        @JvmStatic
        @Suppress("UNCHECKED_CAST")
        fun <T : Comparable<*>> of(
            expr: PropExpression.Cmp<T>,
            baseTable: BaseTable,
            index: Int
        ): PropExpression.Cmp<T> = of(expr, BaseTableOwner(baseTable, index))

        @JvmStatic
        @Suppress("UNCHECKED_CAST")
        fun <T : Comparable<*>> of(
            expr: PropExpression.Cmp<T>,
            owner: BaseTableOwner
        ): PropExpression.Cmp<T> {
            if (expr is PropExpression.Str) {
                return BaseTablePropExpression.Str(expr as PropExpressionImplementor<String>, owner) as PropExpression.Cmp<T>
            }
            if (expr is NumericExpression<*>) {
                return BaseTablePropExpression.Num(expr as PropExpressionImplementor<Int>, owner) as PropExpression.Cmp<T>
            }
            if (expr is DateExpression<*>) {
                return BaseTablePropExpression.Dt(expr as PropExpressionImplementor<Date>, owner) as PropExpression.Cmp<T>
            }
            if (expr is TemporalExpression<*>) {
                return BaseTablePropExpression.Tp(expr as PropExpressionImplementor<LocalDate>, owner) as PropExpression.Cmp<T>
            }
            return BaseTablePropExpression.Cmp(expr as PropExpressionImplementor<T>, owner)
        }

        @JvmStatic
        fun of(
            expr: PropExpression.Str,
            baseTable: BaseTable,
            index: Int
        ): PropExpression.Str =
            BaseTablePropExpression.Str(
                expr as PropExpressionImplementor<String>,
                BaseTableOwner(baseTable, index)
            )

        @JvmStatic
        fun <N> of(
            expr: PropExpression.Num<N>,
            baseTable: BaseTable,
            index: Int
        ): PropExpression.Cmp<N> where N : Number, N : Comparable<N> =
            BaseTablePropExpression.Num(
                expr as PropExpressionImplementor<N>,
                BaseTableOwner(baseTable, index)
            )

        @JvmStatic
        fun <T> of(
            expr: PropExpression.Dt<T>,
            baseTable: BaseTable,
            index: Int
        ): PropExpression.Dt<T> where T : Date, T : Comparable<Date> =
            BaseTablePropExpression.Dt(
                expr as PropExpressionImplementor<T>,
                BaseTableOwner(baseTable, index)
            )

        @JvmStatic
        fun <T> of(
            expr: PropExpression.Tp<T>,
            baseTable: BaseTable,
            index: Int
        ): PropExpression.Tp<T> where T : Temporal, T : Comparable<*> =
            BaseTablePropExpression.Tp(
                expr as PropExpressionImplementor<T>,
                BaseTableOwner(baseTable, index)
            )
    }
}
