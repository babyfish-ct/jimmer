package org.babyfish.jimmer.sql.ast.impl.render

import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.impl.Ast
import org.babyfish.jimmer.sql.ast.impl.ExpressionImplementor
import org.babyfish.jimmer.sql.ast.impl.LiteralExpressionImplementor
import org.babyfish.jimmer.sql.ast.impl.TupleExpressionImplementor
import org.babyfish.jimmer.sql.ast.impl.value.ValueGetter
import org.babyfish.jimmer.sql.ast.table.spi.PropExpressionImplementor
import org.babyfish.jimmer.sql.collection.TypedList
import org.babyfish.jimmer.sql.dialect.Dialect
import org.babyfish.jimmer.sql.runtime.DbLiteral
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import org.babyfish.jimmer.sql.ast.impl.util.InList
import java.util.LinkedHashMap

class ComparisonPredicates private constructor() {

    companion object {

        private val REVERSED_OP_MAP: Map<String, String> = hashMapOf(
            "=" to "=",
            "<>" to "<>",
            "<" to ">=",
            "<=" to ">",
            ">" to "<=",
            ">=" to "<"
        )

        @JvmStatic
        @Suppress("UNCHECKED_CAST")
        fun renderCmp(
            operator: String?,
            left: Expression<*>,
            right: Expression<*>,
            builder: AbstractSqlBuilder<*>
        ) {
            if (left is LiteralExpressionImplementor<*> && right is PropExpressionImplementor<*>) {
                renderCmp(
                    operator?.let { REVERSED_OP_MAP[it] },
                    right as Expression<*>,
                    left as Expression<*>,
                    builder
                )
                return
            }

            if (left is PropExpressionImplementor<*> && right is LiteralExpressionImplementor<*>) {
                if (left.prop.isColumnDefinition) {
                    val value = right.getValue()
                    val valueGetters = ValueGetter.valueGetters(
                        builder.sqlClient(),
                        left as Expression<Any?>,
                        value
                    )
                    renderCmp(operator, valueGetters, value, builder)
                    return
                }
            }

            (left as Ast).renderTo(builder)
            builder.sql(" ")
            builder.sql(operator.toString())
            builder.sql(" ")
            (right as Ast).renderTo(builder)
        }

        @JvmStatic
        @JvmSuppressWildcards
        fun renderCmp(
            operator: String?,
            getters: List<ValueGetter>,
            value: Any?,
            builder: AbstractSqlBuilder<*>
        ) {
            if (operator == null || !REVERSED_OP_MAP.containsKey(operator)) {
                throw IllegalArgumentException("Illegal operator: $operator")
            }
            if (getters.size > 1 && operator != "=" && operator != "<>") {
                throw IllegalArgumentException(
                    "The comparison predicate \"" +
                        operator +
                        "\" does not support multiple columns type"
                )
            }

            var hasNullable = false
            for (getter in getters) {
                if (isNull(getter.get(value))) {
                    hasNullable = true
                    break
                }
            }
            if (!hasNullable && getters.size > 1 &&
                builder.sqlClient().dialect.isTupleComparisonSupported()
            ) {
                builder.enter(AbstractSqlBuilder.ScopeType.TUPLE)
                for (getter in getters) {
                    builder.separator().sql(getter)
                }
                builder.leave()
                builder.sql(" ").sql(operator).sql(" ")
                builder.enter(AbstractSqlBuilder.ScopeType.TUPLE)
                for (getter in getters) {
                    builder.separator().rawVariable(getter.get(value))
                }
                builder.leave()
                return
            }

            val eq = operator == "="
            val ne = operator == "<>"
            builder.enter(
                if (getters.size == 1) {
                    AbstractSqlBuilder.ScopeType.NULL
                } else if (ne) {
                    AbstractSqlBuilder.ScopeType.SMART_OR
                } else {
                    AbstractSqlBuilder.ScopeType.AND
                }
            )
            for (getter in getters) {
                val v = getter.get(value)
                builder.separator().sql(getter)
                if (isNull(v) && (eq || ne)) {
                    builder.sql(if (ne) " is not null" else " is null")
                } else {
                    builder.sql(" ").sql(operator).sql(" ")
                    builder.rawVariable(v)
                }
            }
            builder.leave()
        }

        @JvmStatic
        @JvmSuppressWildcards
        @Suppress("UNCHECKED_CAST")
        fun renderExpressionIn(
            negative: Boolean,
            expression: Expression<*>,
            expressions: Collection<Expression<*>>,
            builder: AbstractSqlBuilder<*>
        ) {
            if (expressions.isEmpty()) {
                builder.sql(if (negative) "1 = 1" else "1 = 0")
                return
            }
            val imp = expression as ExpressionImplementor<*>
            val type = imp.type
            for (expr in expressions) {
                val actualType = (expr as ExpressionImplementor<*>).type
                if (type != actualType) {
                    throw IllegalArgumentException(
                        "The type of left operand is \"" +
                            type.name +
                            "\"" +
                            ", but there is a right operand whose type is \"" +
                            actualType.name +
                            "\""
                    )
                }
            }
            if (expression is TupleExpressionImplementor<*>) {
                val tei = expression
                val sqlClient = builder.sqlClient()
                val dialect = sqlClient.dialect
                if (tei.size() > 1 && !(
                        if (expressions.size == 1) {
                            dialect.isTupleComparisonSupported()
                        } else {
                            dialect.isTupleSupported()
                        }
                    )
                ) {
                    builder.enter(
                        if (negative) {
                            AbstractSqlBuilder.ScopeType.AND
                        } else if (expressions.size == 1) {
                            AbstractSqlBuilder.ScopeType.NULL
                        } else {
                            AbstractSqlBuilder.ScopeType.SMART_OR
                        }
                    )
                    val iterable: Iterable<Expression<*>> =
                        if (expressions.size > 1 && sqlClient.isExpandedInListPaddingEnabled) {
                            InList<Expression<*>>(expressions, true, Int.MAX_VALUE).iterator().next()
                        } else {
                            expressions
                        }
                    val size = tei.size()
                    for (operand in iterable) {
                        val teiOperand = operand as TupleExpressionImplementor<*>
                        builder.separator().enter(
                            if (negative) {
                                AbstractSqlBuilder.ScopeType.SMART_OR
                            } else {
                                AbstractSqlBuilder.ScopeType.AND
                            }
                        )
                        for (i in 0 until size) {
                            builder.separator()
                            (tei.get(i) as Ast).renderTo(builder)
                            builder.sql(if (negative) " <> " else " = ")
                            (teiOperand.get(i) as Ast).renderTo(builder)
                        }
                        builder.leave()
                    }
                    builder.leave()
                    return
                }
            }
            (expression as Ast).renderTo(builder)
            if (expressions.size == 1) {
                builder.sql(if (negative) " <> " else " = ")
                val operand = if (expressions is List<*>) {
                    (expressions as List<Expression<*>>)[0]
                } else {
                    expressions.iterator().next()
                }
                (operand as Ast).renderTo(builder)
            } else {
                builder.sql(if (negative) " not in " else " in ")
                builder.enter(AbstractSqlBuilder.ScopeType.LIST)
                for (operand in expressions) {
                    builder.separator()
                    (operand as Ast).renderTo(builder)
                }
                builder.leave()
            }
        }

        @JvmStatic
        @JvmSuppressWildcards
        @Suppress("UNCHECKED_CAST")
        fun renderIn(
            nullable: Boolean,
            negative: Boolean,
            expression: Expression<*>,
            values: Collection<*>,
            builder: AbstractSqlBuilder<*>
        ) {
            if (values.isEmpty()) {
                builder.sql(if (negative) "1 = 1" else "1 = 0")
                return
            }
            val multiMap = LinkedHashMap<List<ValueGetter>, MutableList<Any?>>()
            for (value in values) {
                multiMap.computeIfAbsent(
                    ValueGetter.valueGetters(
                        builder.sqlClient(),
                        expression as Expression<Any?>,
                        value
                    )
                ) { ArrayList() }
                    .add(value)
            }
            if (multiMap.size == 1) {
                val e = multiMap.entries.iterator().next()
                renderIn(
                    nullable,
                    negative,
                    e.key,
                    e.value,
                    builder
                )
                return
            }
            builder.enter(
                if (negative) {
                    AbstractSqlBuilder.ScopeType.AND
                } else {
                    AbstractSqlBuilder.ScopeType.SMART_OR
                }
            )
            for ((getters, groupedValues) in multiMap) {
                builder.separator()
                renderIn(
                    nullable,
                    negative,
                    getters,
                    groupedValues,
                    builder
                )
            }
            builder.leave()
        }

        @JvmStatic
        @JvmSuppressWildcards
        fun renderIn(
            nullable: Boolean,
            negative: Boolean,
            getters: List<ValueGetter>,
            values: Collection<*>,
            builder: AbstractSqlBuilder<*>
        ) {
            if (nullable) {
                renderNullableIn(negative, getters, values, builder)
            } else {
                renderIn(negative, getters, values, builder)
            }
        }

        @JvmStatic
        @JvmSuppressWildcards
        @Suppress("UNCHECKED_CAST")
        fun renderIn(
            negative: Boolean,
            getters: List<ValueGetter>,
            values: Collection<*>,
            builder: AbstractSqlBuilder<*>
        ) {
            if (values.isEmpty() || getters.isEmpty()) {
                builder.sql(if (negative) "1 = 1" else "1 = 0")
                return
            }
            val sqlClient = builder.sqlClient()
            val dialect = sqlClient.dialect
            if (getters.size > 1 && !(
                    if (values.size == 1) {
                        dialect.isTupleComparisonSupported()
                    } else {
                        dialect.isTupleSupported()
                    }
                )
            ) {
                builder.enter(
                    if (negative) {
                        AbstractSqlBuilder.ScopeType.AND
                    } else if (values.size == 1) {
                        AbstractSqlBuilder.ScopeType.NULL
                    } else {
                        AbstractSqlBuilder.ScopeType.SMART_OR
                    }
                )
                val iterable: Iterable<*> =
                    if (values.size > 1 && sqlClient.isExpandedInListPaddingEnabled) {
                        InList<Any?>(values as Collection<Any?>, true, Int.MAX_VALUE).iterator().next()
                    } else {
                        values
                    }
                for (value in iterable) {
                    builder.separator().enter(
                        if (negative) {
                            AbstractSqlBuilder.ScopeType.SMART_OR
                        } else {
                            AbstractSqlBuilder.ScopeType.AND
                        }
                    )
                    for (getter in getters) {
                        builder.separator()
                            .sql(getter)
                            .sql(if (negative) " <> " else " = ")
                            .rawVariable(nonNull(getter.get(value)))
                    }
                    builder.leave()
                }
                builder.leave()
                return
            }
            if (values.size == 1) {
                val value = if (values is List<*>) {
                    values[0]
                } else {
                    values.iterator().next()
                }
                if (getters.size == 1) {
                    val getter = getters[0]
                    builder.sql(getter)
                        .sql(if (negative) " <> " else " = ")
                        .rawVariable(nonNull(getter.get(value)))
                    return
                }
                builder.enter(AbstractSqlBuilder.ScopeType.TUPLE)
                for (getter in getters) {
                    builder.separator().sql(getter)
                }
                builder.leave()
                builder.sql(if (negative) " <> " else " = ")
                builder.enter(AbstractSqlBuilder.ScopeType.TUPLE)
                for (getter in getters) {
                    builder.separator().rawVariable(nonNull(getter.get(value)))
                }
                builder.leave()
                return
            }
            // ANY compares scalar elements, not whole arrays. Keep array-valued operands
            // as separate IN parameters, which also allows arrays of different lengths.
            if (getters.size == 1 && dialect.isAnyEqualityOfArraySupported() &&
                !isArraySqlType(getters[0].metadata().sqlType!!)
            ) {
                val getter = getters[0]
                val sqlType = getter.metadata().sqlTypeName!!
                val arr = arrayOfNulls<Any?>(values.size)
                var index = 0
                for (value in values) {
                    arr[index++] = nonNull(getter.get(value))
                }

                if (negative) {
                    builder.sql("not ").enter(AbstractSqlBuilder.ScopeType.SUB_QUERY)
                    builder.sql(getter).sql(" = any(").rawVariable(TypedList(sqlType, arr)).sql(")")
                    builder.leave()
                } else {
                    builder.sql(getter).sql(" = any(").rawVariable(TypedList(sqlType, arr)).sql(")")
                }
                return
            }
            val inList = InList<Any?>(
                values as Collection<Any?>,
                sqlClient.isInListPaddingEnabled,
                dialect.getMaxInListSize()
            )
            if (getters.size == 1) {
                val getter = getters[0]
                builder.enter(
                    if (values.size > dialect.getMaxInListSize()) {
                        if (negative) {
                            AbstractSqlBuilder.ScopeType.AND
                        } else {
                            AbstractSqlBuilder.ScopeType.SMART_OR
                        }
                    } else {
                        AbstractSqlBuilder.ScopeType.NULL
                    }
                )
                for (subList in inList) {
                    builder.separator().sql(getter)
                        .sql(if (negative) " not in " else " in ")
                        .enter(AbstractSqlBuilder.ScopeType.LIST)
                    for (value in subList) {
                        builder.separator().rawVariable(nonNull(getter.get(value)))
                    }
                    builder.leave()
                }
                builder.leave()
                return
            }
            builder.enter(
                if (values.size > dialect.getMaxInListSize()) {
                    if (negative) {
                        AbstractSqlBuilder.ScopeType.AND
                    } else {
                        AbstractSqlBuilder.ScopeType.SMART_OR
                    }
                } else {
                    AbstractSqlBuilder.ScopeType.NULL
                }
            )
            for (subList in inList) {
                builder.separator().enter(AbstractSqlBuilder.ScopeType.TUPLE)
                for (getter in getters) {
                    builder.separator().sql(getter)
                }
                builder.leave()
                builder.sql(if (negative) " not in " else " in ")
                    .enter(AbstractSqlBuilder.ScopeType.LIST)
                for (value in subList) {
                    builder.separator().enter(AbstractSqlBuilder.ScopeType.TUPLE)
                    for (getter in getters) {
                        builder.separator().rawVariable(nonNull(getter.get(value)))
                    }
                    builder.leave()
                }
                builder.leave()
            }
            builder.leave()
        }

        @JvmStatic
        @JvmSuppressWildcards
        fun renderNullableIn(
            negative: Boolean,
            getters: List<ValueGetter>,
            values: Collection<*>,
            builder: AbstractSqlBuilder<*>
        ) {
            if (getters.isEmpty()) {
                builder.sql(if (negative) "1 = 1" else "1 = 0")
                return
            }
            var maxNullColIndex = -1
            var preNullCount = 0
            val columnCount = getters.size
            for (i in 0 until columnCount) {
                val getter = getters[i]
                var nullCount = 0
                for (value in values) {
                    if (isNull(getter.get(value))) {
                        nullCount++
                    }
                }
                if (nullCount > preNullCount) {
                    maxNullColIndex = i
                    preNullCount = nullCount
                }
            }

            if (maxNullColIndex == -1) {
                renderIn(
                    negative,
                    getters,
                    values,
                    builder
                )
                return
            }

            val otherGetters = ArrayList<ValueGetter>(getters.size - 1)
            for (i in 0 until columnCount) {
                if (i != maxNullColIndex) {
                    otherGetters.add(getters[i])
                }
            }

            val nonNullValues = ArrayList<Any?>(values.size - preNullCount)
            val nullValues = ArrayList<Any?>(preNullCount)
            val nullableGetter = getters[maxNullColIndex]
            for (value in values) {
                if (!isNull(nullableGetter.get(value))) {
                    nonNullValues.add(value)
                } else {
                    nullValues.add(value)
                }
            }

            builder.enter(
                if (nonNullValues.isEmpty()) {
                    AbstractSqlBuilder.ScopeType.NULL
                } else if (negative) {
                    AbstractSqlBuilder.ScopeType.AND
                } else {
                    AbstractSqlBuilder.ScopeType.SMART_OR
                }
            )
            if (!nonNullValues.isEmpty()) {
                builder.separator()
                renderNullableIn(
                    negative,
                    getters,
                    nonNullValues,
                    builder
                )
            }
            builder.separator()
            builder.enter(
                if (otherGetters.isEmpty()) {
                    AbstractSqlBuilder.ScopeType.NULL
                } else if (negative) {
                    AbstractSqlBuilder.ScopeType.SMART_OR
                } else {
                    AbstractSqlBuilder.ScopeType.AND
                }
            )
            builder.separator()
                .sql(nullableGetter)
                .sql(if (negative) " is not null" else " is null")
            if (!otherGetters.isEmpty()) {
                builder.separator()
                renderNullableIn(
                    negative,
                    otherGetters,
                    nullValues,
                    builder
                )
            }
            builder.leave().leave()
        }

        private fun isArraySqlType(type: Class<*>): Boolean =
            (type.isArray && type != ByteArray::class.java) ||
                Collection::class.java.isAssignableFrom(type)

        private fun nonNull(value: Any?): Any {
            if (value == null || value is DbLiteral.DbNull) {
                throw IllegalArgumentException(
                    "The \"in\" predicate does not accept nulls, " +
                        "please use \"nullableIn\" predicate to handle nulls"
                )
            }
            return value
        }

        private fun isNull(value: Any?): Boolean =
            value == null || value is DbLiteral.DbNull
    }
}
