package org.babyfish.jimmer.sql.ast.impl

import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.LikeMode
import org.babyfish.jimmer.sql.ast.NumericExpression
import org.babyfish.jimmer.sql.ast.Predicate
import org.babyfish.jimmer.sql.ast.StringExpression
import java.util.Objects

interface StringExpressionImplementor : StringExpression, ComparableExpressionImplementor<String> {

    override val type: Class<String>
        get() = String::class.java

    override fun like(pattern: String, likeMode: LikeMode): Predicate =
        LikePredicate.of(
            this,
            ParameterUtils.validate("like", "pattern", pattern),
            false,
            Objects.requireNonNull(likeMode, "`likeMode` cannot be null")
        )

    override fun ilike(pattern: String, likeMode: LikeMode): Predicate =
        LikePredicate.of(
            this,
            ParameterUtils.validate("ilike", "pattern", pattern),
            true,
            Objects.requireNonNull(likeMode, "`likeMode` cannot be null")
        )

    override fun upper(): StringExpression =
        UpperExpression(this)

    override fun lower(): StringExpression =
        LowerExpression(this)

    override fun trim(): StringExpression =
        TrimExpression(this)

    override fun ltrim(): StringExpression =
        LTrimExpression(this)

    override fun rtrim(): StringExpression =
        RTrimExpression(this)

    override fun length(): NumericExpression<Int> =
        LengthExpression(this)

    @Suppress("UNCHECKED_CAST")
    override fun concat(vararg others: String): StringExpression =
        concat(
            *(others as Array<String?>)
                .filter { it != null && it.isNotEmpty() }
                .map { Literals.string(it!!) }
                .toTypedArray()
        )

    @Suppress("UNCHECKED_CAST")
    override fun concat(vararg others: Expression<String>): StringExpression {
        val exprs: List<Expression<String>> =
            (others as Array<Expression<String>?>).filterNotNull()
        if (exprs.isEmpty()) {
            return this
        }
        return ConcatExpression(this, exprs)
    }

    override fun substring(start: Expression<Int>, length: Expression<Int>?): StringExpression =
        SubstringExpression(this, start, length)

    override fun coalesce(defaultValue: String): StringExpression =
        coalesceBuilder().or(defaultValue).build()

    override fun coalesce(defaultExpr: Expression<String>): StringExpression =
        coalesceBuilder().or(defaultExpr).build()

    override fun coalesceBuilder(): CoalesceBuilder.Str =
        CoalesceBuilder.Str(this)

    override fun replace(target: String, replacement: String): StringExpression =
        ReplaceExpression(
            this,
            Objects.requireNonNull(target, "target cannot be null"),
            Objects.requireNonNull(replacement, "replacement cannot be null")
        )

    override fun reverse(): StringExpression =
        ReverseExpression(this)

    override fun lpad(length: Int, padString: String): StringExpression =
        lpad(Literals.number(length), padString)

    override fun lpad(length: Expression<Int>, padString: String): StringExpression =
        LPadExpression(
            this,
            Objects.requireNonNull(length, "length cannot be null"),
            Literals.string(Objects.requireNonNull(padString, "padString cannot be null"))
        )

    override fun rpad(length: Int, padString: String): StringExpression =
        rpad(Literals.number(length), padString)

    override fun rpad(length: Expression<Int>, padString: String): StringExpression =
        RPadExpression(
            this,
            Objects.requireNonNull(length, "length cannot be null"),
            Literals.string(Objects.requireNonNull(padString, "padString cannot be null"))
        )

    override fun position(substring: String, start: Expression<Int>?): NumericExpression<Int> =
        PositionExpression(
            Literals.string(Objects.requireNonNull(substring, "substring cannot be null")),
            this,
            start
        )

    override fun left(length: Expression<Int>): StringExpression =
        LeftExpression(
            this,
            Objects.requireNonNull(length, "length cannot be null")
        )

    override fun right(length: Expression<Int>): StringExpression =
        RightExpression(
            this,
            Objects.requireNonNull(length, "length cannot be null")
        )
}
