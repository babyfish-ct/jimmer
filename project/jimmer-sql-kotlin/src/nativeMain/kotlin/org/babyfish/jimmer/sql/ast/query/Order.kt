package org.babyfish.jimmer.sql.ast.query

import org.babyfish.jimmer.meta.EmbeddedLevel
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.NullOrderMode
import org.babyfish.jimmer.meta.TargetLevel
import org.babyfish.jimmer.meta.immutablePropIsEmbedded
import org.babyfish.jimmer.meta.immutablePropIsNullable
import org.babyfish.jimmer.meta.immutablePropIsReference
import org.babyfish.jimmer.meta.immutablePropIsReferenceList
import org.babyfish.jimmer.meta.immutablePropIsScalar
import org.babyfish.jimmer.meta.immutablePropIsScalarList
import org.babyfish.jimmer.sql.JoinType
import org.babyfish.jimmer.sql.ast.table.Props
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.db.SqlRenderContext

open class Order(
    open val expression: Expression<*>?,
    open val orderMode: OrderMode,
    open val nullOrderMode: NullOrderMode
) {
    fun nullsFirst(): Order = Order(expression, orderMode, NullOrderMode.NULLS_FIRST)
    fun nullsLast(): Order = Order(expression, orderMode, NullOrderMode.NULLS_LAST)

    fun renderTo(context: SqlRenderContext) {
        expression?.renderTo(context)
        context.append(if (orderMode == OrderMode.DESC) " desc" else " asc")
        when (nullOrderMode) {
            NullOrderMode.NULLS_FIRST -> context.append(" nulls first")
            NullOrderMode.NULLS_LAST -> context.append(" nulls last")
            else -> {}
        }
    }

    companion object {
        fun makeOrders(table: Props, vararg codes: String): List<Order> =
            makeCustomOrders(
                { path, orderMode, nullOrderMode ->
                    Order(orderedExpression(table, path), orderMode, nullOrderMode)
                },
                *codes
            )

        fun <O> makeCustomOrders(
            creator: (String, OrderMode, NullOrderMode) -> O,
            vararg codes: String
        ): List<O> {
            val orders = mutableListOf<O>()
            for (code in codes) {
                for (part in code.split(',', ';')) {
                    val trimmed = part.trim()
                    if (trimmed.isNotEmpty()) {
                        orders += makeCustomOrder(trimmed, creator)
                    }
                }
            }
            return orders
        }

        private fun <O> makeCustomOrder(
            code: String,
            creator: (String, OrderMode, NullOrderMode) -> O
        ): O {
            val parts = code.split(Regex("\\s+"))
            var orderMode = OrderMode.ASC
            var nullOrderMode = NullOrderMode.UNSPECIFIED
            var channel = 0
            for (i in 1 until parts.size) {
                val rest = parts[i].lowercase()
                when (channel) {
                    0 -> when (rest) {
                        "asc" -> channel = 1
                        "desc" -> {
                            channel = 1
                            orderMode = OrderMode.DESC
                        }
                        "nulls" -> channel = 2
                        else -> throw IllegalArgumentException(
                            "Illegal order code \"$code\", \"asc\", \"desc\" or \"nulls\" is expected after property path"
                        )
                    }
                    1 -> if ("nulls" == rest) {
                        channel = 2
                    } else {
                        throw IllegalArgumentException(
                            "Illegal order code \"$code\", \"nulls\" is expected but \"$rest\" is found"
                        )
                    }
                    2 -> when (rest) {
                        "first" -> {
                            channel = 3
                            nullOrderMode = NullOrderMode.NULLS_FIRST
                        }
                        "last" -> {
                            channel = 3
                            nullOrderMode = NullOrderMode.NULLS_LAST
                        }
                        else -> throw IllegalArgumentException(
                            "Illegal order code \"$code\", \"first\" or \"last\" is expected after \"nulls\""
                        )
                    }
                    else -> throw IllegalArgumentException(
                        "Illegal order code \"$code\", unexpected token \"$rest\""
                    )
                }
            }
            if (channel == 2) {
                throw IllegalArgumentException(
                    "Illegal order code \"$code\", \"first\" or \"last\" is expected after \"nulls\""
                )
            }
            return creator(parts[0], orderMode, nullOrderMode)
        }

        fun orderedExpression(table: Props, path: String): Expression<*> {
            val props = orderedPropChain(table.immutableType, path)
            var joinType = JoinType.INNER
            var source: Props = table
            var expr: Expression<*>? = null
            for (prop in props) {
                if (immutablePropIsReference(prop, TargetLevel.PERSISTENT)) {
                    if (immutablePropIsNullable(prop)) {
                        joinType = JoinType.LEFT
                    }
                    source = source.join<Table<*>>(prop.name, joinType)
                } else {
                    expr = source.get<Expression<*>>(prop.name)
                }
            }
            return expr ?: throw AssertionError("Internal bug, illegal path \"$path\"")
        }

        fun orderedPropChain(type: ImmutableType, path: String): List<ImmutableProp> {
            val props = mutableListOf<ImmutableProp>()
            var currentType = type
            var remainingPath = path
            while (remainingPath.isNotEmpty()) {
                val dotIndex = remainingPath.indexOf('.')
                val propName = if (dotIndex == -1) remainingPath else remainingPath.substring(0, dotIndex)
                val restPath = if (dotIndex == -1) "" else remainingPath.substring(dotIndex + 1)
                val prop = currentType.props[propName]
                    ?: throw IllegalArgumentException(
                        "Cannot resolve ordered property path \"$remainingPath\" from \"$currentType\", there is no property \"$propName\" in \"$currentType\""
                    )
                if (immutablePropIsReferenceList(prop, TargetLevel.OBJECT) || immutablePropIsScalarList(prop)) {
                    throw IllegalArgumentException(
                        "Cannot resolve ordered property path \"$remainingPath\" from \"$currentType\", the property \"$prop\" cannot be list"
                    )
                }
                if (restPath.isEmpty() && !immutablePropIsScalar(prop, TargetLevel.OBJECT)) {
                    throw IllegalArgumentException(
                        "Cannot resolve ordered property path \"$remainingPath\" from \"$currentType\", \"$prop\" is the last property of the path but it is not scalar"
                    )
                }
                if (restPath.isNotEmpty() && !immutablePropIsReference(prop, TargetLevel.PERSISTENT) && !immutablePropIsEmbedded(prop, EmbeddedLevel.BOTH)) {
                    throw IllegalArgumentException(
                        "Cannot resolve ordered property path \"$remainingPath\" from \"$currentType\", \"$prop\" is not the last property of path but it is neither reference nor embedded"
                    )
                }
                props.add(prop)
                remainingPath = restPath
                prop.targetType?.let { currentType = it }
            }
            return props
        }
    }
}
