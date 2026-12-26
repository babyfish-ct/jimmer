package org.babyfish.jimmer.sql.dialect;

import org.babyfish.jimmer.sql.ast.SqlTimeUnit;
import org.babyfish.jimmer.sql.ast.impl.Ast;
import org.babyfish.jimmer.sql.ast.impl.ExpressionPrecedences;
import org.babyfish.jimmer.sql.ast.impl.query.ForUpdate;
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder;
import org.babyfish.jimmer.sql.ast.impl.value.ValueGetter;
import org.babyfish.jimmer.sql.collection.TypedList;
import org.babyfish.jimmer.sql.exception.ExecutionException;
import org.babyfish.jimmer.sql.meta.SqlTypeStrategy;
import org.babyfish.jimmer.sql.runtime.Reader;
import org.jetbrains.annotations.Nullable;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.util.List;

public interface Dialect extends SqlTypeStrategy {

    String FAKE_UPDATE_COMMENT = "/* fake update to return all ids */";

    default String jdbcParameter(Class<?> sqlType) {
        return "?";
    }

    void paginate(PaginationContext ctx);

    /**
     * Feedback from issue #1170
     */
    @Nullable
    default Integer getForEachBatchSize() {
        return null;
    }

    @Nullable
    default UpdateJoin getUpdateJoin() {
        return null;
    }

    @Nullable
    default DeleteJoin getDeleteJoin() {
        return null;
    }

    default String getSelectIdFromSequenceSql(String sequenceName) {
        throw new ExecutionException("Sequence is not supported by '" + getClass().getName() + "'");
    }

    @Nullable
    default String getOverrideIdentityIdSql() {
        return null;
    }

    default boolean isDeletedAliasRequired() {
        return false;
    }

    default boolean isDeleteNeedsAsKeyword() {
        return false;
    }

    default boolean isUpdateNeedsAsKeyword() {
        return false;
    }

    /**
     * Whether UPDATE statement requires alias before table name.
     * <p>
     * For SQL Server, this returns {@code true} to generate:
     * {@code update alias SET ... FROM table alias WHERE ...}
     * <p>
     * For other databases, this returns {@code false} (default) to generate:
     * {@code update table [as] alias SET ...}
     *
     * @return whether update alias is required before table name
     */
    default boolean isUpdateAliasRequired() {
        return false;
    }

    @Nullable
    default String getOffsetOptimizationNumField() {
        return null;
    }

    default boolean isMultiInsertionSupported() {
        return true;
    }

    default boolean isArraySupported() {
        return false;
    }

    default boolean isAnyEqualityOfArraySupported() {
        return isArraySupported();
    }

    /**
     * Appends an array literal for inline SQL logging.
     *
     * @return {@code true} if rendered; otherwise {@code false}, leaving the builder unchanged
     */
    default boolean appendArrayLiteral(StringBuilder builder, TypedList<?> values) {
        return false;
    }

    default <T> T[] getArray(ResultSet rs, int col, Class<T[]> arrayType) throws SQLException {
        throw new UnsupportedOperationException("`Dialect.getArray` is not supported");
    }

    default boolean isTupleSupported() {
        return true;
    }

    default boolean isTupleComparisonSupported() {
        return isTupleSupported();
    }

    default boolean isTupleCountSupported() {
        return false;
    }

    default boolean isTableOfSubQueryMutable() {
        return true;
    }

    @Nullable
    default String getConstantTableName() {
        return null;
    }

    /**
     * Whether selections of a rootless base query must be explicitly typed
     * when that query is rendered as a derived table.
     */
    default boolean isRootlessSelectionCastRequired() {
        return false;
    }

    /**
     * The cast used to type a rootless selection must preserve its value
     * without relying on the precision or scale of a target column.
     */
    @Nullable
    default String getRootlessSelectionCastType(Class<?> javaType) {
        return isRootlessSelectionCastRequired() ? sqlType(javaType) : null;
    }

    default InsertFromSelectRenderer getInsertFromSelectRenderer() {
        return InsertFromSelectRenderers.DEFAULT;
    }

    default Class<?> getJsonBaseType() {
        return String.class;
    }

    @Nullable
    default Object jsonToBaseValue(@Nullable String json) throws SQLException {
        return json;
    }

    @Nullable
    default String baseValueToJson(@Nullable Object baseValue) throws SQLException {
        return (String) baseValue;
    }

