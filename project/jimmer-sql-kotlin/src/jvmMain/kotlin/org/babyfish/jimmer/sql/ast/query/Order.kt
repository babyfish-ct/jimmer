package org.babyfish.jimmer.sql.ast.query

import org.babyfish.jimmer.lang.NewChain
import org.babyfish.jimmer.meta.EmbeddedLevel
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.NullOrderMode
import org.babyfish.jimmer.meta.TargetLevel
import org.babyfish.jimmer.sql.JoinType
import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.PropExpression
import org.babyfish.jimmer.sql.ast.table.Props
import org.babyfish.jimmer.sql.ast.table.Table
import java.util.ArrayList
import java.util.Locale
import java.util.Objects
import java.util.regex.Pattern

open class Order(
    expression: Expression<*>?,
    orderMode: OrderMode?,
    nullOrderMode: NullOrderMode?
) {

    open val expression: Expression<*> = Objects.requireNonNull(expression)!!

    open val orderMode: OrderMode = Objects.requireNonNull(orderMode)!!

    open val nullOrderMode: NullOrderMode = Objects.requireNonNull(nullOrderMode)!!

    @NewChain
    fun nullsFirst(): Order =
        Order(expression, orderMode, NullOrderMode.NULLS_FIRST)

    @NewChain
    fun nullsLast(): Order =
        Order(expression, orderMode, NullOrderMode.NULLS_LAST)

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other == null || javaClass != other.javaClass) return false
        other as Order
        return expression == other.expression &&
            orderMode == other.orderMode &&
            nullOrderMode == other.nullOrderMode
    }

    override fun hashCode(): Int =
        Objects.hash(expression, orderMode, nullOrderMode)

    override fun toString(): String =
        "Order{expression=$expression, orderMode=$orderMode, nullOrderMode=$nullOrderMode}"

    fun interface CustomOrderCreator<O> {
        fun create(path: String, orderMode: OrderMode, nullOrderMode: NullOrderMode): O
    }

    companion object {

        private val SEPARATOR_PATTERN = Pattern.compile("[,;]")

        private val WHITESPACE_PATTERN = Pattern.compile("\\s+")

        /**
         * Parse dynamic code to jimmer order list,
         *
         * For example:
         *
         * ```
         * q.makeOrders(
         *     Order.orders(
         *         table,
         *         "name asc, parent.name desc nulls last"
         *         "edition desc",
         *         "region.segment.size; region.segment.cost desc"
         *     )
         * )
         * ```
         */
        @JvmStatic
        fun makeOrders(table: Props, vararg codes: String): List<Order> {
            val creator = CustomOrderCreator<Order> { path, orderMode, nullOrderMode ->
                Order(
                    orderedExpression(table, path),
                    orderMode,
                    nullOrderMode
                )
            }
            return makeCustomOrders(creator, *codes)
        }

        /**
         * Parse dynamic code to order list of third-party library, such as `Sort.Order` of spring-data,
         *
         * For example: cast to list whose element type is `Sort.Order` of spring data
         *
         * ```
         * List<Sort.Order> orders =
         *     Order.makeCustomOrders(
         *         (path, orderMode, nullOrderMode) -> {
         *             NullHandling nullHandling;
         *             switch (nullOrderMode) {
         *                 case NullOrderMode.NULLS_FIRST:
         *                     nullHandling = NullHandling.NULLS_FIRST;
         *                     break;
         *                 case NullOrderMode.NULLS_LAST:
         *                     nullHandling = NullHandling.NULLS_LAST;
         *                     break;
         *                 default:
         *                     nullHandling = NullHandling.NATIVE;
         *                     break;
         *             }
         *             return new Sort.Order(
         *                 path,
         *                 orderMode == OrderMode.DESC ? Direction.DESC : Direction.ASC,
         *                 nullHandling
         *             );
         *         },
         *         "name asc, parent.name desc nulls last"
         *         "edition desc",
         *         "region.segment.size; region.segment.cost desc"
         *     )
         * );
         * ```
         */
        @JvmStatic
        fun <O> makeCustomOrders(
            creator: CustomOrderCreator<O>,
            vararg codes: String
        ): List<O> {
            val orders = ArrayList<O>()
            for (code in codes) {
                for (part in SEPARATOR_PATTERN.split(code)) {
                    val trimmed = part.trim()
                    if (trimmed.isNotEmpty()) {
                        orders.add(makeCustomOrder(trimmed, creator))
                    }
                }
            }
            return orders
        }

        private fun <O> makeCustomOrder(code: String, creator: CustomOrderCreator<O>): O {

            val parts = WHITESPACE_PATTERN.split(code)
            var orderMode = OrderMode.ASC
            var nullOrderMode = NullOrderMode.UNSPECIFIED

            // 0: asc | desc, 1: nulls, 2: first | last, 3: end
            var channel = 0

            for (i in 1 until parts.size) {
                val rest = parts[i].lowercase(Locale.getDefault())
                when (channel) {
                    0 -> when (rest) {
                        "asc" -> channel = 1
                        "desc" -> {
                            channel = 1
                            orderMode = OrderMode.DESC
                        }
                        "nulls" -> channel = 2
                        else -> throw IllegalArgumentException(
                            "Illegal order code \"$code\"," +
                                "\"asc\", \"desc\" or \"nulls\" is expected after property path"
                        )
                    }
                    1 -> if ("nulls" == rest) {
                        channel = 2
                    } else {
                        throw IllegalArgumentException(
                            "Illegal order code \"$code\"" +
                                "\"nulls\" is expected but \"$rest\" is found"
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
                            "Illegal order code \"$code\"," +
                                "\"asc\", \"desc\" or \"nulls\" is expected after property path"
                        )
                    }
                    3 -> throw IllegalArgumentException(
                        "Illegal order code \"$code\"," +
                            "unexpected token \"$rest\""
                    )
                }
            }
            if (channel == 2) {
                throw IllegalArgumentException(
                    "Illegal order code \"$code\", " +
                        "\"first\" or \"last\" is expected after \"nulls\""
                )
            }
            return creator.create(parts[0], orderMode, nullOrderMode)
        }

        @JvmStatic
        fun orderedExpression(table: Props, path: String): Expression<*> {
            val props = orderedPropChain(table.immutableType, path)
            var joinType = JoinType.INNER
            var source: Props = table
            var expr: Expression<*>? = null
            for (prop in props) {
                if (prop.isReference(TargetLevel.PERSISTENT)) {
                    if (prop.isNullable) {
                        joinType = JoinType.LEFT
                    }
                    source = source.join<Table<*>>(prop.name, joinType)
                } else if (expr != null) {
                    expr = (expr as PropExpression.Embedded<*>).get<Expression<*>>(prop.name)
                } else {
                    expr = source.get<Expression<*>>(prop.name)
                }
            }
            if (expr == null) {
                throw AssertionError("Internal bug, illegal path \"$path\"")
            }
            return expr
        }

        @JvmStatic
        fun orderedPropChain(type: ImmutableType, path: String): List<ImmutableProp> {
            val props = ArrayList<ImmutableProp>()
            var currentType = type
            var remainingPath = path
            while (remainingPath.isNotEmpty()) {
                val dotIndex = remainingPath.indexOf('.')
                val propName = if (dotIndex == -1) remainingPath else remainingPath.substring(0, dotIndex)
                val restPath = if (dotIndex == -1) "" else remainingPath.substring(dotIndex + 1)
                val prop = currentType.props.get(propName)
                if (prop == null) {
                    throw IllegalArgumentException(
                        "Cannot resolve ordered property path \"" +
                            remainingPath +
                            "\" from \"" +
                            currentType +
                            "\", there is no property \"" +
                            propName +
                            "\" in \"" +
                            currentType +
                            "\""
                    )
                }
                if (prop.isReferenceList(TargetLevel.OBJECT) || prop.isScalarList) {
                    throw IllegalArgumentException(
                        "Cannot resolve ordered property path \"" +
                            remainingPath +
                            "\" from \"" +
                            currentType +
                            "\", the property \"" +
                            prop +
                            "\" cannot be list"
                    )
                }
                if (restPath.isEmpty() && !prop.isScalar(TargetLevel.OBJECT)) {
                    throw IllegalArgumentException(
                        "Cannot resolve ordered property path \"" +
                            remainingPath +
                            "\" from \"" +
                            currentType +
                            "\", \"" +
                            prop +
                            "\" is the last property of the path but it is not scalar"
                    )
                }
                if (restPath.isNotEmpty() && !prop.isReference(TargetLevel.PERSISTENT) && !prop.isEmbedded(EmbeddedLevel.BOTH)) {
                    throw IllegalArgumentException(
                        "Cannot resolve ordered property path \"" +
                            remainingPath +
                            "\" from \"" +
                            currentType +
                            "\", \"" +
                            prop +
                            "\" is not the last property of path but it is neither reference nor embedded"
                    )
                }
                props.add(prop)
                remainingPath = restPath
                prop.targetType?.let { targetType ->
                    currentType = targetType
                }
            }
            return props
        }
    }
}
