package org.babyfish.jimmer.sql.dialect;

import org.babyfish.jimmer.sql.ast.SqlTimeUnit;
import org.babyfish.jimmer.sql.ast.impl.Ast;
import org.babyfish.jimmer.sql.ast.impl.ExpressionPrecedences;
import org.babyfish.jimmer.sql.ast.impl.query.ForUpdate;
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder;
import org.babyfish.jimmer.sql.ast.impl.value.ValueGetter;
import org.babyfish.jimmer.sql.ast.query.LockWait;
import org.babyfish.jimmer.sql.collection.TypedList;
import org.babyfish.jimmer.sql.runtime.Reader;
import org.jetbrains.annotations.Nullable;
import org.postgresql.util.PGobject;

import java.math.BigDecimal;
import java.sql.*;
import java.time.*;
import java.time.temporal.Temporal;
import java.util.UUID;
import java.util.function.IntSupplier;

public class PostgresDialect extends DefaultDialect {

    @Override
    public InsertFromSelectRenderer getInsertFromSelectRenderer() {
        return InsertFromSelectRenderers.POSTGRES;
    }

    private static final Reader<PGobject> PG_OBJECT_READER = new Reader<PGobject>() {
        @Override
        public PGobject read(ResultSet rs, Context ctx) throws SQLException {
            return rs.getObject(ctx.col(), PGobject.class);
        }

        @Override
        public void skip(Context ctx) {
            ctx.col();
        }
    };

    @Override
    public UpdateJoin getUpdateJoin() {
        return new UpdateJoin(false, UpdateJoin.From.AS_JOIN);
    }

    @Override
    public DeleteJoin getDeleteJoin() {
        return new DeleteJoin(DeleteJoin.From.AS_USING);
    }

    @Override
    public String getSelectIdFromSequenceSql(String sequenceName) {
        return "select nextval('" + sequenceName + "')";
    }

    @Override
    public String getOverrideIdentityIdSql() {
        return "overriding system value";
    }

    @Override
    public Class<?> getJsonBaseType() {
        return PGobject.class;
    }

    @Override
    public Object jsonToBaseValue(@Nullable String json) throws SQLException {
        PGobject pgobject = new PGobject();
        pgobject.setType("jsonb");
        pgobject.setValue(json);
        return pgobject;
    }

    @Override
    public @Nullable String baseValueToJson(@Nullable Object baseValue) throws SQLException {
        return baseValue == null ? null : ((PGobject) baseValue).getValue();
    }

    @Override
    public Reader<?> unknownReader(Class<?> sqlType) {
        if (sqlType == PGobject.class) {
            return PG_OBJECT_READER;
        }
        return null;
    }

    @Override
    public boolean isIgnoreCaseLikeSupported() {
        return true;
    }

    @Override
    public boolean isArraySupported() {
        return true;
    }

    @Override
    public boolean appendArrayLiteral(StringBuilder builder, TypedList<?> values) {
        builder.append("ARRAY[");
        boolean separator = false;
        for (Object value : values) {
            if (separator) {
                builder.append(", ");
            }
            separator = true;
            if (value == null) {
                builder.append("NULL");
            } else if (value instanceof Boolean) {
                builder.append((Boolean) value ? "TRUE" : "FALSE");
            } else if (value instanceof Number &&
                    !(value instanceof Float && !Float.isFinite((Float) value)) &&
                    !(value instanceof Double && !Double.isFinite((Double) value))) {
                builder.append(value);
            } else {
                appendArrayString(builder, value.toString());
            }
        }
        builder.append("]::").append(values.getSqlElementType()).append("[]");
        return true;
    }

