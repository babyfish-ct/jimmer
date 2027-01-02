package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.Selection
import org.babyfish.jimmer.sql.ast.impl.AbstractExpression
import org.babyfish.jimmer.sql.ast.impl.Ast
import org.babyfish.jimmer.sql.ast.impl.AstContext
import org.babyfish.jimmer.sql.ast.impl.AstVisitor
import org.babyfish.jimmer.sql.ast.impl.TupleExpressionImplementor
import org.babyfish.jimmer.sql.ast.impl.TupleImplementor
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import org.babyfish.jimmer.sql.ast.tuple.Tuple2
import org.babyfish.jimmer.sql.ast.tuple.Tuple3
import org.babyfish.jimmer.sql.ast.tuple.Tuple4
import org.babyfish.jimmer.sql.ast.tuple.Tuple5
import org.babyfish.jimmer.sql.ast.tuple.Tuple6
import org.babyfish.jimmer.sql.ast.tuple.Tuple7
import org.babyfish.jimmer.sql.ast.tuple.Tuple8
import org.babyfish.jimmer.sql.ast.tuple.Tuple9
import org.babyfish.jimmer.sql.runtime.SqlBuilder
import java.util.function.BiFunction

open class Tuples {

    companion object {

        @JvmStatic
        fun valueOf(arr: Array<Any?>): TupleImplementor {
            return when (arr.size) {
                0, 1 -> throw IllegalArgumentException(
                    "The `arr.length` must be greater than or equal to 2"
                )
                2 -> Tuple2(arr[0], arr[1])
                3 -> Tuple3(arr[0], arr[1], arr[2])
                4 -> Tuple4(arr[0], arr[1], arr[2], arr[3])
                5 -> Tuple5(arr[0], arr[1], arr[2], arr[3], arr[4])
                6 -> Tuple6(arr[0], arr[1], arr[2], arr[3], arr[4], arr[5])
                7 -> Tuple7(arr[0], arr[1], arr[2], arr[3], arr[4], arr[5], arr[6])
                8 -> Tuple8(arr[0], arr[1], arr[2], arr[3], arr[4], arr[5], arr[6], arr[7])
                9 -> Tuple9(arr[0], arr[1], arr[2], arr[3], arr[4], arr[5], arr[6], arr[7], arr[8])
                else -> LongTuple(arr)
            }
        }

        @JvmStatic
        @Suppress("UNCHECKED_CAST")
        fun expressionOf(arr: Array<Expression<*>>): Expression<Any?> {
            return when (arr.size) {
                0, 1 -> throw IllegalArgumentException(
                    "The `arr.length` must be greater than or equal to 2"
                )
                2 -> Expression.tuple(asAny(arr[0]), asAny(arr[1])) as Expression<Any?>
                3 -> Expression.tuple(asAny(arr[0]), asAny(arr[1]), asAny(arr[2])) as Expression<Any?>
                4 -> Expression.tuple(
                    asAny(arr[0]), asAny(arr[1]), asAny(arr[2]), asAny(arr[3])
                ) as Expression<Any?>
                5 -> Expression.tuple(
                    asAny(arr[0]), asAny(arr[1]), asAny(arr[2]), asAny(arr[3]), asAny(arr[4])
                ) as Expression<Any?>
                6 -> Expression.tuple(
                    asAny(arr[0]), asAny(arr[1]), asAny(arr[2]), asAny(arr[3]), asAny(arr[4]),
                    asAny(arr[5])
                ) as Expression<Any?>
                7 -> Expression.tuple(
                    asAny(arr[0]), asAny(arr[1]), asAny(arr[2]), asAny(arr[3]), asAny(arr[4]),
                    asAny(arr[5]), asAny(arr[6])
                ) as Expression<Any?>
                8 -> Expression.tuple(
                    asAny(arr[0]), asAny(arr[1]), asAny(arr[2]), asAny(arr[3]), asAny(arr[4]),
                    asAny(arr[5]), asAny(arr[6]), asAny(arr[7])
                ) as Expression<Any?>
                9 -> Expression.tuple(
                    asAny(arr[0]), asAny(arr[1]), asAny(arr[2]), asAny(arr[3]), asAny(arr[4]),
                    asAny(arr[5]), asAny(arr[6]), asAny(arr[7]), asAny(arr[8])
                ) as Expression<Any?>
                else -> LongTupleExpression(arr) as Expression<Any?>
            }
        }

        @Suppress("UNCHECKED_CAST")
        private fun asAny(expression: Expression<*>): Expression<Any?> =
            expression as Expression<Any?>
    }

