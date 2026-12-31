package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder

import org.babyfish.jimmer.impl.util.CollectionUtils
import org.babyfish.jimmer.meta.PropId
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.sql.ast.tuple.Tuple2
import org.babyfish.jimmer.sql.meta.ColumnDefinition
import org.babyfish.jimmer.sql.runtime.SqlBuilder

object NativePredicates {

    @JvmStatic
    fun renderPredicates(
        negative: Boolean,
        definition: ColumnDefinition,
        values: Collection<*>,
        builder: SqlBuilder
    ) {
        renderPredicates(negative, null, definition, values, builder)
    }

    @JvmStatic
    fun renderPredicates(
        negative: Boolean,
        alias: String?,
        definition: ColumnDefinition,
        values: Collection<*>,
        builder: SqlBuilder
    ) {
        val match = if (negative) " <> " else " = "
        val oneValue = values.size == 1
        if (definition.size() == 1) {
            builder.definition(alias, definition)
            if (values.size == 1) {
                builder.sql(match).variable(CollectionUtils.first(values))
            } else {
                builder.sql(if (negative) " not in " else " in ").enter(AbstractSqlBuilder.ScopeType.LIST)
                for (value in values) {
                    builder.separator()
                    builder.variable(value)
                }
                builder.leave()
            }
        } else if (builder.astContext.sqlClient.dialect.isTupleSupported()) {
            builder
                .enter(AbstractSqlBuilder.ScopeType.TUPLE)
                .definition(alias, definition)
                .leave()
            if (oneValue) {
                val value = CollectionUtils.first(values)
                builder
                    .sql(match)
                    .enter(AbstractSqlBuilder.ScopeType.TUPLE)
                    .variable(value)
                    .leave()
            } else {
                builder.sql(if (negative) " not in " else " in ").enter(AbstractSqlBuilder.ScopeType.LIST)
                for (value in values) {
                    builder
                        .separator()
                        .enter(AbstractSqlBuilder.ScopeType.TUPLE)
                        .variable(value)
                        .leave()
                }
                builder.leave()
            }
        } else {
            val size = definition.size()
            if (!oneValue) {
                if (!negative) {
                    builder.sql("(").space('\n')
                }
                builder.enter(if (negative) AbstractSqlBuilder.ScopeType.AND else AbstractSqlBuilder.ScopeType.OR)
            }
            for (value in values) {
                builder.separator()
                if (!oneValue) {
                    builder.sql("(").space('\n')
                }
                builder.enter(if (negative) AbstractSqlBuilder.ScopeType.OR else AbstractSqlBuilder.ScopeType.AND)
                val spi = value as? ImmutableSpi
                for (i in 0 until size) {
                    builder.separator()
                    if (alias != null) {
                        builder.sql(alias).sql(".")
                    }
                    builder
                        .sql(definition.name(i))
                        .sql(match)
                        .variable(if (spi != null) spi.__get(PropId.byIndex(i)) else value)
                }
                builder.leave()
                if (!oneValue) {
                    builder.space('\n').sql(")")
                }
            }
            if (!oneValue) {
                builder.leave()
                if (!negative) {
                    builder.space('\n').sql(")")
                }
            }
        }
    }

    @JvmStatic
    fun renderTuplePredicates(
        negative: Boolean,
        definition1: ColumnDefinition,
        definition2: ColumnDefinition,
        tuples: Collection<Tuple2<*, *>>,
        builder: SqlBuilder
    ) {
        val match = if (negative) " <> " else " = "
        val oneValue = tuples.size == 1
        if (builder.astContext.sqlClient.dialect.isTupleSupported()) {
            builder
                .enter(AbstractSqlBuilder.ScopeType.TUPLE)
                .definition(definition1)
                .separator()
                .definition(definition2)
                .leave()
            if (oneValue) {
                val tuple = CollectionUtils.first(tuples)
                builder
                    .sql(match)
                    .enter(AbstractSqlBuilder.ScopeType.TUPLE)
                    .variable(tuple._1)
                    .separator()
                    .variable(tuple._2)
                    .leave()
            } else {
                builder.sql(if (negative) " not in " else " in ").enter(AbstractSqlBuilder.ScopeType.LIST)
                for (tuple in tuples) {
                    builder.separator()
                    builder
                        .enter(AbstractSqlBuilder.ScopeType.TUPLE)
                        .variable(tuple._1)
                        .separator()
                        .variable(tuple._2)
                        .leave()
                }
                builder.leave()
            }
        } else {
            val size1 = definition1.size()
            val size2 = definition2.size()
            if (!oneValue) {
                if (!negative) {
                    builder.sql("(").space('\n')
                }
                builder.enter(if (negative) AbstractSqlBuilder.ScopeType.AND else AbstractSqlBuilder.ScopeType.OR)
            }
            for (tuple in tuples) {
                builder.separator()
                if (!oneValue) {
                    builder.sql("(").space('\n')
                }
                builder.enter(if (negative) AbstractSqlBuilder.ScopeType.OR else AbstractSqlBuilder.ScopeType.AND)
                var value: Any? = tuple[0]
                var spi = value as? ImmutableSpi
                for (i in 0 until size1) {
                    builder
                        .separator()
                        .sql(definition1.name(i))
                        .sql(match)
                        .variable(if (spi != null) spi.__get(PropId.byIndex(i)) else value)
                }
                value = tuple[1]
                spi = value as? ImmutableSpi
                for (i in 0 until size2) {
                    builder
                        .separator()
                        .sql(definition2.name(i))
                        .sql(match)
                        .variable(if (spi != null) spi.__get(PropId.byIndex(i)) else value)
                }
                builder.leave()
                if (!oneValue) {
                    builder.space('\n').sql(")")
                }
            }
            if (!oneValue) {
                builder.leave()
                if (!negative) {
                    builder.space('\n').sql(")")
                }
            }
        }
    }
}
