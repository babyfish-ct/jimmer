package org.babyfish.jimmer.sql.ast.impl.mutation;

import org.babyfish.jimmer.runtime.DraftSpi;
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder;
import org.babyfish.jimmer.sql.ast.impl.value.PropertyGetter;
import org.babyfish.jimmer.sql.dialect.Dialect;
import org.babyfish.jimmer.sql.runtime.SqlBuilder;
import org.jetbrains.annotations.Nullable;

class SaveReturningSql {

    private SaveReturningSql() {}

    static void appendSourceTuples(
            SaveReturning returning,
            SqlBuilder builder,
            EntityCollection<DraftSpi> entities
    ) {
        appendSourceTuples(returning, builder, entities, null);
    }

    static void appendSourceTuples(
            SaveReturning returning,
            SqlBuilder builder,
            EntityCollection<DraftSpi> entities,
            @Nullable String[] castTypes
    ) {
        boolean addComma = false;
        for (DraftSpi draft : entities) {
            if (addComma) {
                builder.sql(", ");
            } else {
                addComma = true;
            }
            builder.enter(AbstractSqlBuilder.ScopeType.TUPLE);
            appendSourceValues(returning, builder, draft, castTypes);
            builder.leave();
        }
    }

    static void appendSourceValues(
            SaveReturning returning,
            SqlBuilder builder,
            DraftSpi draft
    ) {
        appendSourceValues(returning, builder, draft, null);
    }

    private static void appendSourceValues(
            SaveReturning returning,
            SqlBuilder builder,
            DraftSpi draft,
            @Nullable String[] castTypes
    ) {
        int index = 0;
        for (SaveReturningColumnValue sourceValue : returning.sourceValues) {
            builder.separator();
            String castType = castTypes != null ? castTypes[index] : null;
            if (castType != null) {
                builder.sql("cast(");
                sourceValue.appendValue(builder, draft);
                builder.sql(" as ").sql(castType).sql(")");
            } else {
                sourceValue.appendValue(builder, draft);
            }
            index++;
        }
    }

    @Nullable
    static String[] sourceCastTypes(SaveReturning returning, Dialect dialect) {
        String[] castTypes = null;
        int index = 0;
        for (SaveReturningColumnValue sourceValue : returning.sourceValues) {
            if (sourceValue.mode != SaveReturningValueMode.SEQUENCE) {
                String castType = dialect.getUpdateByValuesSourceCastType(sourceValue.getter);
                if (castType != null) {
                    if (castTypes == null) {
                        castTypes = new String[returning.sourceValues.size()];
                    }
                    castTypes[index] = castType;
                }
            }
            index++;
        }
        return castTypes;
    }

    static void appendSourceColumns(SaveReturning returning, SqlBuilder builder) {
        for (SaveReturningColumnValue sourceValue : returning.sourceValues) {
            builder.separator().sql(sourceValue.getter);
        }
    }

    static void appendReturning(SaveReturning returning, SqlBuilder builder, String prefix) {
        boolean addComma = false;
        for (PropertyGetter getter : returning.returningGetters) {
            if (addComma) {
                builder.sql(", ");
            } else {
                addComma = true;
            }
            builder.sql(prefix).sql(getter);
        }
    }

}
