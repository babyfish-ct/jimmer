package org.babyfish.jimmer.sql.kt.ast.table.impl

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.ast.expr.BinaryOperator
import org.babyfish.jimmer.sql.ast.expr.ComparisonPredicate
import org.babyfish.jimmer.sql.ast.expr.ConstantExpression
import org.babyfish.jimmer.sql.ast.expr.InPredicate
import org.babyfish.jimmer.sql.ast.expr.PredicateNode
import org.babyfish.jimmer.sql.kt.ast.expression.KNonNullExpression
import org.babyfish.jimmer.sql.kt.ast.expression.NativeNonNullKExpression
import org.babyfish.jimmer.sql.kt.ast.table.KNonNullTableEx
import org.babyfish.jimmer.sql.kt.ast.table.KNullableTableEx
import org.babyfish.jimmer.sql.kt.ast.table.KTableEx
import org.babyfish.jimmer.sql.kt.impl.NativeColumnNode
import org.babyfish.jimmer.sql.kt.impl.NativeNonNullTable
import org.babyfish.jimmer.sql.kt.impl.NativeNullableTable
import org.babyfish.jimmer.sql.kt.impl.NativeTableCore
import org.babyfish.jimmer.sql.kt.impl.nativeColumnName
import kotlin.reflect.KClass

private class ConstantBooleanPredicate(private val value: Boolean) : PredicateNode {
    override fun render(context: org.babyfish.jimmer.sql.db.SqlRenderContext) {
        context.append(if (value) "1 = 1" else "1 = 0")
    }
}

object KPolymorphicTables {

    private fun coreOf(table: KTableEx<*>): NativeTableCore =
        when (table) {
            is NativeNonNullTable<*> -> table.core
            is NativeNullableTable<*> -> table.core
            else -> throw IllegalArgumentException("Unsupported native table implementation: ${table::class}")
        }

    @Suppress("UNCHECKED_CAST")
    fun <S : Any> treatAs(table: KTableEx<*>, type: KClass<S>): KNonNullTableEx<S> {
        val source = coreOf(table)
        val targetType = ImmutableType.get(type)
        if (targetType === source.immutableType) {
            return NativeNonNullTable<S>(source)
        }
        val target = createTreatAsTable(source, targetType, outer = false)
        return NativeNonNullTable<S>(target)
    }

    @Suppress("UNCHECKED_CAST")
    fun <S : Any> tryTreatAs(table: KTableEx<*>, type: KClass<S>): KNullableTableEx<S> {
        val source = coreOf(table)
        val targetType = ImmutableType.get(type)
        if (targetType === source.immutableType) {
            return NativeNullableTable<S>(source)
        }
        val target = createTreatAsTable(source, targetType, outer = true)
        return NativeNullableTable<S>(target)
    }

    private fun createTreatAsTable(
        source: NativeTableCore,
        targetType: ImmutableType,
        outer: Boolean
    ): NativeTableCore {
        val scope = source.scope
            ?: throw IllegalStateException("treatAs requires a query scope")
        source.materializeReferenceJoin()
        val base = source.resolveTable()
        val alias = scope.nextAlias()
        val target = NativeTableCore(scope, targetType, alias, base.nullable || outer)
        val root = targetType.inheritanceRoot ?: targetType
        val info = root.inheritanceInfo
        if (info != null) {
            val discriminator = targetType.props[info.discriminatorProp.name] ?: info.discriminatorProp
            val sourceId = base.immutableType.idProp
            val targetId = targetType.idProp
            val discriminatorColumn = discriminator.columnName ?: nativeColumnName(discriminator)
            val values = linkedSetOf<ImmutableType>()
            values.add(targetType)
            values.addAll(targetType.allDerivedTypes.filter { it.isInstantiable })
            val discriminatorValues = values.mapNotNull { it.discriminatorValue }.distinct()
            val discriminatorPredicate: PredicateNode? = when (discriminatorValues.size) {
                0 -> null
                1 -> ComparisonPredicate(
                    NativeColumnNode<Any>(target, discriminator, discriminatorColumn),
                    BinaryOperator.EQ,
                    ConstantExpression(discriminatorValues[0])
                )
                else -> @Suppress("UNCHECKED_CAST") org.babyfish.jimmer.sql.ast.expr.InPredicate(
                    NativeColumnNode<Any>(target, discriminator, discriminatorColumn) as
                        org.babyfish.jimmer.sql.ast.expr.ExpressionNode<Any?>,
                    discriminatorValues.map { ConstantExpression(it) }
                )
            }
            val idPredicate = ComparisonPredicate(
                NativeColumnNode<Any>(base, sourceId, nativeColumnName(sourceId)),
                BinaryOperator.EQ,
                NativeColumnNode<Any>(target, targetId, nativeColumnName(targetId))
            )
            val condition = if (discriminatorPredicate == null) {
                idPredicate
            } else {
                org.babyfish.jimmer.sql.ast.expr.LogicalPredicate(
                    "and",
                    idPredicate,
                    discriminatorPredicate
                )
            }
            scope.addJoin(base, target, outer, condition, null)
        }
        return target
    }

    fun instanceOf(table: KTableEx<*>, type: KClass<*>): KNonNullExpression<Boolean> =
        NativeNonNullKExpression(predicate(coreOf(table), ImmutableType.get(type), exact = false))

    fun exactType(table: KTableEx<*>, type: KClass<*>): KNonNullExpression<Boolean> =
        NativeNonNullKExpression(predicate(coreOf(table), ImmutableType.get(type), exact = true))

    private fun predicate(
        table: NativeTableCore,
        targetType: ImmutableType,
        exact: Boolean
    ): PredicateNode {
        val root = targetType.inheritanceRoot
            ?: table.immutableType.inheritanceRoot
            ?: return ConstantBooleanPredicate(true)
        val info = root.inheritanceInfo
            ?: return ConstantBooleanPredicate(true)
        val discriminator: ImmutableProp = info.discriminatorProp
        val column = table.immutableType.props[discriminator.name]?.columnName
            ?: discriminator.columnName
            ?: nativeColumnName(discriminator)
        val columnNode = NativeColumnNode<Any>(table, discriminator, column)
        val values: List<String> = if (exact) {
            listOfNotNull(targetType.discriminatorValue)
        } else {
            val candidates = linkedSetOf<ImmutableType>()
            candidates.add(root)
            candidates.addAll(root.allDerivedTypes)
            candidates.filter { targetType.isAssignableFrom(it) && it.isInstantiable }
                .mapNotNull { it.discriminatorValue }
        }
        if (values.isEmpty()) {
            return ConstantBooleanPredicate(false)
        }
        if (values.size == 1) {
            return ComparisonPredicate(
                columnNode,
                BinaryOperator.EQ,
                ConstantExpression(values[0])
            )
        }
        @Suppress("UNCHECKED_CAST")
        return org.babyfish.jimmer.sql.ast.expr.InPredicate(
            columnNode as org.babyfish.jimmer.sql.ast.expr.ExpressionNode<Any?>,
            values.map { ConstantExpression(it) }
        )
    }
}