    private class LongTuple(
        private val arr: Array<Any?>
    ) : TupleImplementor {

        override fun size(): Int = arr.size

        override operator fun get(index: Int): Any? = arr[index]

        override fun convert(block: BiFunction<Any?, Int, Any?>): TupleImplementor {
            var newArr: Array<Any?>? = null
            for (i in arr.size - 1 downTo 0) {
                val oldValue = arr[i]
                val newValue = block.apply(oldValue, i)
                if (oldValue == newValue) {
                    continue
                }
                if (newArr == null) {
                    newArr = arr.copyOf()
                }
                newArr!![i] = newValue
            }
            val result = newArr
            return if (result == null) this else LongTuple(result)
        }

        override fun hashCode(): Int = arr.contentHashCode()

        override fun equals(other: Any?): Boolean {
            if (this === other) {
                return true
            }
            if (other !is LongTuple) {
                return false
            }
            return arr.contentEquals(other.arr)
        }

        override fun toString(): String {
            val builder = StringBuilder()
            val size = arr.size
            builder.append("Tuple").append(size).append('(')
            for (i in 0 until size) {
                if (i != 0) {
                    builder.append(", ")
                }
                builder.append('_').append(i + 1).append('=').append(arr[i])
            }
            builder.append(')')
            return builder.toString()
        }
    }

    private class LongTupleExpression(
        private val arr: Array<Expression<*>>
    ) : AbstractExpression<TupleImplementor>(),
        TupleExpressionImplementor<TupleImplementor> {

        override fun determineHasVirtualPredicate(): Boolean {
            for (selection in arr) {
                if (hasVirtualPredicate(selection)) {
                    return true
                }
            }
            return false
        }

        override fun onResolveVirtualPredicate(ctx: AstContext): Ast {
            var newArr: Array<Expression<*>>? = null
            val size = arr.size
            for (i in size - 1 downTo 0) {
                val oldExpr = arr[i]
                val newExpr = ctx.resolveVirtualPredicate(oldExpr)
                if (oldExpr === newExpr) {
                    continue
                }
                if (newArr == null) {
                    newArr = arr.copyOf()
                }
                newArr!![i] = newExpr
            }
            val result = newArr
            return if (result == null) this else LongTupleExpression(result)
        }

        override fun accept(visitor: AstVisitor) {
            for (selection in arr) {
                (selection as Ast).accept(visitor)
            }
        }

        override fun renderTo(builder: AbstractSqlBuilder<*>) {
            renderTo(builder, false)
        }

        override fun renderTo(builder: AbstractSqlBuilder<*>, ignoreBrackets: Boolean) {
            if (!ignoreBrackets) {
                builder.enter(AbstractSqlBuilder.ScopeType.TUPLE)
            }
            var addComma = false
            for (selection in arr) {
                if (addComma) {
                    builder.sql(", ")
                } else {
                    addComma = true
                }
                renderChild(selection as Ast, builder)
            }
            if (!ignoreBrackets) {
                builder.leave()
            }
        }

        override val type: Class<TupleImplementor>
            get() = TupleImplementor::class.java

        override fun precedence(): Int = 0

        override fun size(): Int = arr.size

        override fun get(index: Int): Selection<*> = arr[index]
    }
}
