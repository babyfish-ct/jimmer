package org.babyfish.jimmer.sql.ast.query.specification

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.sql.ast.LikeMode
import org.babyfish.jimmer.sql.ast.expr.ColumnExpression
import org.babyfish.jimmer.sql.ast.expr.ComparisonPredicate
import org.babyfish.jimmer.sql.ast.expr.ConstantExpression
import org.babyfish.jimmer.sql.ast.expr.ExpressionNode
import org.babyfish.jimmer.sql.ast.expr.InPredicate
import org.babyfish.jimmer.sql.ast.expr.LikePredicate
import org.babyfish.jimmer.sql.ast.expr.NullCheckPredicate
import org.babyfish.jimmer.sql.ast.expr.BinaryOperator
import org.babyfish.jimmer.sql.ast.expr.PredicateNode
import org.babyfish.jimmer.sql.kt.ast.expression.KNonNullExpression
import org.babyfish.jimmer.sql.kt.ast.expression.NativeNonNullKExpression
import org.babyfish.jimmer.sql.kt.impl.NativeColumnNode
import org.babyfish.jimmer.sql.kt.impl.NativeTableCore
import org.babyfish.jimmer.sql.kt.impl.isNativeEmbedded
import org.babyfish.jimmer.sql.kt.impl.nativeAssociationColumnName
import org.babyfish.jimmer.sql.kt.impl.nativeColumnName
import org.babyfish.jimmer.sql.kt.impl.nativeEmbeddedLeafColumn

/**
 * Native predicate builder used by generated Kotlin specification DTOs.
 *
 * It records rendered predicate expressions for [KSpecificationArgs.predicates]
 * without requiring JVM table/query implementation details.
 */
