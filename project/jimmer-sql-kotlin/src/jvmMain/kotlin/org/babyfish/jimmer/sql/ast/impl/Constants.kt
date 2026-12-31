package org.babyfish.jimmer.sql.ast.impl

import org.babyfish.jimmer.sql.ast.NumericExpression
import org.babyfish.jimmer.sql.ast.StringExpression
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import java.util.Objects

open class Constants {

    private class Num<N>(value: N?) : AbstractExpression<N>(), NumericExpressionImplementor<N>, ConstantExpressionImplementor<N>
        where N : Number, N : Comparable<N> {

        private val value: N = Objects.requireNonNull(value, "`value` cannot be null")!!

        @Suppress("UNCHECKED_CAST")
        override val type: Class<N>
            get() = value.javaClass as Class<N>

        override fun accept(visitor: AstVisitor) {
        }

        override fun renderTo(builder: AbstractSqlBuilder<*>) {
            builder.sql(value.toString())
        }

        override fun determineHasVirtualPredicate(): Boolean = false

        override fun onResolveVirtualPredicate(ctx: AstContext): Ast = this

        override fun precedence(): Int = 0

        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other == null || javaClass != other.javaClass) return false
            other as Num<*>
            return value == other.value
        }

        override fun hashCode(): Int = Objects.hash(value)

        override fun getValue(): N = value
    }

    private class Str(value: String) : AbstractExpression<String>(), StringExpressionImplementor {

        private val value: String = '\'' + value.replace("'", "''") + '\''

        override fun accept(visitor: AstVisitor) {}

        override fun renderTo(builder: AbstractSqlBuilder<*>) {
            builder.sql(value)
        }

        override fun determineHasVirtualPredicate(): Boolean = false

        override fun onResolveVirtualPredicate(ctx: AstContext): Ast = this

        override fun precedence(): Int = 0
    }

    companion object {

        @JvmStatic
        fun <N> number(value: N?): NumericExpression<N> where N : Number, N : Comparable<N> =
            Num(value)

        @JvmStatic
        fun string(value: String): StringExpression = Str(value)
    }
}
