package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.runtime.DraftSpi
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import org.babyfish.jimmer.sql.ast.impl.value.PropertyGetter
import org.babyfish.jimmer.sql.dialect.Dialect
import org.babyfish.jimmer.sql.runtime.SqlBuilder

class SaveReturningUpdateContext(
    private val returning: SaveReturning,
    private val builder: SqlBuilder,
    private val entities: EntityCollection<DraftSpi>
) : Dialect.UpdateByValuesContext {

    override fun sql(sql: String): Dialect.UpdateByValuesContext {
        builder.sql(sql)
        return this
    }

    override fun enter(type: AbstractSqlBuilder.ScopeType): Dialect.UpdateByValuesContext {
        builder.enter(type)
        return this
    }

    override fun separator(): Dialect.UpdateByValuesContext {
        builder.separator()
        return this
    }

    override fun leave(): Dialect.UpdateByValuesContext {
        builder.leave()
        return this
    }

    override fun appendTableName(): Dialect.UpdateByValuesContext {
        builder.sql(
            returning.shape.type.getTableName(
                returning.ctx.options.sqlClient.metadataStrategy
            )
        )
        return this
    }

    override fun appendSource(): Dialect.UpdateByValuesContext {
        builder
            .sql("(values")
        SaveReturningSql.appendSourceTuples(
            returning,
            builder,
            entities,
            SaveReturningSql.sourceCastTypes(returning, builder.sqlClient().dialect)
        )
        builder
            .sql(")")
        return this
    }

    override fun appendSourceColumns(): Dialect.UpdateByValuesContext {
        SaveReturningSql.appendSourceColumns(returning, builder)
        return this
    }

    override fun appendAssignments(
        targetPrefix: String,
        sourcePrefix: String
    ): Dialect.UpdateByValuesContext {
        val update = returning.update!!
        val discriminatorGetter = update.discriminatorGetter
        if (discriminatorGetter != null) {
            builder.separator()
                .sql(discriminatorGetter)
                .sql(" = ")
                .sql(sourcePrefix)
                .sql(discriminatorGetter)
        }
        for (getter in update.nullGetters) {
            builder.separator()
                .sql(getter)
                .sql(" = null")
        }
        for (assignment in update.assignments) {
            val getter = assignment.target
            builder.separator()
                .sql(getter)
                .sql(" = ")
            Operator.renderAssignmentValue(
                builder,
                assignment,
                targetPrefix,
                "",
                sourcePrefix,
                ""
            )
        }
        val versionGetter = returning.versionGetter
        if (versionGetter != null) {
            builder.separator()
                .sql(versionGetter)
                .sql(" = ")
                .sql(targetPrefix)
                .sql(versionGetter)
                .sql(" + 1")
        }
        return this
    }

    override fun appendPredicates(
        targetPrefix: String,
        sourcePrefix: String
    ): Dialect.UpdateByValuesContext {
        var addAnd = false
        for (getter in returning.matchGetters) {
            if (addAnd) {
                builder.sql(" and ")
            } else {
                addAnd = true
            }
            builder
                .sql(targetPrefix)
                .sql(getter)
                .sql(" = ")
                .sql(sourcePrefix)
                .sql(getter)
        }
        val versionGetter = returning.versionGetter
        if (versionGetter != null) {
            builder
                .sql(" and ")
                .sql(targetPrefix)
                .sql(versionGetter)
                .sql(" = ")
                .sql(sourcePrefix)
                .sql(versionGetter)
        }
        val updateCondition = returning.updateCondition
        if (updateCondition != null) {
            builder.sql(" and ")
            updateCondition.append(builder, targetPrefix, "", sourcePrefix, "")
        }
        return this
    }

    override fun appendReturning(targetPrefix: String): Dialect.UpdateByValuesContext {
        SaveReturningSql.appendReturning(returning, builder, targetPrefix)
        return this
    }
}