    default boolean isForeignKeySupported() {
        return true;
    }

    default boolean isIgnoreCaseLikeSupported() {
        return false;
    }

    default int resolveJdbcType(Class<?> sqlType) {
        return Types.OTHER;
    }

    default Reader<?> unknownReader(Class<?> sqlType) {
        return null;
    }

    default String transCacheOperatorTableDDL() {
        throw new UnsupportedOperationException(
                "The current dialect \"" +
                        getClass().getName() +
                        "\" does not know how to create table `JIMMER_TRANS_CACHE_OPERATOR`"
        );
    }

    default int getMaxInListSize() {
        return 1000;
    }

    @Override
    default String arrayTypeSuffix() {
        return "[]";
    }

    default boolean isIdFetchableByKeyUpdate() {
        return false;
    }

    default boolean isInsertedIdReturningRequired() {
        return false;
    }

    default boolean isExplicitBatchRequired() {
        return false;
    }

    /**
     * Can batch operation returns
     * generated Ids and affected row counts
     */
    default boolean isBatchDumb() {
        return false;
    }

    default boolean isUpsertSupported() {
        return false;
    }

    default boolean isNoIdUpsertSupported() {
        return isUpsertSupported();
    }

    default boolean isUpsertWithOptimisticLockSupported() {
        return false;
    }

    /**
     * Whether native upsert can put a predicate on the update branch so that
     * a non-matching conflict executes no update at all.
     */
    default boolean isUpsertWithUpdateWhereSupported() {
        return false;
    }

    default boolean isUpsertWithMultipleUniqueConstraintSupported() {
        return true;
    }

    default boolean isUpsertWithNullableKeySupported() {
        return false;
    }

    default boolean isUpsertWithConflictPredicateSupported() {
        return false;
    }

    default boolean isUpdateByValuesReturningSupported() {
        return false;
    }

    /**
     * The SQL type that a parameter of the {@code values} source of
     * {@link #updateByValues(UpdateByValuesContext)} must be cast to,
     * or null if the parameter can be used as it is.
     *
     * <p>A database may infer the column types of a {@code values} table
     * from its parameters, so parameters whose type is unknown to the
     * database must be cast explicitly before they can be assigned to
     * the columns of the updated table.</p>
     */
    @Nullable
    default String getUpdateByValuesSourceCastType(ValueGetter getter) {
        return null;
    }

    default boolean isUpdateReturningSupported() {
        return false;
    }

    default boolean isInsertReturningSupported() {
        return false;
    }

    default boolean isUpsertReturningSupported() {
        return false;
    }

    default boolean isInsertBatchReturningByOrderSupported() {
        return false;
    }

    default boolean isTransactionAbortedByError() {
        return false;
    }

    default boolean isBatchUpdateExceptionUnreliable() {
        return false;
    }

    void update(UpdateContext ctx);

    default void insertReturning(InsertReturningContext ctx) {
        throw new UnsupportedOperationException(
                "The insert-returning statement is not supported by \"" +
                        getClass().getName() +
                        "\""
        );
    }

    default void updateByValues(UpdateByValuesContext ctx) {
        throw new UnsupportedOperationException(
                "The update-by-values statement is not supported by \"" +
                        getClass().getName() +
                        "\""
        );
    }

    default void updateReturning(UpdateReturningContext ctx) {
        throw new UnsupportedOperationException(
                "The update-returning statement is not supported by \"" +
                        getClass().getName() +
                        "\""
        );
    }

    void upsert(UpsertContext ctx);

    interface UpdateContext {

        boolean isIdInteger();

        boolean isUpdatedByKey();

        boolean hasUpdatedColumns();

        boolean isFakeUpdateRequired();

        UpdateContext sql(String sql);

        UpdateContext sql(ValueGetter getter);

        UpdateContext enter(AbstractSqlBuilder.ScopeType type);

        UpdateContext separator();

        UpdateContext leave();

        UpdateContext appendTableName();

        UpdateContext appendAssignments();

        UpdateContext appendPredicates();

        UpdateContext appendId();
    }

    interface InsertReturningContext {

        InsertReturningContext sql(String sql);

        InsertReturningContext enter(AbstractSqlBuilder.ScopeType type);

        InsertReturningContext separator();

