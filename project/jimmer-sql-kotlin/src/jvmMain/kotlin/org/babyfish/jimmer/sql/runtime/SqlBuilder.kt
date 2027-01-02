package org.babyfish.jimmer.sql.runtime

import org.babyfish.jimmer.lang.Ref
import org.babyfish.jimmer.meta.EmbeddedLevel
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.sql.JoinType
import org.babyfish.jimmer.sql.ScalarProviderUtils
import org.babyfish.jimmer.sql.ast.impl.AstContext
import org.babyfish.jimmer.sql.ast.impl.TupleImplementor
import org.babyfish.jimmer.sql.ast.impl.query.QueryAnalysis
import org.babyfish.jimmer.sql.ast.impl.query.QueryRenderContext
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import org.babyfish.jimmer.sql.ast.impl.table.RealTable
import org.babyfish.jimmer.sql.ast.tuple.Tuple2
import org.babyfish.jimmer.sql.ast.tuple.Tuple3
import org.babyfish.jimmer.sql.ast.tuple.Tuple4
import org.babyfish.jimmer.sql.ast.tuple.Tuple5
import org.babyfish.jimmer.sql.ast.tuple.Tuple6
import org.babyfish.jimmer.sql.ast.tuple.Tuple7
import org.babyfish.jimmer.sql.ast.tuple.Tuple8
import org.babyfish.jimmer.sql.ast.tuple.Tuple9
import org.babyfish.jimmer.sql.exception.ExecutionException
import java.util.ArrayList
import java.util.Collections
import java.util.Locale
import java.util.Objects
import java.util.function.Function
import java.util.function.Supplier

