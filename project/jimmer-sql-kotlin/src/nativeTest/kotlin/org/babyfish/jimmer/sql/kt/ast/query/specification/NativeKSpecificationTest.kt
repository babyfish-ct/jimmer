package org.babyfish.jimmer.sql.kt.ast.query.specification

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.babyfish.jimmer.compat.PlatformClass
import org.babyfish.jimmer.compat.platformClassOf
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.sql.kt.ast.expression.KPropExpression
import org.babyfish.jimmer.sql.kt.ast.expression.value
import org.babyfish.jimmer.sql.kt.ast.table.*

private class SpecTable : KNonNullTable<Any> {
    override fun <X : Any> get(prop: String): KPropExpression<X> = error("unused")
    override fun <X : Any> get(prop: ImmutableProp): KPropExpression<X> = error("unused")
    override fun <X : Any> getId(): KPropExpression<X> = error("unused")
    override fun <X : Any> getAssociatedId(prop: String): KPropExpression<X> = error("unused")
    override fun <X : Any> getAssociatedId(prop: ImmutableProp): KPropExpression<X> = error("unused")
    override fun <X : Any> join(prop: String): KNonNullTable<X> = error("unused")
    override fun <X : Any> join(prop: ImmutableProp): KNonNullTable<X> = error("unused")
    override fun <X : Any> joinReference(prop: kotlin.reflect.KProperty1<Any, X?>): KNonNullTable<X> = error("unused")
    override fun <X : Any> joinList(prop: kotlin.reflect.KProperty1<Any, List<X>>): KNonNullTable<X> = error("unused")
    override fun <X : Any> outerJoin(prop: String): KNullableTable<X> = error("unused")
    override fun <X : Any> outerJoin(prop: ImmutableProp): KNullableTable<X> = error("unused")
    override fun <X : Any> outerJoinReference(prop: kotlin.reflect.KProperty1<Any, X?>): KNullableTable<X> = error("unused")
    override fun <X : Any> outerJoinList(prop: kotlin.reflect.KProperty1<Any, List<X>>): KNullableTable<X> = error("unused")
    override fun <X : Any> inverseJoin(backProp: ImmutableProp): KNonNullTable<X> = error("unused")
    override fun <X : Any> inverseJoinReference(backProp: kotlin.reflect.KProperty1<X, Any?>): KNonNullTable<X> = error("unused")
    override fun <X : Any> inverseJoinList(backProp: kotlin.reflect.KProperty1<X, List<Any>>): KNonNullTable<X> = error("unused")
    override fun <X : Any> inverseOuterJoin(backProp: ImmutableProp): KNullableTable<X> = error("unused")
    override fun <X : Any> inverseOuterJoinReference(backProp: kotlin.reflect.KProperty1<X, Any?>): KNullableTable<X> = error("unused")
    override fun <X : Any> inverseOuterJoinList(backProp: kotlin.reflect.KProperty1<X, List<Any>>): KNullableTable<X> = error("unused")
    override fun asTableEx(): KTableEx<Any> = error("unused")
    override fun fetch(fetcher: org.babyfish.jimmer.sql.fetcher.Fetcher<Any>?): org.babyfish.jimmer.sql.ast.Selection<Any> = error("unused")
    override fun <S : org.babyfish.jimmer.View<Any>> fetch(staticType: kotlin.reflect.KClass<S>): org.babyfish.jimmer.sql.ast.Selection<S> = error("unused")
}

private class TrueSpec : KSpecification<Any> {
    override fun entityType(): PlatformClass<Any> = platformClassOf(Any::class) as PlatformClass<Any>
    override fun applyTo(args: KSpecificationArgs<Any>) {
        args.where(value(true))
    }
}

private class FalseSpec : KSpecification<Any> {
    override fun entityType(): PlatformClass<Any> = platformClassOf(Any::class) as PlatformClass<Any>
    override fun applyTo(args: KSpecificationArgs<Any>) {
        args.where(value(false))
    }
}

class NativeKSpecificationTest {
    @Test
    fun testComposition() {
        assertNull(KSpecification.and<Any>())
        assertNull(KSpecification.or<Any>())
        val and = KSpecification.and(TrueSpec(), FalseSpec())!!
        val args = KSpecificationArgs(SpecTable())
        and.applyTo(args)
        assertEquals(1, args.predicates.size)

        val or = KSpecification.or(TrueSpec(), FalseSpec())!!
        val args2 = KSpecificationArgs(SpecTable())
        or.applyTo(args2)
        assertEquals(1, args2.predicates.size)

        val not = KSpecification.not(TrueSpec())!!
        val args3 = KSpecificationArgs(SpecTable())
        not.applyTo(args3)
        assertEquals(1, args3.predicates.size)
        assertEquals(args.table, args.child<Any>().table)
    }
}
