package org.babyfish.jimmer.sql.ast.impl.query

import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.ImmutableProps
import org.babyfish.jimmer.sql.association.meta.AssociationType
import org.babyfish.jimmer.sql.ast.impl.AbstractMutableStatementImpl
import org.babyfish.jimmer.sql.ast.query.ConfigurableRootQuery
import org.babyfish.jimmer.sql.ast.query.ConfigurableSubQuery
import org.babyfish.jimmer.sql.ast.query.Filterable
import org.babyfish.jimmer.sql.ast.query.MutableRootQuery
import org.babyfish.jimmer.sql.ast.query.MutableSubQuery
import org.babyfish.jimmer.sql.ast.table.AssociationTable
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.ast.table.TableEx
import org.babyfish.jimmer.sql.runtime.ExecutionPurpose
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import java.util.function.BiConsumer
import java.util.function.BiFunction
import java.util.function.Function

object Queries {

    @JvmStatic
    fun <T : Table<*>, R> createQuery(
        sqlClient: JSqlClientImplementor,
        tableType: Class<T>,
        block: BiFunction<MutableRootQuery<T>, T, ConfigurableRootQuery<T, R>>
    ): ConfigurableRootQuery<T, R> {
        if (TableEx::class.java.isAssignableFrom(tableType)) {
            throw IllegalArgumentException("Top-level query does not support TableEx")
        }
        val immutableType = ImmutableType.get(tableType)
        val query = MutableRootQueryImpl<T>(
            sqlClient,
            immutableType,
            ExecutionPurpose.QUERY,
            FilterLevel.DEFAULT
        )
        return block.apply(query, query.getTable<T>())
    }

    @JvmStatic
    fun <R> createQuery(
        sqlClient: JSqlClientImplementor,
        immutableType: ImmutableType,
        block: BiFunction<MutableRootQuery<Table<*>>, Table<*>, ConfigurableRootQuery<Table<*>, R>>
    ): ConfigurableRootQuery<Table<*>, R> {
        return createQuery(sqlClient, immutableType, ExecutionPurpose.QUERY, FilterLevel.DEFAULT, block)
    }

    @JvmStatic
    fun <R> createQuery(
        sqlClient: JSqlClientImplementor,
        immutableType: ImmutableType,
        purpose: ExecutionPurpose,
        filterLevel: FilterLevel,
        block: BiFunction<MutableRootQuery<Table<*>>, Table<*>, ConfigurableRootQuery<Table<*>, R>>
    ): ConfigurableRootQuery<Table<*>, R> {
        return createQuery(sqlClient, immutableType, purpose, filterLevel, false, block)
    }

    @JvmStatic
    fun <R> createQuery(
        sqlClient: JSqlClientImplementor,
        immutableType: ImmutableType,
        purpose: ExecutionPurpose,
        filterLevel: FilterLevel,
        rootUserFiltersIgnored: Boolean,
        block: BiFunction<MutableRootQuery<Table<*>>, Table<*>, ConfigurableRootQuery<Table<*>, R>>
    ): ConfigurableRootQuery<Table<*>, R> {
        val query = MutableRootQueryImpl<Table<*>>(
            sqlClient,
            immutableType,
            purpose,
            filterLevel,
            rootUserFiltersIgnored
        )
        return block.apply(query, query.getTable<Table<*>>())
    }

    @JvmStatic
    fun <SE : Any, ST : Table<SE>, TE : Any, TT : Table<TE>, R> createAssociationQuery(
        sqlClient: JSqlClientImplementor,
        sourceTableType: Class<ST>,
        targetTableGetter: Function<ST, TT>,
        block: BiFunction<
            MutableRootQuery<AssociationTable<SE, ST, TE, TT>>,
            AssociationTable<SE, ST, TE, TT>,
            ConfigurableRootQuery<AssociationTable<SE, ST, TE, TT>, R>
            >
    ): ConfigurableRootQuery<AssociationTable<SE, ST, TE, TT>, R> {
        val associationType = AssociationType.of(
            ImmutableProps.join(sourceTableType) { targetTableGetter.apply(it) }
        )
        val query = MutableRootQueryImpl<AssociationTable<SE, ST, TE, TT>>(
            sqlClient,
            associationType,
            ExecutionPurpose.QUERY,
            FilterLevel.DEFAULT
        )
        return block.apply(query, query.getTable<AssociationTable<SE, ST, TE, TT>>())
    }