open class SqlBuilder private constructor(
    private val ctx: AstContext,
    private val temporary: Boolean,
    private val scopeMgr: AbstractSqlBuilder.ScopeManager,
    private val rollbackTo: Ref<AbstractSqlBuilder.Scope>?,
    private val parent: SqlBuilder?,
    private val nonNullVariableOnly: Boolean,
    private val sqlFormatter: SqlFormatter,
    initialQueryRenderContext: QueryRenderContext?,
    private val variablePositions: MutableList<Int>?,
) : AbstractSqlBuilder<SqlBuilder>() {

    private var queryRenderContextValue: QueryRenderContext? = initialQueryRenderContext

    private val variables: MutableList<Any?> = ArrayList()

    private var childBuilderCount: Int = 0

    private var terminated: Boolean = false

    private var aborted: Boolean = false

    constructor(ctx: AstContext) : this(ctx, false)

    private constructor(ctx: AstContext, temporary: Boolean) : this(
        ctx,
        temporary,
        AbstractSqlBuilder.ScopeManager(),
        null,
        null,
        false,
        ctx.sqlClient.sqlFormatter,
        null,
        if (ctx.sqlClient.sqlFormatter.isPretty) ArrayList() else null
    )

    private constructor(parent: SqlBuilder, isAbortingSupported: Boolean, nonNullVariableOnly: Boolean) : this(
        validateChild(parent.ctx, isAbortingSupported, nonNullVariableOnly),
        false,
        parent.scopeMgr,
        if (isAbortingSupported) Ref.of(parent.scopeMgr.cloneScope()) else null,
        parent,
        nonNullVariableOnly,
        parent.ctx.sqlClient.sqlFormatter,
        parent.queryRenderContextValue,
        if (parent.ctx.sqlClient.sqlFormatter.isPretty) ArrayList() else null
    ) {
        var p: SqlBuilder? = parent
        while (p != null) {
            p.childBuilderCount++
            p = p.parent
        }
    }

    override fun sqlClient(): JSqlClientImplementor = ctx.sqlClient

    protected final override fun formatter(): SqlFormatter = sqlFormatter

    protected final override fun scopeManager(): AbstractSqlBuilder.ScopeManager = scopeMgr

    override val astContext: AstContext
        get() = ctx

    override val queryRenderContext: QueryRenderContext?
        get() = queryRenderContextValue

    open fun setQueryAnalysis(queryAnalysis: QueryAnalysis) {
        this.queryRenderContextValue = QueryRenderContext.forRender(ctx, queryAnalysis)
    }

    open fun usingQueryAnalysisIfAbsent(
        queryAnalysisSupplier: Supplier<QueryAnalysis>,
        block: Runnable,
    ) {
        if (queryRenderContextValue != null) {
            block.run()
            return
        }
        queryRenderContextValue = QueryRenderContext.forRender(ctx, queryAnalysisSupplier.get())
        try {
            block.run()
        } finally {
            queryRenderContextValue = null
        }
    }

    open fun alias(table: RealTable): String {
        val aliasScope = ctx.tableAliasScope!!
        var alias = aliasScope.getAliasIfBound(table)
        if (alias == null) {
            aliasScope.ensureAlias(table)
            alias = aliasScope.getAlias(table)
        }
        return alias
    }

    open fun sqlAlias(table: RealTable): SqlBuilder = sql(alias(table))

    open fun middleTableAlias(table: RealTable): String? {
        val aliasScope = ctx.tableAliasScope!!
        var alias = aliasScope.getMiddleTableAliasIfBound(table)
        if (alias == null) {
            aliasScope.ensureAlias(table)
            alias = aliasScope.getMiddleTableAlias(table)
        }
        return alias
    }

    open fun sqlMiddleTableAlias(table: RealTable): SqlBuilder {
        val alias = middleTableAlias(table)
            ?: throw IllegalStateException(
                "Middle-table alias is not available for \"$table\""
            )
        return sql(alias)
    }

    open fun from(): SqlBuilder {
        preAppend()
        space('?')
        preAppend()
        builder.append("from ")
        return this
    }

    open fun join(joinType: JoinType): SqlBuilder {
        preAppend()
        space('?')
        preAppend()
        builder.append(joinType.name.lowercase(Locale.getDefault())).append(" join ")
        return this
    }

    open fun on(): SqlBuilder {
        space('?')
        preAppend()
        if (sqlFormatter.isPretty) {
            builder.append(sqlFormatter.indent)
        }
        builder.append("on ")
        return this
    }

    override fun rawVariable(value: Any?): SqlBuilder {
        if (value == null) {
            throw IllegalArgumentException("\"value\" cannot be null")
        }
        preAppend()
        builder.append(
            sqlClient().dialect.jdbcParameter(
                if (value is DbLiteral) {
                    value.type
                } else {
                    value.javaClass
                }
            )
        )
        addVariable(value)
        variablePositions?.add(builder.length)
        return this
    }

    open fun <T> variable(type: Class<T>, value: T?): SqlBuilder =
        if (value != null) variable(value) else nullVariable(type)

    open fun variable(value: Any?): SqlBuilder {
        validate()
        if (value is TupleImplementor) {
            when (value) {
                is Tuple2<*, *> -> tupleVariable(arrayOf(value._1, value._2))
                is Tuple3<*, *, *> -> tupleVariable(arrayOf(value._1, value._2, value._3))
                is Tuple4<*, *, *, *> -> tupleVariable(arrayOf(value._1, value._2, value._3, value._4))
                is Tuple5<*, *, *, *, *> -> tupleVariable(
                    arrayOf(value._1, value._2, value._3, value._4, value._5)
                )
                is Tuple6<*, *, *, *, *, *> -> tupleVariable(
                    arrayOf(value._1, value._2, value._3, value._4, value._5, value._6)
                )
                is Tuple7<*, *, *, *, *, *, *> -> tupleVariable(
                    arrayOf(value._1, value._2, value._3, value._4, value._5, value._6, value._7)
                )
                is Tuple8<*, *, *, *, *, *, *, *> -> tupleVariable(
                    arrayOf(value._1, value._2, value._3, value._4, value._5, value._6, value._7, value._8)
                )
                is Tuple9<*, *, *, *, *, *, *, *, *> -> tupleVariable(
                    arrayOf(
                        value._1, value._2, value._3, value._4, value._5,
                        value._6, value._7, value._8, value._9
                    )
                )
            }
        } else {
            nonTupleVariable(value)
        }
        return this
    }

    private fun tupleVariable(values: Array<Any?>) {
        enter(AbstractSqlBuilder.ScopeType.TUPLE)
        for (i in values.indices) {
            if (i > 0) {
                separator()
            }
            nonTupleVariable(Objects.requireNonNull(values[i], "tuple.get_${i + 1} cannot be null"))
        }
        leave()
    }

    @Suppress("UNCHECKED_CAST")
    private fun nonTupleVariable(valueArg: Any?): SqlBuilder {
        var value = valueArg
        if (value is DbLiteral) {
            preAppend()
            value.render(builder, astContext.sqlClient)
            addVariable(value)
            variablePositions?.add(builder.length)
            return this
        }
        val current = value!!
        val scalarProvider = ctx.sqlClient.getScalarProvider<Any, Any>(current.javaClass)
        if (scalarProvider != null) {
            try {
                value = ScalarProviderUtils.toSql(current, scalarProvider, astContext.sqlClient.dialect)
            } catch (ex: Exception) {
                throw ExecutionException(
                    "Cannot convert the jvm type \"" +
                        current +
                        "\" to the sql type \"" +
                        ScalarProviderUtils.getSqlType(scalarProvider, sqlClient().dialect) +
                        "\"",
                    ex
                )
            }
        }
        if (value is ImmutableSpi) {
            val spi = value
            val type = spi.__type()
            if (type.isEntity) {
                nonTupleVariable(spi.__get(type.idProp.id))
            } else if (type.isEmbeddable) {
                embeddedVariable(spi)
            } else {
                throw IllegalArgumentException("Immutable variable must be entity or embeddable")
            }
        } else {
            val arrayConverter = AbstractSqlBuilder.ARRAY_CONVERTER_MAP[value!!.javaClass]
            if (arrayConverter != null) {
                value = (arrayConverter as AbstractSqlBuilder.Converter<Any?, Any?>).convert(value)
            }
            preAppend()
            builder.append(
                sqlClient().dialect.jdbcParameter(
                    if (value is DbLiteral) {
                        (value as DbLiteral).type
                    } else {
                        value!!.javaClass
                    }
                )
            )
            addVariable(value)
            variablePositions?.add(builder.length)
        }
        return this
    }

    private fun embeddedVariable(spi: ImmutableSpi) {
        enter(AbstractSqlBuilder.ScopeType.TUPLE)
        embeddedVariableImpl(spi, null)
        leave()
    }

    private fun embeddedVariableImpl(spi: ImmutableSpi, parentPath: EmbeddedPath?) {
        for (prop in spi.__type().props.values) {
            if (prop.isFormula) {
                continue
            }
            val path = EmbeddedPath(parentPath, prop)
            if (!spi.__isLoaded(prop.id)) {
                throw IllegalArgumentException(
                    "Embedded object must loaded, the property path \"" +
                        path +
                        "\" is unloaded"
                )
            }
            val value = spi.__get(prop.id)
            if (value == null) {
                separator()
                nullVariable(prop)
            } else if (value is ImmutableSpi) {
                embeddedVariableImpl(value, path)
            } else {
                separator()
                nonTupleVariable(value)
            }
        }
    }

    open fun nullVariable(prop: ImmutableProp): SqlBuilder {
        val targetType = prop.targetType
        if (targetType == null) {
            return nullVariable(prop.elementClass)
        }
        if (targetType.isEmbeddable) {
            return nullEmbeddedVariable(targetType)
        }
        return nullVariable(targetType.idProp.elementClass)
    }

    open fun nullVariable(type: Class<*>): SqlBuilder {
        val immutableType = ImmutableType.tryGet(type)
        if (immutableType != null) {
            nullImmutableVariable(immutableType)
        } else {
            nullSingeVariable(type)
        }
        return this
    }

    private fun nullImmutableVariable(type: ImmutableType): SqlBuilder {
        if (type.isEntity) {
            val idProp = type.idProp
            if (idProp.isEmbedded(EmbeddedLevel.SCALAR)) {
                nullEmbeddedVariable(idProp.targetType!!)
            } else {
                nullSingeVariable(idProp.elementClass)
            }
        } else if (type.isEmbeddable) {
            nullEmbeddedVariable(type)
        } else {
            throw IllegalArgumentException("Immutable variable must be entity or embeddable")
        }
        return this
    }

    private fun nullEmbeddedVariable(type: ImmutableType): SqlBuilder {
        validate()
        enter(AbstractSqlBuilder.ScopeType.TUPLE)
        nullEmbeddedVariableImpl(type)
        leave()
        return this
    }

    private fun nullEmbeddedVariableImpl(type: ImmutableType) {
        for (prop in type.props.values) {
            if (prop.isFormula) {
                continue
            }
            val targetType = prop.targetType
            if (targetType != null) {
                nullEmbeddedVariableImpl(targetType)
            } else {
                separator()
                nullSingeVariable(prop.elementClass)
            }
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun nullSingeVariable(type: Class<*>) {
        validate()
        val scalarProvider = ctx.sqlClient.getScalarProvider<Any, Any>(type as Class<Any>)
        val finalValue: DbLiteral.DbNull
        if (scalarProvider != null) {
            finalValue = DbLiteral.DbNull(
                ScalarProviderUtils.getSqlType(scalarProvider, ctx.sqlClient.dialect)
            )
        } else {
            finalValue = DbLiteral.DbNull(type)
        }
        preAppend()
        builder.append(
            sqlClient().dialect.jdbcParameter(
                finalValue.type
            )
        )
        addVariable(finalValue)
        variablePositions?.add(builder.length)
    }

    open fun createChildBuilder(): SqlBuilder = SqlBuilder(this, false, false)

    open fun createChildBuilder(isAbortingSupported: Boolean, nonNullVariableOnly: Boolean): SqlBuilder =
        SqlBuilder(this, isAbortingSupported, nonNullVariableOnly)

    open fun createTempBuilder(): SqlBuilder {
        val builder = SqlBuilder(ctx, true)
        builder.queryRenderContextValue = queryRenderContextValue
        return builder
    }

    open fun abort(): SqlBuilder {
        if (rollbackTo == null) {
            throw IllegalStateException("The current sql builder is not allowed to be aborted")
        }
        aborted = true
        return this
    }

    open fun appendTempBuilder(tempBuilder: SqlBuilder): SqlBuilder {
        if (!tempBuilder.temporary) {
            throw IllegalArgumentException("tempBuilder is not temporary sql builder")
        }
        if (tempBuilder === this) {
            throw IllegalArgumentException("tempBuilder cannot be current sql builder")
        }
        val tuple = tempBuilder.build()
        val len = builder.length
        sql(tuple._1)
        variables.addAll(tuple._2)
        val positions = variablePositions
        if (positions != null) {
            for (position in tuple._3!!) {
                positions.add(len + position)
            }
        }
        return this
    }

    open fun build(): Tuple3<String, List<Any?>, List<Int>?> = build(null)

    @Suppress("UNCHECKED_CAST")
    open fun build(
        transformer: Function<
            Tuple3<String, List<Any?>, List<Int>?>,
            Tuple3<String, List<Any?>, List<Int>?>
            >?,
    ): Tuple3<String, List<Any?>, List<Int>?> {
        if (parent == null && scopeMgr.current != null) {
            throw IllegalStateException("Internal bug: Did not leave all scopes")
        }
        validate()
        if (aborted) {
            scopeMgr.current = rollbackTo?.value
            collapseChildBuilders()
            terminated = true
            return Tuple3(
                "",
                Collections.emptyList<Any?>(),
                Collections.emptyList<Int>()
            )
        }
        var result = Tuple3<String, List<Any?>, List<Int>?>(
            builder.toString(),
            variables,
            variablePositions
        )
        if (transformer != null) {
            result = transformer.apply(result)
        }
        val p = parent
        if (p != null) {
            preAppend()
            val parentPositions = p.variablePositions
            if (parentPositions != null) {
                val base = p.builder.length
                for (position in result._3!!) {
                    parentPositions.add(base + position)
                }
            }
            p.builder.append(result._1)
            p.variables.addAll(result._2)
            var q: SqlBuilder? = p
            while (q != null) {
                --q.childBuilderCount
                q = q.parent
            }
        }
        terminated = true
        return result
    }

    private fun collapseChildBuilders() {
        var p = parent
        while (p != null) {
            --p.childBuilderCount
            p = p.parent
        }
    }

    private fun validate() {
        if (childBuilderCount != 0) {
            throw IllegalStateException(
                "Internal bug: Cannot change sqlbuilder because there are some child builders"
            )
        }
        if (terminated) {
            throw IllegalStateException(
                "Internal bug: Current build has been terminated"
            )
        }
    }

    private fun addVariable(value: Any?) {
        if (nonNullVariableOnly && value is DbLiteral.DbNull) {
            throw NullVariableException()
        }
        variables.add(value)
    }

    private class EmbeddedPath(
        private val parent: EmbeddedPath?,
        private val prop: ImmutableProp,
    ) {

        override fun toString(): String =
            if (parent == null) {
                prop.name
            } else {
                "$parent.${prop.name}"
            }
    }

    class NullVariableException : RuntimeException()

    companion object {

        private fun validateChild(
            ctx: AstContext,
            isAbortingSupported: Boolean,
            nonNullVariableOnly: Boolean,
        ): AstContext {
            if (nonNullVariableOnly && !isAbortingSupported) {
                throw IllegalArgumentException(
                    "`isAbortingSupported` must be true when `nonNullVariableOnly` is true"
                )
            }
            return ctx
        }
    }
}