class PredicateApplier internal constructor(
    private val predicates: MutableList<KNonNullExpression<Boolean>>,
    private val table: NativeTableCore? = null
) {
    private val path = ArrayList<ImmutableProp>()

    fun push(prop: ImmutableProp) {
        path.add(prop)
    }

    fun pop() {
        if (path.isEmpty()) {
            throw IllegalStateException("No context to be pop")
        }
        path.removeAt(path.size - 1)
    }

    fun eq(props: Array<ImmutableProp>, value: Any?) {
        if (isEmptyValue(value)) return
        val node = props.map { prop -> comparison(prop, BinaryOperator.EQ, value) }
            .reduceOrNull { a, b -> a.or(b) }
            ?: return
        add(node)
    }

    fun ne(prop: ImmutableProp, value: Any?) {
        if (isEmptyValue(value)) return
        add(comparison(prop, BinaryOperator.NE, value))
    }

    fun gt(prop: ImmutableProp, value: Any?) {
        if (value == null) return
        add(comparison(prop, BinaryOperator.GT, value))
    }

    fun ge(prop: ImmutableProp, value: Any?) {
        if (value == null) return
        add(comparison(prop, BinaryOperator.GE, value))
    }

    fun lt(prop: ImmutableProp, value: Any?) {
        if (value == null) return
        add(comparison(prop, BinaryOperator.LT, value))
    }

    fun le(prop: ImmutableProp, value: Any?) {
        if (value == null) return
        add(comparison(prop, BinaryOperator.LE, value))
    }

    fun isNull(props: Array<ImmutableProp>, value: Boolean) {
        if (!value) return
        props.forEach { prop -> add(NullCheckPredicate(column(prop), false)) }
    }

    fun isNotNull(props: Array<ImmutableProp>, value: Boolean) {
        if (!value) return
        props.forEach { prop -> add(NullCheckPredicate(column(prop), true)) }
    }

    fun like(
        props: Array<ImmutableProp>,
        value: String?,
        insensitive: Boolean,
        matchStart: Boolean,
        matchEnd: Boolean
    ) {
        if (value.isNullOrEmpty()) return
        val mode = likeMode(matchStart, matchEnd)
        val node: PredicateNode = props.map<ImmutableProp, PredicateNode> { prop ->
            LikePredicate(
                column(prop),
                ConstantExpression(value),
                mode,
                insensitive,
                false
            )
        }.reduceOrNull { a, b -> a.or(b) } ?: return
        add(node)
    }

    fun notLike(
        prop: ImmutableProp,
        value: String?,
        insensitive: Boolean,
        matchStart: Boolean,
        matchEnd: Boolean
    ) {
        if (value.isNullOrEmpty()) return
        add(
            LikePredicate(
                column(prop),
                ConstantExpression(value),
                likeMode(matchStart, matchEnd),
                insensitive,
                true
            )
        )
    }

    fun valueIn(props: Array<ImmutableProp>, values: Collection<*>?) {
        if (values.isNullOrEmpty()) return
        val nodes = props.map { prop ->
            InPredicate(
                column(prop),
                values.map { ConstantExpression(it) },
                false
            )
        }
        nodes.forEach { add(it) }
    }

    fun valueNotIn(prop: ImmutableProp, values: Collection<*>?) {
        if (values.isNullOrEmpty()) return
        add(
            InPredicate(
                column(prop),
                values.map { ConstantExpression(it) },
                true
            )
        )
    }

    fun associatedIdEq(props: Array<ImmutableProp>, associatedId: Any?) {
        if (associatedId == null) return
        val node = props.map { prop -> comparison(prop, BinaryOperator.EQ, associatedId) }
            .reduceOrNull { a, b -> a.or(b) }
            ?: return
        add(node)
    }

    fun associatedIdNe(prop: ImmutableProp, associatedId: Any?) {
        if (associatedId == null) return
        add(comparison(prop, BinaryOperator.NE, associatedId))
    }

    fun associatedIdIn(props: Array<ImmutableProp>, associatedIds: Collection<*>?) {
        if (associatedIds.isNullOrEmpty()) return
        props.forEach { prop ->
            add(
                InPredicate(
                    column(prop),
                    associatedIds.map { ConstantExpression(it) },
                    false
                )
            )
        }
    }

    fun associatedIdNotIn(prop: ImmutableProp, associatedIds: Collection<*>?) {
        if (associatedIds.isNullOrEmpty()) return
        add(
            InPredicate(
                column(prop),
                associatedIds.map { ConstantExpression(it) },
                true
            )
        )
    }

    private fun comparison(
        prop: ImmutableProp,
        operator: BinaryOperator,
        value: Any?
    ): PredicateNode {
        val left = column(prop)
        if (value == null) {
            return NullCheckPredicate(left, operator == BinaryOperator.NE)
        }
        return ComparisonPredicate(left, operator, ConstantExpression(value))
    }

    private fun column(prop: ImmutableProp): ExpressionNode<Any?> {
        val fullPath = path + prop
        val embeddedPath = fullPath.takeIf {
            it.size > 1 && it.dropLast(1).all { ancestor -> ancestor.isNativeEmbedded() }
        }
        val leafProp = embeddedPath?.last() ?: prop
        val name = when {
            embeddedPath != null -> nativeEmbeddedLeafColumn(embeddedPath)
            prop.category == org.babyfish.jimmer.meta.ImmutablePropCategory.REFERENCE ->
                nativeAssociationColumnName(prop)
            else -> nativeColumnName(prop)
        }
        @Suppress("UNCHECKED_CAST")
        return if (table != null) {
            NativeColumnNode<Any>(table, leafProp, name) as ExpressionNode<Any?>
        } else {
            ColumnExpression<Any?>(name)
        }
    }

    private fun likeMode(matchStart: Boolean, matchEnd: Boolean): LikeMode =
        when {
            matchStart && matchEnd -> LikeMode.EXACT
            matchStart -> LikeMode.START
            matchEnd -> LikeMode.END
            else -> LikeMode.ANYWHERE
        }

    private fun isEmptyValue(value: Any?): Boolean =
        value == null || (value is String && value.isEmpty()) ||
            (value is Collection<*> && value.isEmpty())

    private fun add(node: ExpressionNode<Boolean>) {
        predicates += NativeNonNullKExpression(node)
    }
}
