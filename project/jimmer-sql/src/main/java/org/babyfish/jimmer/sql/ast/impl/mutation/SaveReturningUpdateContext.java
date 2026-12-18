package org.babyfish.jimmer.sql.ast.impl.mutation;

import org.babyfish.jimmer.runtime.DraftSpi;
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder;
import org.babyfish.jimmer.sql.ast.impl.value.PropertyGetter;
import org.babyfish.jimmer.sql.dialect.Dialect;
import org.babyfish.jimmer.sql.runtime.SqlBuilder;

class SaveReturningUpdateContext implements Dialect.UpdateByValuesContext {

    private final SaveReturning returning;

    private final SqlBuilder builder;

    private final EntityCollection<DraftSpi> entities;

    SaveReturningUpdateContext(SaveReturning returning, SqlBuilder builder, EntityCollection<DraftSpi> entities) {
        this.returning = returning;
        this.builder = builder;
        this.entities = entities;
    }

    @Override
    public Dialect.UpdateByValuesContext sql(String sql) {
        builder.sql(sql);
        return this;
    }

    @Override
    public Dialect.UpdateByValuesContext enter(AbstractSqlBuilder.ScopeType type) {
        builder.enter(type);
        return this;
    }

    @Override
    public Dialect.UpdateByValuesContext separator() {
        builder.separator();
        return this;
    }

    @Override
    public Dialect.UpdateByValuesContext leave() {
        builder.leave();
        return this;
    }

    @Override
    public Dialect.UpdateByValuesContext appendTableName() {
        builder.sql(returning.shape.getType().getTableName(returning.ctx.options.getSqlClient().getMetadataStrategy()));
        return this;
    }

    @Override
    public Dialect.UpdateByValuesContext appendSource() {
        builder
                .sql("(values");
        SaveReturningSql.appendSourceTuples(
                returning,
                builder,
                entities,
                SaveReturningSql.sourceCastTypes(returning, builder.sqlClient().getDialect())
        );
        builder
                .sql(")");
        return this;
    }

    @Override
    public Dialect.UpdateByValuesContext appendSourceColumns() {
        SaveReturningSql.appendSourceColumns(returning, builder);
        return this;
    }

    @Override
    public Dialect.UpdateByValuesContext appendAssignments(String targetPrefix, String sourcePrefix) {
        if (returning.update.discriminatorGetter != null) {
            builder.separator()
                    .sql(returning.update.discriminatorGetter)
                    .sql(" = ")
                    .sql(sourcePrefix)
                    .sql(returning.update.discriminatorGetter);
        }
        for (PropertyGetter getter : returning.update.nullGetters) {
            builder.separator()
                    .sql(getter)
                    .sql(" = null");
        }
        for (SaveAssignment assignment : returning.update.assignments) {
            PropertyGetter getter = assignment.target;
            builder.separator()
                    .sql(getter)
                    .sql(" = ");
            Operator.renderAssignmentValue(
                    builder,
                    assignment,
                    targetPrefix,
                    "",
                    sourcePrefix,
                    ""
            );
        }
        if (returning.versionGetter != null) {
            builder.separator()
                    .sql(returning.versionGetter)
                    .sql(" = ")
                    .sql(targetPrefix)
                    .sql(returning.versionGetter)
                    .sql(" + 1");
        }
        return this;
    }

    @Override
    public Dialect.UpdateByValuesContext appendPredicates(String targetPrefix, String sourcePrefix) {
        boolean addAnd = false;
        for (PropertyGetter getter : returning.matchGetters) {
            if (addAnd) {
                builder.sql(" and ");
            } else {
                addAnd = true;
            }
            builder
                    .sql(targetPrefix)
                    .sql(getter)
                    .sql(" = ")
                    .sql(sourcePrefix)
                    .sql(getter);
        }
        if (returning.versionGetter != null) {
            builder
                    .sql(" and ")
                    .sql(targetPrefix)
                    .sql(returning.versionGetter)
                    .sql(" = ")
                    .sql(sourcePrefix)
                    .sql(returning.versionGetter);
        }
        if (returning.updateCondition != null) {
            builder.sql(" and ");
            returning.updateCondition.append(builder, targetPrefix, "", sourcePrefix, "");
        }
        return this;
    }

    @Override
    public Dialect.UpdateByValuesContext appendReturning(String targetPrefix) {
        SaveReturningSql.appendReturning(returning, builder, targetPrefix);
        return this;
    }
}
