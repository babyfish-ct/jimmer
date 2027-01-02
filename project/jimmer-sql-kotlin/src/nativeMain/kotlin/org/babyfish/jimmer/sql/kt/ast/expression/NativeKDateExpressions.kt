package org.babyfish.jimmer.sql.kt.ast.expression

import org.babyfish.jimmer.sql.ast.SqlTimeUnit
import org.babyfish.jimmer.sql.compat.PlatformDate
import org.babyfish.jimmer.sql.db.DbType
import org.babyfish.jimmer.sql.db.SqlRenderContext
import org.babyfish.jimmer.sql.ast.expr.ExpressionNode

private fun unitName(timeUnit: SqlTimeUnit): String = when (timeUnit) {
    SqlTimeUnit.NANOSECONDS,
    SqlTimeUnit.MICROSECONDS,
    SqlTimeUnit.MILLISECONDS -> "millisecond"
    SqlTimeUnit.SECONDS -> "second"
    SqlTimeUnit.MINUTES -> "minute"
    SqlTimeUnit.HOURS -> "hour"
    SqlTimeUnit.DAYS -> "day"
    SqlTimeUnit.WEEKS -> "week"
    SqlTimeUnit.MONTHS,
    SqlTimeUnit.QUARTERS -> "month"
    SqlTimeUnit.YEARS,
    SqlTimeUnit.DECADES,
    SqlTimeUnit.CENTURIES -> "year"
    else -> throw IllegalStateException(
        "Time plus/minus by unit \"$timeUnit\" is not supported"
    )
}

private class NativeTimePlusNode<T : PlatformDate>(
    private val raw: ExpressionNode<T>,
    private val value: ExpressionNode<Long>,
    private val timeUnit: SqlTimeUnit
) : ExpressionNode<T> {
    override fun render(context: SqlRenderContext) {
        context.append("dateadd(").append(unitName(timeUnit)).append(", ")
        value.render(context)
        when (timeUnit) {
            SqlTimeUnit.NANOSECONDS -> context.append(" / 1000000")
            SqlTimeUnit.MICROSECONDS -> context.append(" / 1000")
            SqlTimeUnit.QUARTERS -> context.append(" * 3")
            SqlTimeUnit.DECADES -> context.append(" * 10")
            SqlTimeUnit.CENTURIES -> context.append(" * 100")
            else -> {}
        }
        context.append(", ")
        raw.render(context)
        context.append(")")
    }
}

private class NativeTimeDiffNode<T : PlatformDate>(
    private val raw: ExpressionNode<T>,
    private val other: ExpressionNode<T>,
    private val timeUnit: SqlTimeUnit
) : ExpressionNode<Float> {
    override fun render(context: SqlRenderContext) {
        context.append("(")
        raw.render(context)
        context.append(" - ")
        other.render(context)
        context.append(")")
        when (timeUnit) {
            SqlTimeUnit.NANOSECONDS -> context.append(" * 86400000000000")
            SqlTimeUnit.MICROSECONDS -> context.append(" * 86400000000")
            SqlTimeUnit.MILLISECONDS -> context.append(" * 86400000")
            SqlTimeUnit.SECONDS -> context.append(" * 86400")
            SqlTimeUnit.MINUTES -> context.append(" * 1440")
            SqlTimeUnit.HOURS -> context.append(" * 24")
            SqlTimeUnit.DAYS -> {}
            SqlTimeUnit.WEEKS -> context.append(" / 7")
            SqlTimeUnit.MONTHS -> context.append(" / 30.44")
            SqlTimeUnit.QUARTERS -> context.append(" / 91.31")
            SqlTimeUnit.YEARS -> context.append(" / 365.24")
            SqlTimeUnit.DECADES -> context.append(" / 3652.4")
            SqlTimeUnit.CENTURIES -> context.append(" / 36524")
            else -> {}
        }
    }
}

internal fun <T : PlatformDate> timePlusNode(
    raw: ExpressionNode<T>,
    value: ExpressionNode<Long>,
    timeUnit: SqlTimeUnit
): ExpressionNode<T> = NativeTimePlusNode(raw, value, timeUnit)

internal fun <T : PlatformDate> timeDiffNode(
    raw: ExpressionNode<T>,
    other: ExpressionNode<T>,
    timeUnit: SqlTimeUnit
): ExpressionNode<Float> = NativeTimeDiffNode(raw, other, timeUnit)

