package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.ImmutableObjects
import org.babyfish.jimmer.impl.util.Classes
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.TypedProp
import org.babyfish.jimmer.runtime.DraftSpi
import org.babyfish.jimmer.sql.ast.ComparableExpression
import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.NumericExpression
import org.babyfish.jimmer.sql.ast.Predicate
import org.babyfish.jimmer.sql.ast.StringExpression
import org.babyfish.jimmer.sql.ast.impl.Ast
import org.babyfish.jimmer.sql.ast.impl.Literals
import org.babyfish.jimmer.sql.ast.impl.ValueExpressionFactories
import org.babyfish.jimmer.sql.ast.impl.query.FilterLevel
import org.babyfish.jimmer.sql.ast.impl.query.Queries
import org.babyfish.jimmer.sql.ast.mutation.QueryReason
import org.babyfish.jimmer.sql.ast.mutation.UpdateCondition
import org.babyfish.jimmer.sql.ast.mutation.ValueExpressionFactory
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.runtime.ExecutionPurpose
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import java.util.ArrayList
import java.util.LinkedHashSet

object SaveUpdateConditions {

    private const val DISABLED_JOIN_REASON =
        "Joining is disabled for save update-where predicates"

    @JvmStatic
    fun validate(ctx: SaveContext, drafts: List<DraftSpi>): Boolean {
        if (drafts.isEmpty()) {
            return false
        }
        val type = ctx.path.type
        if (ctx.path.parent == null) {
            validateConfiguredTypes(ctx.options, type)
        }
        val typedCondition = ctx.options.getUpdateWhere(type) ?: return false
        val shapes = LinkedHashSet<Shape>()
        for (draft in drafts) {
            shapes.add(Shape.of(ctx.options.sqlClient, draft, null))
        }
        var active = false
        for (shape in shapes) {
            val predicate = validate(ctx, shape, typedCondition)
            if (predicate != null) {
                if (ctx.updateWherePredicate == null) {
                    ctx.updateWherePredicate = predicate
                }
                active = true
            }
        }
        return active
    }

    private fun validateConfiguredTypes(options: SaveOptions, savedType: ImmutableType) {
        val savedFamily = familyType(savedType)
        for (configuredType in options.updateWheres.keys) {
            if (familyType(configuredType) !== savedFamily) {
                throw IllegalArgumentException(
                    "The update-where table type \"" + configuredType +
                        "\" is unrelated to the saved entity type \"" + savedType + "\""
                )
            }
        }
    }

    private fun familyType(type: ImmutableType): ImmutableType {
        val rootType = type.inheritanceRoot
        return rootType ?: type
    }

    @Suppress("UNCHECKED_CAST")
    private fun validate(
        ctx: SaveContext,
        shape: Shape,
        typedCondition: TypedUpdateCondition
    ): Predicate? {
        val tableType = SaveExpressionUtils.physicalTableType(shape.type)
        val sqlClient = ctx.options.sqlClient
        val table = SaveExpressionUtils.table(
            sqlClient,
            typedCondition.type,
            DISABLED_JOIN_REASON
        ) as Table<Any?>
        val condition = typedCondition.condition as UpdateCondition<Any?, Table<Any?>>
        val predicate = condition.predicate(
            table,
            ValueExpressionFactories.of<Any?>()
        )
        if (predicate == null) {
            return null
        }
        SaveExpressionUtils.validate(
            predicate as Ast,
            sqlClient,
            tableType,
            shape,
            "A save update-where predicate",
            "the save update-where predicate"
        )
        return predicate
    }

    @Suppress("UNCHECKED_CAST")
    @JvmStatic
    fun isAllowed(ctx: SaveContext, draft: DraftSpi): Boolean {
        val typedCondition = ctx.options.getUpdateWhere(ctx.path.type) ?: return true
        val type = ctx.path.type
        val id = draft.__get(type.idProp.id)
        val ids: List<Any?> = Queries.createQuery<Any?>(
            ctx.options.sqlClient,
            type,
            ExecutionPurpose.command(QueryReason.UPDATE_WHERE),
            FilterLevel.IGNORE_USER_FILTERS
        ) { q, table ->
            q.where(table.get<Any?>(type.idProp).eq(id))
            val condition = typedCondition.condition as UpdateCondition<Any?, Table<Any?>>
            val predicate = condition.predicate(
                table as Table<Any?>,
                DraftValueExpressionFactory(draft)
            )
            if (predicate == null) {
                q.select(table.get<Any?>(type.idProp))
            } else {
                q.where(predicate)
                q.select(table.get<Any?>(type.idProp))
            }
        }.forUpdate(ctx.options.isPessimisticLocked(type)).execute(ctx.con)
        return ids.isNotEmpty()
    }

    @Suppress("UNCHECKED_CAST")
    private class DraftValueExpressionFactory(
        private val draft: DraftSpi
    ) : ValueExpressionFactory<Any?> {

        override fun <V> newValue(prop: TypedProp.Scalar<Any?, V>): Expression<V> =
            newValue(prop.unwrap())

        override fun newString(prop: TypedProp.Scalar<Any?, String>): StringExpression {
            val value = value(prop.unwrap()) as String?
            return if (value != null) Literals.string(value) else Expression.string().sql("null")
        }

        override fun <N> newNumber(
            prop: TypedProp.Scalar<Any?, N>
        ): NumericExpression<N> where N : Number, N : Comparable<N> {
            val value = value(prop.unwrap()) as N?
            return if (value != null) {
                Literals.number(value)
            } else {
                Expression.numeric().sql(
                    Classes.boxTypeOf(prop.unwrap().returnClass) as Class<N>,
                    "null"
                )
            }
        }

        override fun <C : Comparable<*>> newComparable(
            prop: TypedProp.Scalar<Any?, C>
        ): ComparableExpression<C> {
            val value = value(prop.unwrap()) as C?
            return if (value != null) {
                Literals.comparable(value)
            } else {
                Expression.comparable().sql(
                    Classes.boxTypeOf(prop.unwrap().returnClass) as Class<C>,
                    "null"
                )
            }
        }

        override fun <V> newValue(prop: ImmutableProp): Expression<V> {
            val value = value(prop)
            return if (value != null) {
                Literals.any(value) as Expression<V>
            } else {
                Expression.any().sql(
                    Classes.boxTypeOf(prop.returnClass) as Class<V>,
                    "null"
                )
            }
        }

        private fun value(prop: ImmutableProp): Any? {
            if (prop.isDiscriminator) {
                return ImmutableObjects.getDiscriminator(draft)
            }
            return draft.__get(prop.id)
        }
    }
}
