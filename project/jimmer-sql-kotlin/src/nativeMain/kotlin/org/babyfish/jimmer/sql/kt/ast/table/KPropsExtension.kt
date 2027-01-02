package org.babyfish.jimmer.sql.kt.ast.table

import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.TargetLevel
import org.babyfish.jimmer.meta.immutablePropIsReference
import org.babyfish.jimmer.sql.ast.asLegacyExpression
import org.babyfish.jimmer.sql.ast.expr.eq
import org.babyfish.jimmer.sql.ast.query.Order
import org.babyfish.jimmer.sql.kt.ast.expression.KEmbeddedPropExpression
import org.babyfish.jimmer.sql.kt.ast.expression.KExpression
import org.babyfish.jimmer.sql.kt.ast.expression.KNonNullExpression
import org.babyfish.jimmer.sql.kt.ast.expression.isNotNull
import org.babyfish.jimmer.sql.kt.ast.expression.isNull
import org.babyfish.jimmer.sql.kt.ast.expression.nativeNode
import org.babyfish.jimmer.sql.kt.impl.NativeNonNullTable
import org.babyfish.jimmer.sql.kt.impl.NativeNullableTable

fun KTable<*>.isNull(): KNonNullExpression<Boolean> =
    getId<Any>().isNull()

fun KTable<*>.isNotNull(): KNonNullExpression<Boolean> =
    getId<Any>().isNotNull()

fun KProps<*>.makeOrders(vararg codes: String): List<Order> =
    Order.makeCustomOrders(
        { path, orderMode, nullOrderMode ->
            var source: KProps<*> = this
            var expression: KExpression<*>? = null
            for (prop in Order.orderedPropChain(nativeImmutableType(), path)) {
                if (immutablePropIsReference(prop, TargetLevel.PERSISTENT)) {
                    source = if (prop.isNullable) {
                        source.outerJoin<Any>(prop)
                    } else {
                        source.join<Any>(prop)
                    }
                    expression = null
                } else {
                    val current = expression
                    expression = if (current is KEmbeddedPropExpression<*>) {
                        current.get<Any>(prop)
                    } else {
                        source.get<Any>(prop)
                    }
                }
            }
            val expr = expression ?: throw AssertionError("Illegal order path \"$path\"")
            Order(expr.nativeNode.asLegacyExpression(), orderMode, nullOrderMode)
        },
        *codes
    )

private fun KProps<*>.nativeImmutableType(): ImmutableType =
    when (this) {
        is NativeNonNullTable<*> -> core.immutableType
        is NativeNullableTable<*> -> core.immutableType
        else -> throw IllegalArgumentException("Unsupported KProps implementation: ${this::class}")
    }
