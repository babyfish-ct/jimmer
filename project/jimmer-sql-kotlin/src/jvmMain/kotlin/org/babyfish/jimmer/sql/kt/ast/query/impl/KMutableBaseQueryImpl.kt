package org.babyfish.jimmer.sql.kt.ast.query.impl

import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.Selection
import org.babyfish.jimmer.sql.ast.impl.AstContext
import org.babyfish.jimmer.sql.ast.impl.query.MutableBaseQueryImpl
import org.babyfish.jimmer.sql.ast.impl.query.MutableStatementImplementor
import org.babyfish.jimmer.sql.ast.query.ConfigurableBaseQuery
import org.babyfish.jimmer.sql.ast.query.Order
import org.babyfish.jimmer.sql.ast.table.BaseTable
import org.babyfish.jimmer.sql.ast.table.spi.BaseTableSelectionKind
import org.babyfish.jimmer.sql.ast.table.spi.BaseTableSelectionLayout
import org.babyfish.jimmer.sql.kt.KSubQueries
import org.babyfish.jimmer.sql.kt.KWildSubQueries
import org.babyfish.jimmer.sql.kt.ast.expression.KExpression
import org.babyfish.jimmer.sql.kt.ast.expression.KNonNullExpression
import org.babyfish.jimmer.sql.kt.ast.expression.KNullableExpression
import org.babyfish.jimmer.sql.kt.ast.expression.impl.toJavaPredicate
import org.babyfish.jimmer.sql.kt.ast.query.*
import org.babyfish.jimmer.sql.kt.ast.table.*
import org.babyfish.jimmer.sql.kt.ast.table.impl.KNonNullTableExImpl
import org.babyfish.jimmer.sql.kt.ast.table.impl.KTableImplementor
import org.babyfish.jimmer.sql.kt.impl.KSubQueriesImpl
import org.babyfish.jimmer.sql.kt.impl.KWildSubQueriesImpl

