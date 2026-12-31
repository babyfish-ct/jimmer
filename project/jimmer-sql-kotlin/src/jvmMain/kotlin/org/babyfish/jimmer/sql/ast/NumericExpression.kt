package org.babyfish.jimmer.sql.ast

import org.babyfish.jimmer.sql.ast.impl.CoalesceBuilder
import java.math.BigDecimal

interface NumericExpression<N> : ComparableExpression<N>
where N : Number, N : Comparable<N> {

    fun plus(other: Expression<N>): NumericExpression<N>

    fun plus(other: N): NumericExpression<N>

    fun minus(other: Expression<N>): NumericExpression<N>

    fun minus(other: N): NumericExpression<N>

    fun times(other: Expression<N>): NumericExpression<N>

    fun times(other: N): NumericExpression<N>

    fun div(other: Expression<N>): NumericExpression<N>

    fun div(other: N): NumericExpression<N>

    fun rem(other: Expression<N>): NumericExpression<N>

    fun rem(other: N): NumericExpression<N>

    fun unaryMinus(): NumericExpression<N>

    override fun lt(other: Expression<N>): Predicate

    override fun lt(other: N): Predicate

    override fun le(other: Expression<N>): Predicate

    override fun le(other: N): Predicate

    override fun gt(other: Expression<N>): Predicate

    override fun gt(other: N): Predicate

    override fun ge(other: Expression<N>): Predicate

    override fun ge(other: N): Predicate

    override fun between(min: Expression<N>, max: Expression<N>): Predicate

    override fun between(min: N, max: N): Predicate

    override fun notBetween(min: Expression<N>, max: Expression<N>): Predicate

    override fun notBetween(min: N, max: N): Predicate

    fun sum(): NumericExpression<N>

    fun sumAsLong(): NumericExpression<Long>

    override fun min(): NumericExpression<N>

    override fun max(): NumericExpression<N>

    fun avg(): NumericExpression<Double>

    fun avgAsDecimal(): NumericExpression<BigDecimal>

    override fun coalesce(defaultValue: N): NumericExpression<N>

    override fun coalesce(defaultExpr: Expression<N>): NumericExpression<N>

    override fun coalesceBuilder(): CoalesceBuilder.Num<N>
}