        InsertReturningContext leave();

        InsertReturningContext appendTableName();

        InsertReturningContext appendInsertedColumns();

        InsertReturningContext appendInsertingValues();

        InsertReturningContext appendReturning(String prefix);
    }

    interface UpdateByValuesContext {

        UpdateByValuesContext sql(String sql);

        UpdateByValuesContext enter(AbstractSqlBuilder.ScopeType type);

        UpdateByValuesContext separator();

        UpdateByValuesContext leave();

        UpdateByValuesContext appendTableName();

        UpdateByValuesContext appendSource();

        UpdateByValuesContext appendSourceColumns();

        UpdateByValuesContext appendAssignments(String targetPrefix, String sourcePrefix);

        UpdateByValuesContext appendPredicates(String targetPrefix, String sourcePrefix);

        UpdateByValuesContext appendReturning(String targetPrefix);
    }

    interface UpdateReturningContext {

        UpdateReturningContext sql(String sql);

        UpdateReturningContext appendUpdateStatement();

        UpdateReturningContext appendUpdateStatementWithReturning();

        UpdateReturningContext appendReturningColumns();
    }

    interface UpsertContext {

        boolean hasUpdatedColumns();

        boolean hasUpdateCondition();

        boolean hasGeneratedId();

        boolean isFakeUpdateRequired();

        boolean isUpdateIgnored();

        boolean isComplete();

        boolean isIdInteger();

        boolean hasConflictPredicate();

        default boolean isCurrentRowReturningRequired() {
            return false;
        }

        List<ValueGetter> getConflictGetters();

        UpsertContext sql(String sql);

        UpsertContext sql(ValueGetter getter);

        UpsertContext enter(AbstractSqlBuilder.ScopeType type);

        UpsertContext separator();

        UpsertContext leave();

        UpsertContext appendTableName();

        UpsertContext appendInsertedColumns(String prefix);

        UpsertContext appendConflictColumns();

        UpsertContext appendConflictPredicate(String alias);

        UpsertContext appendInsertingValues();

        default UpsertContext appendInsertingRows() {
            return enter(AbstractSqlBuilder.ScopeType.TUPLE)
                    .appendInsertingValues()
                    .leave();
        }

        UpsertContext appendUpdatingAssignments(
                String targetPrefix,
                String targetSuffix,
                String sourcePrefix,
                String sourceSuffix
        );

        UpsertContext appendFakeUpdateAssignment(String targetPrefix, String targetSuffix);

        UpsertContext appendConditionalUpdatingAssignments(String sourcePrefix, String sourceSuffix, String valuePrefix, String valueSuffix);

        UpsertContext appendUpdateCondition(String targetPrefix, String targetSuffix, String sourcePrefix, String sourceSuffix);

        UpsertContext appendGeneratedId();

        default UpsertContext appendReturning(String prefix) {
            throw new UnsupportedOperationException(
                    "The upsert-returning statement is not supported by \"" +
                            getClass().getName() +
                            "\""
            );
        }

        UpsertContext appendId();
    }

    default void renderLPad(
            AbstractSqlBuilder<?> builder,
            int currentPrecedence,
            Ast expression,
            Ast length,
            Ast padString
    ) {
        builder.sql("lpad(")
                .ast(expression, currentPrecedence)
                .sql(", ")
                .ast(length, currentPrecedence)
                .sql(", ")
                .ast(padString, currentPrecedence)
                .sql(")");
    }

    default void renderRPad(
            AbstractSqlBuilder<?> builder,
            int currentPrecedence,
            Ast expression,
            Ast length,
            Ast padString
    ) {
        builder.sql("rpad(")
                .ast(expression, currentPrecedence)
                .sql(", ")
                .ast(length, currentPrecedence)
                .sql(", ")
                .ast(padString, currentPrecedence)
                .sql(")");
    }

    default void renderPosition(
            AbstractSqlBuilder<?> builder,
            int currentPrecedence,
            Ast subStrAst,
            Ast expressionAst,
            @Nullable Ast startAst
    ) {
        if (startAst != null) {
            throw new IllegalArgumentException(
                    "The dialect \"" +
                            getClass().getName() +
                            "\" does not support the third `start` parameter of `position`"
            );
        }
        builder.sql("position(")
                .ast(subStrAst, currentPrecedence)
                .sql(" in ")
                .ast(expressionAst, currentPrecedence)
                .sql(")");
    }

