package org.babyfish.jimmer.sql.kt.ast.query

import org.babyfish.jimmer.kt.DslScope
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.NullOrderMode
import org.babyfish.jimmer.meta.TargetLevel
import org.babyfish.jimmer.meta.immutablePropIsScalar
import org.babyfish.jimmer.meta.immutablePropOfKProperty
import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.query.Order
import org.babyfish.jimmer.sql.ast.query.OrderMode
import kotlin.reflect.KProperty1

@DslScope
class SortDsl<E : Any>(
    val orders: MutableList<Order> = mutableListOf()
) {

    fun asc(prop: KProperty1<E, *>, nullOrderMode: NullOrderMode = NullOrderMode.UNSPECIFIED) {
        add(prop, OrderMode.ASC, nullOrderMode)
    }

    fun desc(prop: KProperty1<E, *>, nullOrderMode: NullOrderMode = NullOrderMode.UNSPECIFIED) {
        add(prop, OrderMode.DESC, nullOrderMode)
    }

    operator fun plusAssign(orders: List<Order>) {
        this.orders += orders
    }

    private fun add(prop: KProperty1<E, *>, mode: OrderMode, nullOrderMode: NullOrderMode) {
        val immutableProp = immutablePropOfKProperty(prop)
        if (!immutablePropIsScalar(immutableProp, TargetLevel.OBJECT)) {
            throw IllegalArgumentException("\"$immutableProp\" is not scalar property")
        }
        orders += Order(Expression.column<Any>(immutableProp.name), mode, nullOrderMode)
    }
}