internal open class KMutableBaseQueryImpl<E : Any>(
    private val javaBaseQuery: MutableBaseQueryImpl
) : KMutableBaseQuery<E>, MutableStatementImplementor {

    override val table: KNonNullTable<E>
        get() = KNonNullTableExImpl(javaBaseQuery.getTable())

    override fun where(vararg predicates: KNonNullExpression<Boolean>?) {
        javaBaseQuery.where(*predicates.mapNotNull { it?.toJavaPredicate() }.toTypedArray())
    }

    override fun where(block: () -> KNonNullExpression<Boolean>?) {
        where(block())
    }

    override fun orderBy(vararg expressions: KExpression<*>?) {
        javaBaseQuery.orderBy(*expressions.mapNotNull { it as Expression<*>? }.toTypedArray())
    }

    override fun orderBy(vararg orders: Order?) {
        javaBaseQuery.orderBy(*orders.filterNotNull().toTypedArray())
    }

    override fun orderBy(orders: List<Order?>) {
        javaBaseQuery.orderBy(orders.filterNotNull())
    }

    override fun groupBy(vararg expressions: KExpression<*>) {
        javaBaseQuery.groupBy(*expressions.map { it as Expression<*> }.toTypedArray())
    }

    override fun having(vararg predicates: KNonNullExpression<Boolean>?) {
        javaBaseQuery.having(*predicates.mapNotNull { it?.toJavaPredicate() }.toTypedArray())
    }

    override fun hasVirtualPredicate(): Boolean =
        javaBaseQuery.hasVirtualPredicate()

    override fun resolveVirtualPredicate(ctx: AstContext) {
        javaBaseQuery.resolveVirtualPredicate(ctx)
    }

    override val subQueries: KSubQueries<KNonNullTable<E>> =
        KSubQueriesImpl(javaBaseQuery, table)

    override val wildSubQueries: KWildSubQueries<KNonNullTable<E>> =
        KWildSubQueriesImpl(javaBaseQuery, table)

    override val where: Where =
        Where(this)

    override fun <T : Any> select(table: KNonNullTable<T>): KConfigurableBaseQuery<KNonNullTable<T>> =
        AbstractKConfigurableBaseQueryImpl.ProjectedImpl(
            javaBaseQuery.select((table as KTableImplementor<*>).javaTable),
            BaseTableSelectionLayout.of(BaseTableSelectionKind.NON_NULL_TABLE)
        )

    override fun <T : Any> select(table: KNullableTable<T>): KConfigurableBaseQuery<KNullableTable<T>> =
        AbstractKConfigurableBaseQueryImpl.ProjectedImpl(
            javaBaseQuery.select((table as KTableImplementor<*>).javaTable),
            BaseTableSelectionLayout.of(BaseTableSelectionKind.NULLABLE_TABLE)
        )

    override val selections: KMutableBaseQuery.Selections
        get() = SelectionsImpl()

    override fun <
            T : KNonNullBaseTable<NT>,
            NT : KNullableBaseTable
            > select(projection: KBaseTableProjection<T, NT>): KConfigurableBaseQuery<T> =
        select(javaBaseQuery, projection)

    private inner class SelectionsImpl : KMutableBaseQuery.Selections {

        @Suppress("UNCHECKED_CAST")
        override fun <T : Any> add(table: KNonNullTable<T>): KConfigurableBaseQuery.Query1<KNonNullTable<T>, KNullableTable<T>> {
            val javaTable = (table as KTableImplementor<*>).javaTable
            return AbstractKConfigurableBaseQueryImpl.Query1Impl(
                javaBaseQuery.addSelect(javaTable) as ConfigurableBaseQuery<BaseTable>,
                BaseTableSelectionLayout.of(BaseTableSelectionKind.NON_NULL_TABLE)
            )
        }

        @Suppress("UNCHECKED_CAST")
        override fun <T : Any> add(table: KNullableTable<T>): KConfigurableBaseQuery.Query1<KNullableTable<T>, KNullableTable<T>> {
            val javaTable = (table as KTableImplementor<*>).javaTable
            return AbstractKConfigurableBaseQueryImpl.Query1Impl(
                javaBaseQuery.addSelect(javaTable) as ConfigurableBaseQuery<BaseTable>,
                BaseTableSelectionLayout.of(BaseTableSelectionKind.NULLABLE_TABLE)
            )
        }

        @Suppress("UNCHECKED_CAST")
        override fun <T : Any> add(expression: KNonNullExpression<T>): KConfigurableBaseQuery.Query1<KNonNullExpression<T>, KNullableExpression<T>> {
            return AbstractKConfigurableBaseQueryImpl.Query1Impl(
                javaBaseQuery.addSelect(expression as Expression<*>) as ConfigurableBaseQuery<BaseTable>,
                BaseTableSelectionLayout.of(BaseTableSelectionKind.NON_NULL_EXPRESSION)
            )
        }

        @Suppress("UNCHECKED_CAST")
        override fun <T : Any> add(expression: KNullableExpression<T>): KConfigurableBaseQuery.Query1<KNullableExpression<T>, KNullableExpression<T>> {
            return AbstractKConfigurableBaseQueryImpl.Query1Impl(
                javaBaseQuery.addSelect(expression as Expression<*>) as ConfigurableBaseQuery<BaseTable>,
                BaseTableSelectionLayout.of(BaseTableSelectionKind.NULLABLE_EXPRESSION)
            )
        }
    }

    internal class ForBaseTableImpl<B : KPropsLike>(
        javaBaseQuery: MutableBaseQueryImpl,
        table: B
    ) : BaseTableImpl<B>(javaBaseQuery, table)

    internal abstract class BaseTableImpl<B : KPropsLike>(
        private val javaBaseQuery: MutableBaseQueryImpl,
        override val table: B
    ) : KMutableBaseTableQuery<B>, MutableStatementImplementor {

        override fun where(vararg predicates: KNonNullExpression<Boolean>?) {
            javaBaseQuery.where(*predicates.mapNotNull { it?.toJavaPredicate() }.toTypedArray())
        }

        override fun where(block: () -> KNonNullExpression<Boolean>?) {
            where(block())
        }

        override fun orderBy(vararg expressions: KExpression<*>?) {
            javaBaseQuery.orderBy(*expressions.mapNotNull { it as Expression<*>? }.toTypedArray())
        }

        override fun orderBy(vararg orders: Order?) {
            javaBaseQuery.orderBy(*orders.filterNotNull().toTypedArray())
        }

        override fun orderBy(orders: List<Order?>) {
            javaBaseQuery.orderBy(orders.filterNotNull())
        }

        override fun groupBy(vararg expressions: KExpression<*>) {
            javaBaseQuery.groupBy(*expressions.map { it as Expression<*> }.toTypedArray())
        }

        override fun having(vararg predicates: KNonNullExpression<Boolean>?) {
            javaBaseQuery.having(*predicates.mapNotNull { it?.toJavaPredicate() }.toTypedArray())
        }

        override fun hasVirtualPredicate(): Boolean =
            javaBaseQuery.hasVirtualPredicate()

        override fun resolveVirtualPredicate(ctx: AstContext) {
            javaBaseQuery.resolveVirtualPredicate(ctx)
        }

        override val subQueries: KSubQueries<B> =
            KSubQueriesImpl(javaBaseQuery, table)

        override val wildSubQueries: KWildSubQueries<B> =
            KWildSubQueriesImpl(javaBaseQuery, table)

        override val where: Where =
            Where(this)

        override fun <T : Any> select(table: KNonNullTable<T>): KConfigurableBaseQuery<KNonNullTable<T>> =
            AbstractKConfigurableBaseQueryImpl.ProjectedImpl(
                javaBaseQuery.select((table as KTableImplementor<*>).javaTable),
                BaseTableSelectionLayout.of(BaseTableSelectionKind.NON_NULL_TABLE)
            )

        override fun <T : Any> select(table: KNullableTable<T>): KConfigurableBaseQuery<KNullableTable<T>> =
            AbstractKConfigurableBaseQueryImpl.ProjectedImpl(
                javaBaseQuery.select((table as KTableImplementor<*>).javaTable),
                BaseTableSelectionLayout.of(BaseTableSelectionKind.NULLABLE_TABLE)
            )

        override val selections: KMutableBaseQuery.Selections
            get() = SelectionsImpl()

        override fun <
                T : KNonNullBaseTable<NT>,
                NT : KNullableBaseTable
                > select(projection: KBaseTableProjection<T, NT>): KConfigurableBaseQuery<T> =
            select(javaBaseQuery, projection)

        private inner class SelectionsImpl : KMutableBaseQuery.Selections {

            @Suppress("UNCHECKED_CAST")
            override fun <T : Any> add(table: KNonNullTable<T>): KConfigurableBaseQuery.Query1<KNonNullTable<T>, KNullableTable<T>> {
                val javaTable = (table as KTableImplementor<*>).javaTable
                return AbstractKConfigurableBaseQueryImpl.Query1Impl(
                    javaBaseQuery.addSelect(javaTable) as ConfigurableBaseQuery<BaseTable>,
                    BaseTableSelectionLayout.of(BaseTableSelectionKind.NON_NULL_TABLE)
                )
            }

            @Suppress("UNCHECKED_CAST")
            override fun <T : Any> add(table: KNullableTable<T>): KConfigurableBaseQuery.Query1<KNullableTable<T>, KNullableTable<T>> {
                val javaTable = (table as KTableImplementor<*>).javaTable
                return AbstractKConfigurableBaseQueryImpl.Query1Impl(
                    javaBaseQuery.addSelect(javaTable) as ConfigurableBaseQuery<BaseTable>,
                    BaseTableSelectionLayout.of(BaseTableSelectionKind.NULLABLE_TABLE)
                )
            }

            @Suppress("UNCHECKED_CAST")
            override fun <T : Any> add(expression: KNonNullExpression<T>): KConfigurableBaseQuery.Query1<KNonNullExpression<T>, KNullableExpression<T>> {
                return AbstractKConfigurableBaseQueryImpl.Query1Impl(
                    javaBaseQuery.addSelect(expression as Expression<*>) as ConfigurableBaseQuery<BaseTable>,
                    BaseTableSelectionLayout.of(BaseTableSelectionKind.NON_NULL_EXPRESSION)
                )
            }

            @Suppress("UNCHECKED_CAST")
            override fun <T : Any> add(expression: KNullableExpression<T>): KConfigurableBaseQuery.Query1<KNullableExpression<T>, KNullableExpression<T>> {
                return AbstractKConfigurableBaseQueryImpl.Query1Impl(
                    javaBaseQuery.addSelect(expression as Expression<*>) as ConfigurableBaseQuery<BaseTable>,
                    BaseTableSelectionLayout.of(BaseTableSelectionKind.NULLABLE_EXPRESSION)
                )
            }
        }
    }
}

internal class KMutableStaticBaseQueryImpl(
    private val javaBaseQuery: MutableBaseQueryImpl
) : KMutableStaticBaseQuery {

    override fun <T : KNonNullBaseTable<NT>, NT : KNullableBaseTable> select(
        projection: KBaseTableProjection<T, NT>
    ): KConfigurableBaseQuery<T> = select(javaBaseQuery, projection)
}

private fun <
        T : KNonNullBaseTable<NT>,
        NT : KNullableBaseTable
        > select(
    query: MutableBaseQueryImpl,
    projection: KBaseTableProjection<T, NT>
): KConfigurableBaseQuery<T> =
    AbstractKConfigurableBaseQueryImpl.ProjectedImpl(
        query.select(
            projection.javaSelections(),
            projection.getBaseTableFactory()
        ),
        projection.getSelectionLayout()
    )

private fun KBaseTableProjection<*, *>.javaSelections(): List<Selection<*>> =
    getSelections().map {
        if (it is KTableImplementor<*>) {
            it.javaTable
        } else {
            it
        }
    }