private fun <T : PlatformDate> timePlusNode(
    raw: KExpression<T>,
    value: KExpression<Long>,
    timeUnit: SqlTimeUnit
): ExpressionNode<T> =
    timePlusNode(
        raw.nativeNode as ExpressionNode<T>,
        value.nativeNode as ExpressionNode<Long>,
        timeUnit
    )

private fun <T : PlatformDate> timeDiffNode(
    raw: KExpression<T>,
    other: KExpression<T>,
    timeUnit: SqlTimeUnit
): ExpressionNode<Float> =
    timeDiffNode(
        raw.nativeNode as ExpressionNode<T>,
        other.nativeNode as ExpressionNode<T>,
        timeUnit
    )

private fun positiveValue(value: Long): KNonNullExpression<Long> =
    NativeNonNullKExpression(org.babyfish.jimmer.sql.ast.expr.ConstantExpression(value))

fun <T : PlatformDate> KNonNullExpression<T>.plus(
    value: KNonNullExpression<Long>,
    timeUnit: SqlTimeUnit
): KNonNullExpression<T> = NativeNonNullKExpression(timePlusNode(this, value, timeUnit))

fun <T : PlatformDate> KNonNullExpression<T>.plus(
    value: Long,
    timeUnit: SqlTimeUnit
): KNonNullExpression<T> = plus(positiveValue(value), timeUnit)

fun <T : PlatformDate> KNullableExpression<T>.plus(
    value: KNonNullExpression<Long>,
    timeUnit: SqlTimeUnit
): KNullableExpression<T> = NativeNullableKExpression(timePlusNode(this, value, timeUnit))

fun <T : PlatformDate> KNullableExpression<T>.plus(
    value: Long,
    timeUnit: SqlTimeUnit
): KNullableExpression<T> = plus(positiveValue(value), timeUnit)

fun <T : PlatformDate> KNonNullExpression<T>.minus(
    value: KNonNullExpression<Long>,
    timeUnit: SqlTimeUnit
): KNonNullExpression<T> = NativeNonNullKExpression(
    timePlusNode(
        this,
        NativeNonNullKExpression(
            org.babyfish.jimmer.sql.ast.expr.UnaryExpression(
                "-",
                value.nativeNode as ExpressionNode<Long>,
                DbType.LONG
            )
        ),
        timeUnit
    )
)

fun <T : PlatformDate> KNonNullExpression<T>.minus(
    value: Long,
    timeUnit: SqlTimeUnit
): KNonNullExpression<T> = minus(positiveValue(value), timeUnit)

fun <T : PlatformDate> KNullableExpression<T>.minus(
    value: KNonNullExpression<Long>,
    timeUnit: SqlTimeUnit
): KNullableExpression<T> = NativeNullableKExpression(
    timePlusNode(
        this,
        NativeNonNullKExpression(
            org.babyfish.jimmer.sql.ast.expr.UnaryExpression(
                "-",
                value.nativeNode as ExpressionNode<Long>,
                DbType.LONG
            )
        ),
        timeUnit
    )
)

fun <T : PlatformDate> KNullableExpression<T>.minus(
    value: Long,
    timeUnit: SqlTimeUnit
): KNullableExpression<T> = minus(positiveValue(value), timeUnit)

fun <T : PlatformDate> KNonNullExpression<T>.diff(
    other: KNonNullExpression<T>,
    timeUnit: SqlTimeUnit
): KNonNullExpression<Float> = NativeNonNullKExpression(
    NativeTimeDiffNode(
        nativeNode as ExpressionNode<T>,
        other.nativeNode as ExpressionNode<T>,
        timeUnit
    )
)

fun <T : PlatformDate> KNonNullExpression<T>.diff(
    other: T,
    timeUnit: SqlTimeUnit
): KNonNullExpression<Float> = diff(
    NativeNonNullKExpression(org.babyfish.jimmer.sql.ast.expr.ConstantExpression(other)),
    timeUnit
)

fun <T : PlatformDate> KNullableExpression<T>.diff(
    other: KExpression<T>,
    timeUnit: SqlTimeUnit
): KNullableExpression<Float> = NativeNullableKExpression(
    NativeTimeDiffNode(
        nativeNode as ExpressionNode<T>,
        other.nativeNode as ExpressionNode<T>,
        timeUnit
    )
)

fun <T : PlatformDate> KNullableExpression<T>.diff(
    other: T,
    timeUnit: SqlTimeUnit
): KNullableExpression<Float> = diff(
    NativeNonNullKExpression(org.babyfish.jimmer.sql.ast.expr.ConstantExpression(other)),
    timeUnit
)