    default void renderLeft(
            AbstractSqlBuilder<?> builder,
            int currentPrecedence,
            Ast expressionAst,
            Ast lengthAst
    ) {
        builder.sql("left(")
                .ast(expressionAst, currentPrecedence)
                .sql(", ")
                .ast(lengthAst, currentPrecedence)
                .sql(")");
    }

    default void renderRight(
            AbstractSqlBuilder<?> builder,
            int currentPrecedence,
            Ast expressionAst,
            Ast lengthAst
    ) {
        builder.sql("right(")
                .ast(expressionAst, currentPrecedence)
                .sql(", ")
                .ast(lengthAst, currentPrecedence)
                .sql(")");
    }

    default void renderSubString(
            AbstractSqlBuilder<?> builder,
            int currentPrecedence,
            Ast expressionAst,
            Ast startAst,
            @Nullable Ast lengthAst
    ) {
        builder.sql("substring(")
                .ast(expressionAst, currentPrecedence)
                .sql(", ")
                .ast(startAst, currentPrecedence);
        if (lengthAst != null) {
            builder.sql(", ")
                    .ast(lengthAst, currentPrecedence);
        }
        builder.sql(")");
    }

    default void renderTimePlus(
            AbstractSqlBuilder<?> builder,
            int currentPrecedence,
            Ast expressionAst,
            Ast valueAst,
            SqlTimeUnit timeUnit
    ) {
        builder.sql("dateadd(");
        switch (timeUnit) {
            case NANOSECONDS:
            case MICROSECONDS:
            case MILLISECONDS:
                builder.sql("millisecond, ");
                break;
            case SECONDS:
                builder.sql("second, ");
                break;
            case MINUTES:
                builder.sql("minute, ");
                break;
            case HOURS:
                builder.sql("hour, ");
                break;
            case DAYS:
                builder.sql("day, ");
                break;
            case WEEKS:
                builder.sql("week, ");
                break;
            case MONTHS:
            case QUARTERS:
                builder.sql("month, ");
                break;
            case YEARS:
            case DECADES:
            case CENTURIES:
                builder.sql("year, ");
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

        builder.ast(valueAst, 0);
        switch (timeUnit) {
            case NANOSECONDS:
                builder.sql(" / 1000000");
                break;
            case MICROSECONDS:
                builder.sql(" / 1000");
                break;
            case QUARTERS:
                builder.sql(" * 3");
                break;
            case DECADES:
                builder.sql(" * 10");
                break;
            case CENTURIES:
                builder.sql(" * 100");
                break;
        }
        builder.sql(", ");
        builder.ast(expressionAst, 0);
        builder.sql(")");
    }

    default void renderTimeDiff(
            AbstractSqlBuilder<?> builder,
            int currentPrecedence,
            Ast expressionAst,
            Ast otherAst,
            SqlTimeUnit timeUnit
    ) {
        builder
                .sql("(")
                .ast(expressionAst, ExpressionPrecedences.PLUS)
                .sql(" - ")
                .ast(otherAst, ExpressionPrecedences.PLUS)
                .sql(")");
        switch (timeUnit) {
            case NANOSECONDS:
                builder.sql(" * 86400000000000");
                break;
            case MICROSECONDS:
                builder.sql(" * 86400000000");
                break;
            case MILLISECONDS:
                builder.sql(" * 86400000");
                break;
            case SECONDS:
                builder.sql(" * 86400");
                break;
            case MINUTES:
                builder.sql(" * 1440");
                break;
            case HOURS:
                builder.sql(" * 24");
                break;
            case DAYS:
                break;
            case WEEKS:
                builder.sql(" / 7");
                break;
            case MONTHS:
                builder.sql(" / 30.44");
                break;
            case QUARTERS:
                builder.sql(" / 91.31");
                break;
            case YEARS:
                builder.sql(" / 365.24");
                break;
            case DECADES:
                builder.sql(" / 3652.4");
                break;
            case CENTURIES:
                builder.sql(" / 36524");
                break;
        }
    }

    default Timestamp getTimestamp(ResultSet rs, int col) throws SQLException {
        return rs.getTimestamp(col);
    }

    void renderForUpdate(AbstractSqlBuilder<?> builder, ForUpdate forUpdate);
}