    private static void appendArrayString(StringBuilder builder, String value) {
        boolean escaped = false;
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '\\' || c < ' ') {
                escaped = true;
                break;
            }
        }
        if (escaped) {
            builder.append('E');
        }
        builder.append('\'');
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '\'') {
                builder.append("''");
            } else if (c == '\\') {
                builder.append("\\\\");
            } else if (c < ' ') {
                builder.append('\\')
                        .append((char) ('0' + (c >> 6)))
                        .append((char) ('0' + ((c >> 3) & 7)))
                        .append((char) ('0' + (c & 7)));
            } else {
                builder.append(c);
            }
        }
        builder.append('\'');
    }

    @Override
    public String arrayTypeSuffix() {
        return "[]";
    }

    @Override
    public String sqlType(Class<?> elementType) {
        if (elementType == String.class) {
            return "text";
        }
        if (elementType == UUID.class) {
            return "uuid";
        }
        if (elementType == boolean.class) {
            return "boolean";
        }
        if (elementType == byte.class) {
            return "tinyint";
        }
        if (elementType == short.class) {
            return "smallint";
        }
        if (elementType == int.class) {
            return "int";
        }
        if (elementType == long.class) {
            return "bigint";
        }
        if (elementType == float.class) {
            return "numeric";
        }
        if (elementType == double.class) {
            return "numeric";
        }
        if (elementType == BigDecimal.class) {
            return "numeric";
        }
        if (elementType == Date.class || elementType == LocalDate.class) {
            return "date";
        }
        if (elementType == Time.class || elementType == LocalTime.class) {
            return "time";
        }
        if (elementType == OffsetTime.class) {
            return "time with time zone";
        }
        if (elementType == java.util.Date.class || elementType == Timestamp.class) {
            return "timestamp";
        }
        if (elementType == LocalDateTime.class) {
            return "timestamp";
        }
        if (elementType == OffsetDateTime.class || elementType == ZonedDateTime.class || elementType == Instant.class) {
            return "timestamp with time zone";
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    @Override
    public <T> T[] getArray(ResultSet rs, int col, Class<T[]> arrayType) throws SQLException {
        Array array = rs.getArray(col);
        if (array != null) {
            return (T[]) array.getArray();
        }
        return null;
    }

    public Reader<String> jsonReader() {
        return new Reader<String>() {
            @Override
            public String read(ResultSet rs, Context ctx) throws SQLException {
                PGobject pgObject = rs.getObject(ctx.col(), PGobject.class);
                return pgObject == null ? null : pgObject.getValue();
            }

            @Override
            public void skip(Context ctx) {
                ctx.col();
            }
        };
    }

    @Override
    public boolean isIdFetchableByKeyUpdate() {
        return true;
    }

    @Override
    public boolean isInsertedIdReturningRequired() {
        return true;
    }

    @Override
    public boolean isUpsertSupported() {
        return true;
    }

    @Override
    public boolean isUpsertWithOptimisticLockSupported() {
        return true;
    }

    @Override
    public boolean isUpsertWithUpdateWhereSupported() {
        return true;
    }

    @Override
    public boolean isUpsertWithNullableKeySupported() {
        return true;
    }

    @Override
    public boolean isUpsertWithConflictPredicateSupported() {
        return true;
    }

    @Override
    public boolean isUpdateByValuesReturningSupported() {
        return true;
    }

    /**
     * The PostgreSQL JDBC driver binds date/time parameters without a type,
     * and a column of a {@code values} table which only contains such parameters
     * is resolved as {@code text}, which cannot be assigned to a date/time column.
     * (Issue #1542)
     */
    @Override
    public @Nullable String getUpdateByValuesSourceCastType(ValueGetter getter) {
        Class<?> sqlType = getter.metadata().getSqlType();
        if (sqlType == null ||
                !(java.util.Date.class.isAssignableFrom(sqlType) || Temporal.class.isAssignableFrom(sqlType))) {
            return null;
        }
        String sqlTypeName = getter.metadata().getSqlTypeName();
        return sqlTypeName != null ? sqlTypeName : sqlType(sqlType);
    }

    @Override
    public boolean isUpdateReturningSupported() {
        return true;
    }

    @Override
    public boolean isInsertReturningSupported() {
        return true;
    }

    @Override
    public boolean isUpsertReturningSupported() {
        return true;
    }

    @Override
    public boolean isInsertBatchReturningByOrderSupported() {
        return true;
    }

    @Override
    public void insertReturning(InsertReturningContext ctx) {
        ctx
                .sql("insert into ")
                .appendTableName()
                .enter(AbstractSqlBuilder.ScopeType.MULTIPLE_LINE_TUPLE)
                .appendInsertedColumns()
                .leave()
                .sql(" values")
                .appendInsertingValues()
                .sql(" returning ")
                .appendReturning("");
    }

    @Override
    public boolean isTransactionAbortedByError() {
        return true;
    }

    @Override
    public boolean isBatchUpdateExceptionUnreliable() {
        return true;
    }

    @Override
    public void update(UpdateContext ctx) {
        if (!ctx.isUpdatedByKey()) {
            super.update(ctx);
            return;
        }
        ctx
                .sql("update ")
                .appendTableName()
                .enter(AbstractSqlBuilder.ScopeType.SET)
                .appendAssignments()
                .leave()
                .enter(AbstractSqlBuilder.ScopeType.WHERE)
                .appendPredicates()
                .leave()
                .sql(" returning ")
                .appendId();
    }

    @Override
    public void updateByValues(UpdateByValuesContext ctx) {
        ctx
                .sql("update ")
                .appendTableName()
                .sql(" tb_1_")
                .enter(AbstractSqlBuilder.ScopeType.SET)
                .appendAssignments("tb_1_.", "tb_2_.")
                .leave()
                .sql(" from ")
                .appendSource()
                .sql(" tb_2_")
                .enter(AbstractSqlBuilder.ScopeType.TUPLE)
                .appendSourceColumns()
                .leave()
                .sql(" where ")
                .appendPredicates("tb_1_.", "tb_2_.")
                .sql(" returning ")
                .appendReturning("tb_1_.");
    }

    @Override
    public void updateReturning(UpdateReturningContext ctx) {
        ctx.appendUpdateStatementWithReturning();
    }

    @Override
    public void upsert(UpsertContext ctx) {
        ctx.sql("insert into ")
                .appendTableName()
                .sql(" as tb_1_")
                .enter(AbstractSqlBuilder.ScopeType.MULTIPLE_LINE_TUPLE)
                .appendInsertedColumns("")
                .leave()
                .sql(" values")
                .appendInsertingRows()
                .sql(" on conflict")
                .enter(AbstractSqlBuilder.ScopeType.MULTIPLE_LINE_TUPLE)
                .appendConflictColumns()
                .leave();
        if (ctx.hasConflictPredicate()) {
            ctx.sql(" where ").appendConflictPredicate(null);
        }
        if (ctx.isUpdateIgnored()) {
            ctx.sql(" do nothing");
            if (ctx.isCurrentRowReturningRequired()) {
                ctx.sql(" returning ").appendReturning("");
            } else if (ctx.hasGeneratedId()) {
                ctx.sql(" returning ").appendGeneratedId();
            }
        } else if (ctx.hasUpdatedColumns()) {
            ctx.sql(" do update")
                    .enter(AbstractSqlBuilder.ScopeType.SET)
                    .appendUpdatingAssignments("tb_1_.", "", "excluded.", "")
                    .leave();
            if (ctx.hasUpdateCondition()) {
                ctx.sql(" where ").appendUpdateCondition("tb_1_.", "", "excluded.", "");
            }
            if (ctx.isCurrentRowReturningRequired()) {
                ctx.sql(" returning ").appendReturning("");
            } else if (ctx.hasGeneratedId()) {
                ctx.sql(" returning ").appendGeneratedId();
            }
        } else if (ctx.hasGeneratedId() || ctx.isFakeUpdateRequired()) {
            ctx.sql(" do update set ").appendFakeUpdateAssignment("tb_1_.", "");
            if (ctx.hasUpdateCondition()) {
                ctx.sql(" where ").appendUpdateCondition("tb_1_.", "", "excluded.", "");
            }
            if (ctx.isCurrentRowReturningRequired()) {
                ctx.sql(" returning ").appendReturning("");
            } else if (ctx.hasGeneratedId()) {
                ctx.sql(" returning ").appendGeneratedId();
            }
        } else {
            ctx.sql(" do nothing");
        }
    }

    @Override
    public String transCacheOperatorTableDDL() {
        return "create table JIMMER_TRANS_CACHE_OPERATOR(\n" +
                "\tID bigint generated always as identity,\n" +
                "\tIMMUTABLE_TYPE text,\n" +
                "\tIMMUTABLE_PROP text,\n" +
                "\tCACHE_KEY text not null,\n" +
                "\tREASON text\n" +
                ")";
    }

    @Override
    public void renderPosition(
            AbstractSqlBuilder<?> builder,
            int currentPrecedence,
            Ast subStrAst,
            Ast expressionAst,
            @Nullable Ast startAst
    ) {
        if (startAst == null) {
            super.renderPosition(
                    builder,
                    currentPrecedence,
                    subStrAst,
                    expressionAst,
                    null
            );
            return;
        }

        // case
        //     when startAst > length(expressionAst) then 0
        //     when strpos(substring(expressionAst from startAst), subStrAst) = 0 then 0
        //     else strpos(substring(expressionAst from startAst), subStrAst) + startAst - 1
        // end
        builder
                .sql("case when ")
                .ast(startAst, currentPrecedence)
                .sql(" > length(")
                .ast(expressionAst, currentPrecedence)
                .sql(") then 0 when strpos(substring(")
                .ast(expressionAst, currentPrecedence)
                .sql(" from ")
                .ast(startAst, currentPrecedence)
                .sql("), ")
                .ast(subStrAst, currentPrecedence)
                .sql(") = 0 then 0 else strpos(substring(")
                .ast(expressionAst, currentPrecedence)
                .sql(" from ")
                .ast(startAst, currentPrecedence)
                .sql("), ")
                .ast(subStrAst, currentPrecedence)
                .sql(") + ")
                .ast(startAst, currentPrecedence)
                .sql(" - 1 end");
    }

    @Override
    public void renderTimePlus(
            AbstractSqlBuilder<?> builder,
            int currentPrecedence,
            Ast expressionAst,
            Ast valueAst,
            SqlTimeUnit timeUnit
    ) {
        builder.ast(expressionAst, ExpressionPrecedences.PLUS);
        builder.sql(" + ");
        builder.ast(valueAst, ExpressionPrecedences.TIMES);

        switch (timeUnit) {
            case NANOSECONDS:
                builder.sql(" * interval '1 nanosecond");
                break;
            case MICROSECONDS:
                builder.sql(" * interval '1 microsecond'");
                break;
            case MILLISECONDS:
                builder.sql(" * interval '1 millisecond'");
                break;
            case SECONDS:
                builder.sql(" * interval '1 second'");
                break;
            case MINUTES:
                builder.sql(" * interval '1 minute'");
                break;
            case HOURS:
                builder.sql(" * interval '1 hour'");
                break;
            case DAYS:
                builder.sql(" * interval '1 day'");
                break;
            case WEEKS:
                builder.sql(" * interval '1 week'");
                break;
            case MONTHS:
                builder.sql(" * interval '1 month'");
                break;
            case QUARTERS:
                builder.sql(" * interval '3 month'");
                break;
            case YEARS:
                builder.sql(" * interval '1 year'");
                break;
            case DECADES:
                builder.sql(" * interval '10 year'");
                break;
            case CENTURIES:
                builder.sql(" * interval '100 year'");
                break;
            default:
                throw new IllegalStateException(
                        "Time plus/minus by unit \"" +
                                timeUnit +
                                "\" is not supported by \"" +
                                this.getClass().getName() +
                                "\""
                );
        }
    }

    @Override
    public void renderTimeDiff(
            AbstractSqlBuilder<?> builder,
            int currentPrecedence,
            Ast expressionAst,
            Ast otherAst,
            SqlTimeUnit timeUnit
    ) {
        String op;
        switch (timeUnit) {
            case NANOSECONDS:
                op = " * 1000000000";
                break;
            case MICROSECONDS:
                op = " * 1000000";
                break;
            case MILLISECONDS:
                op = "*1000";
                break;
            case SECONDS:
                op = "";
                break;
            case MINUTES:
                op = " / 60";
                break;
            case HOURS:
                op = " / 3600";
                break;
            case DAYS:
                op = " / 86400";
                break;
            case WEEKS:
                op = " / 86400 / 7.0";
                break;
            case MONTHS:
                op = " / 86400 / 30.44";
                break;
            case QUARTERS:
                op = " / 86400 / 91.31";
                break;
            case YEARS:
                op = " / 86400 / 365.24";
                break;
            case DECADES:
                op = " / 86400 / 3652.4";
                break;
            case CENTURIES:
                op = " / 86400 / 36524.0";
                break;
            default:
                throw new IllegalStateException(
                        "Time diff by unit \"" +
                                timeUnit +
                                "\" is not supported by \"" +
                                this.getClass().getName() +
                                "\""
                );
        }
        builder.sql("extract(epoch from ");
        builder.ast(expressionAst, 0);
        builder.sql(" - ");
        builder.ast(otherAst, 0);
        builder.sql(")").sql(op);
    }

    @Override
    public void renderForUpdate(AbstractSqlBuilder<?> builder, ForUpdate forUpdate) {
        builder.sql(" for ");
        switch (forUpdate.getLockMode()) {
            case UPDATE:
                builder.sql("update");
                break;
            case SHARE:
                builder.sql("share");
                break;
            case PG_NO_KEY_UPDATE:
                builder.sql("no key update");
                break;
            case PG_KEY_SHARE:
                builder.sql("key share");
                break;
        }
        LockWait wait = forUpdate.getLockWait();
        if (wait == LockWait.NO_WAIT) {
            builder.sql(" nowait");
        } else if (wait == LockWait.SKIP_LOCKED) {
            builder.sql(" skip locked");
        } else if (wait instanceof IntSupplier) {
            throw new IllegalArgumentException(
                    "Postgres does not support " +
                            wait +
                            ", please use LockWait.NO_WAIT, LockWait.SKIP_LOCKED " +
                            "or configure the \"lock_timeout\" parameter of the database session"
            );
        }
    }
}