    @JvmStatic
    fun <R> createAssociationQuery(
        sqlClient: JSqlClientImplementor,
        associationType: AssociationType,
        purpose: ExecutionPurpose,
        block: BiFunction<
            MutableRootQuery<AssociationTable<*, *, *, *>>,
            AssociationTable<*, *, *, *>,
            ConfigurableRootQuery<AssociationTable<*, *, *, *>, R>
            >
    ): ConfigurableRootQuery<AssociationTable<*, *, *, *>, R> {
        val query = MutableRootQueryImpl<AssociationTable<*, *, *, *>>(
            sqlClient,
            associationType,
            purpose,
            FilterLevel.DEFAULT
        )
        return block.apply(query, query.getTable<AssociationTable<*, *, *, *>>())
    }

    @JvmStatic
    fun <T : Table<*>, R> createSubQuery(
        parent: Filterable,
        tableType: Class<T>,
        block: BiFunction<MutableSubQuery, T, ConfigurableSubQuery<R>>
    ): ConfigurableSubQuery<R> {
        val immutableType = ImmutableType.get(tableType)
        val query = MutableSubQueryImpl(
            parent as AbstractMutableStatementImpl,
            immutableType
        )
        return block.apply(query, query.getTable<T>())
    }

    @JvmStatic
    fun <T : Table<*>> createWildSubQuery(
        parent: Filterable,
        tableType: Class<T>,
        block: BiConsumer<MutableSubQuery, T>
    ): MutableSubQuery {
        val immutableType = ImmutableType.get(tableType)
        val query = MutableSubQueryImpl(
            parent as AbstractMutableStatementImpl,
            immutableType
        )
        block.accept(query, query.getTable<T>())
        return query
    }

    @JvmStatic
    fun <SE : Any, ST : TableEx<SE>, TE : Any, TT : TableEx<TE>, R> createAssociationSubQuery(
        parent: Filterable,
        sourceTableType: Class<ST>,
        targetTableGetter: Function<ST, TT>,
        block: BiFunction<
            MutableSubQuery,
            AssociationTable<SE, ST, TE, TT>,
            ConfigurableSubQuery<R>
            >
    ): ConfigurableSubQuery<R> {
        val associationType = AssociationType.of(
            ImmutableProps.join(sourceTableType) { targetTableGetter.apply(it) }
        )
        val subQuery = MutableSubQueryImpl(
            parent as AbstractMutableStatementImpl,
            associationType
        )
        return block.apply(subQuery, subQuery.getTable<AssociationTable<SE, ST, TE, TT>>())
    }

    @JvmStatic
    fun <SE : Any, ST : TableEx<SE>, TE : Any, TT : TableEx<TE>, R> createAssociationWildSubQuery(
        parent: Filterable,
        sourceTableType: Class<ST>,
        targetTableGetter: Function<ST, TT>,
        block: BiConsumer<
            MutableSubQuery,
            AssociationTable<SE, ST, TE, TT>
            >
    ): MutableSubQuery {
        val associationType = AssociationType.of(
            ImmutableProps.join(sourceTableType) { targetTableGetter.apply(it) }
        )
        val subQuery = MutableSubQueryImpl(
            parent as AbstractMutableStatementImpl,
            associationType
        )
        block.accept(subQuery, subQuery.getTable<AssociationTable<SE, ST, TE, TT>>())
        return subQuery
    }
}
