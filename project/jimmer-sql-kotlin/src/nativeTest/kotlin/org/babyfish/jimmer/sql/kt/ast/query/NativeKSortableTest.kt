package org.babyfish.jimmer.sql.kt.ast.query

import kotlin.test.Test
import kotlin.test.assertEquals
import org.babyfish.jimmer.compat.PlatformSupplier
import org.babyfish.jimmer.sql.ast.query.Order
import org.babyfish.jimmer.sql.kt.ast.expression.KExpression
import org.babyfish.jimmer.sql.kt.ast.expression.KNonNullExpression
import org.babyfish.jimmer.sql.kt.ast.expression.asc
import org.babyfish.jimmer.sql.kt.ast.expression.value
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.sql.kt.ast.expression.KPropExpression
import org.babyfish.jimmer.sql.kt.ast.table.KNonNullProps
import org.babyfish.jimmer.sql.kt.ast.table.KNonNullTable
import org.babyfish.jimmer.sql.kt.ast.table.KNullableTable
import org.babyfish.jimmer.sql.kt.KSubQueries
import org.babyfish.jimmer.sql.kt.KWildSubQueries
import org.babyfish.jimmer.sql.kt.filter.KFilterArgs
import kotlin.reflect.KProperty1

private class FakeNonNullProps : KNonNullProps<Any> {
    override fun <X : Any> get(prop: String): KPropExpression<X> = error("unused")
    override fun <X : Any> get(prop: ImmutableProp): KPropExpression<X> = error("unused")
    override fun <X : Any> getId(): KPropExpression<X> = error("unused")
    override fun <X : Any> getAssociatedId(prop: String): KPropExpression<X> = error("unused")
    override fun <X : Any> getAssociatedId(prop: ImmutableProp): KPropExpression<X> = error("unused")
    override fun <X : Any> join(prop: String): KNonNullTable<X> = error("unused")
    override fun <X : Any> join(prop: ImmutableProp): KNonNullTable<X> = error("unused")
    override fun <X : Any> joinReference(prop: KProperty1<Any, X?>): KNonNullTable<X> = error("unused")
    override fun <X : Any> joinList(prop: KProperty1<Any, List<X>>): KNonNullTable<X> = error("unused")
    override fun <X : Any> outerJoin(prop: String): KNullableTable<X> = error("unused")
    override fun <X : Any> outerJoin(prop: ImmutableProp): KNullableTable<X> = error("unused")
    override fun <X : Any> outerJoinReference(prop: KProperty1<Any, X?>): KNullableTable<X> = error("unused")
    override fun <X : Any> outerJoinList(prop: KProperty1<Any, List<X>>): KNullableTable<X> = error("unused")
    override fun <X : Any> inverseJoin(backProp: ImmutableProp): KNonNullTable<X> = error("unused")
    override fun <X : Any> inverseJoinReference(backProp: KProperty1<X, Any?>): KNonNullTable<X> = error("unused")
    override fun <X : Any> inverseJoinList(backProp: KProperty1<X, List<Any>>): KNonNullTable<X> = error("unused")
    override fun <X : Any> inverseOuterJoin(backProp: ImmutableProp): KNullableTable<X> = error("unused")
    override fun <X : Any> inverseOuterJoinReference(backProp: KProperty1<X, Any?>): KNullableTable<X> = error("unused")
    override fun <X : Any> inverseOuterJoinList(backProp: KProperty1<X, List<Any>>): KNullableTable<X> = error("unused")
}

private class FakeFilterArgs : KFilterArgs<Any> {
    override val table: KNonNullProps<Any> = FakeNonNullProps()
    override val subQueries: KSubQueries<KNonNullProps<Any>> get() = error("unused")
    override val wildSubQueries: KWildSubQueries<KNonNullProps<Any>> get() = error("unused")
    val predicates = mutableListOf<KNonNullExpression<Boolean>>()
    val orders = mutableListOf<Order>()
    override fun where(vararg predicates: KNonNullExpression<Boolean>?) {
        this.predicates += predicates.filterNotNull()
    }
    override fun where(block: () -> KNonNullExpression<Boolean>?) {
        block()?.let { predicates += it }
    }
    override fun orderBy(vararg expressions: KExpression<*>?) {}
    override fun orderBy(vararg orders: Order?) {
        this.orders += orders.filterNotNull()
    }
    override fun orderBy(orders: List<Order?>) {
        this.orders += orders.filterNotNull()
    }
}

class NativeKSortableTest {
    @Test
    fun testKFilterableAndSortableDefaults() {
        val args = FakeFilterArgs()
        val predicate = value(true)
        val order = value(1).asc()
        args.whereIf(true, predicate)
        args.whereIf(false, predicate)
        args.whereIf(true, PlatformSupplier { predicate })
        args.whereIf(false, PlatformSupplier { error("must not run") })
        assertEquals(2, args.predicates.size)

        args.orderByIf(true, order)
        args.orderByIf(false, order)
        args.orderByIf(true, listOf(order))
        args.orderByIf(false, listOf(order))
        args.orderByIf(true, PlatformSupplier { listOf(order) })
        args.orderByIf(false, PlatformSupplier { error("must not run") })
        assertEquals(3, args.orders.size)
    }
}
