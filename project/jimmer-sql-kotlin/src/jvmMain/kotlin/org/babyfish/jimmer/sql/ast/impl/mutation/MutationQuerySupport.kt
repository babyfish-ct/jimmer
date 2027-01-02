package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder

import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.InheritanceType
import org.babyfish.jimmer.sql.ast.impl.AbstractMutableStatementImpl
import org.babyfish.jimmer.sql.ast.impl.Ast
import org.babyfish.jimmer.sql.ast.impl.AstContext
import org.babyfish.jimmer.sql.ast.impl.query.MutableRootQueryImpl
import org.babyfish.jimmer.sql.ast.impl.table.StatementContext
import org.babyfish.jimmer.sql.ast.impl.table.TableImplementor
import org.babyfish.jimmer.sql.ast.query.ConfigurableRootQuery
import org.babyfish.jimmer.sql.ast.table.TableEx
import org.babyfish.jimmer.sql.ast.table.spi.TableProxy
import org.babyfish.jimmer.sql.runtime.ExecutionPurpose
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import org.babyfish.jimmer.sql.runtime.SqlBuilder

object MutationQuerySupport {

    @JvmStatic
    fun requireMutationTarget(table: TableProxy<*>): TableProxy<*> {
        if (table.__baseTableOwner() != null) {
            throw IllegalArgumentException("A table selected by a base query cannot be used as a mutation target")
        }
        return table
    }

    @JvmStatic
    fun isCompatibleParent(
        a: AbstractMutableStatementImpl,
        b: AbstractMutableStatementImpl
    ): Boolean {
        if (a === b) {
            return true
        }
        val wrappedA = wrappedQuery(a)
        if (wrappedA === b) {
            return true
        }
        val wrappedB = wrappedQuery(b)
        return wrappedB === a
    }

    private fun wrappedQuery(statement: AbstractMutableStatementImpl): AbstractMutableStatementImpl? {
        if (statement is MutableDeleteImpl) {
            return statement.wrappedQuery()
        }
        if (statement is MutableUpdateImpl) {
            return statement.wrappedQuery()
        }
        return null
    }

    @JvmStatic
    fun createUpdateQuery(
        sqlClient: JSqlClientImplementor,
        immutableType: ImmutableType,
        discriminatorPredicatePolicy: ImplicitDiscriminatorPredicatePolicy
    ): MutableRootQueryImpl<TableEx<*>> {
        return MutationRootQueryImpl(
            StatementContext(ExecutionPurpose.UPDATE),
            sqlClient,
            immutableType,
            discriminatorPredicatePolicy
        )
    }

    @JvmStatic
    fun createUpdateQuery(
        sqlClient: JSqlClientImplementor,
        table: TableProxy<*>,
        discriminatorPredicatePolicy: ImplicitDiscriminatorPredicatePolicy
    ): MutableRootQueryImpl<TableEx<*>> {
        return MutationRootQueryImpl(
            StatementContext(ExecutionPurpose.UPDATE),
            sqlClient,
            table,
            discriminatorPredicatePolicy
        )
    }

    @JvmStatic
    fun renderIdInSubQuery(
        builder: SqlBuilder,
        query: MutableRootQueryImpl<TableEx<*>>,
        table: TableImplementor<*>,
        targetType: ImmutableType
    ) {
        renderIdInSubQuery(builder, query, table, targetType, emptyMap())
    }

    @JvmStatic
    fun renderIdInSubQuery(
        builder: SqlBuilder,
        query: MutableRootQueryImpl<TableEx<*>>,
        table: TableImplementor<*>,
        targetType: ImmutableType,
        joinedStageAliasMap: Map<ImmutableType, String>
    ) {
        MutationJoinRenderSupport.renderId(builder, table, targetType)
        builder.sql(" in ")
        val idQuery: ConfigurableRootQuery<TableEx<*>, Any> = query
            .select<Any>(table.get<Any>(table.immutableType.idProp))
            .distinct()
        builder.enter(AbstractSqlBuilder.ScopeType.SUB_QUERY)
        val joinedTypeContextPushed = pushJoinedTypeContext(builder, table, joinedStageAliasMap)
        try {
            (idQuery as Ast).renderTo(builder)
        } finally {
            if (joinedTypeContextPushed) {
                popJoinedTypeContext(builder)
            }
            builder.leave()
        }
    }

    private fun pushJoinedTypeContext(
        builder: SqlBuilder,
        table: TableImplementor<*>,
        joinedStageAliasMap: Map<ImmutableType, String>
    ): Boolean {
        val inheritanceInfo = table.immutableType.inheritanceInfo
        if (inheritanceInfo == null ||
            inheritanceInfo.strategy != InheritanceType.JOINED ||
            joinedStageAliasMap.isEmpty()
        ) {
            return false
        }
        val astContext = builder.astContext
        astContext.pushJoinedTypeBranchUpdate(
            table,
            inheritanceInfo.rootType,
            MutationRender.alias(builder, table),
            joinedStageAliasMap
        )
        astContext.pushJoinedTypeBranchTable(table)
        return true
    }

    private fun popJoinedTypeContext(builder: SqlBuilder) {
        val astContext = builder.astContext
        astContext.popJoinedTypeBranchTable()
        astContext.popJoinedTypeBranchUpdate()
    }

    interface ImplicitDiscriminatorPredicatePolicy {

        fun shouldApply(table: TableImplementor<*>): Boolean
    }

    private class MutationRootQueryImpl : MutableRootQueryImpl<TableEx<*>> {

        private val discriminatorPredicatePolicy: ImplicitDiscriminatorPredicatePolicy

        constructor(
            ctx: StatementContext,
            sqlClient: JSqlClientImplementor,
            immutableType: ImmutableType,
            discriminatorPredicatePolicy: ImplicitDiscriminatorPredicatePolicy
        ) : super(ctx, sqlClient, immutableType) {
            this.discriminatorPredicatePolicy = discriminatorPredicatePolicy
        }

        constructor(
            ctx: StatementContext,
            sqlClient: JSqlClientImplementor,
            table: TableProxy<*>,
            discriminatorPredicatePolicy: ImplicitDiscriminatorPredicatePolicy
        ) : super(ctx, sqlClient, table) {
            this.discriminatorPredicatePolicy = discriminatorPredicatePolicy
        }

        override fun shouldApplyImplicitDiscriminatorPredicate(table: TableImplementor<*>): Boolean {
            return discriminatorPredicatePolicy.shouldApply(table)
        }
    }
}
