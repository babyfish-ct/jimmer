package org.babyfish.jimmer.sql.dialect

import org.babyfish.jimmer.sql.ast.SqlTimeUnit
import org.babyfish.jimmer.sql.ast.impl.Ast
import org.babyfish.jimmer.sql.ast.impl.ExpressionPrecedences
import org.babyfish.jimmer.sql.ast.impl.query.ForUpdate
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import org.babyfish.jimmer.sql.ast.impl.value.ValueGetter
import org.babyfish.jimmer.sql.collection.TypedList
import org.babyfish.jimmer.sql.exception.ExecutionException
import org.babyfish.jimmer.sql.meta.SqlTypeStrategy
import org.babyfish.jimmer.sql.runtime.Reader
import java.sql.ResultSet
import java.sql.SQLException
import java.sql.Timestamp
import java.sql.Types

interface Dialect : SqlTypeStrategy {

    companion object {
        const val FAKE_UPDATE_COMMENT = "/* fake update to return all ids */"
    }

    fun jdbcParameter(sqlType: Class<*>): String = "?"

    fun paginate(ctx: PaginationContext)

    /**
     * Feedback from issue #1170
     */
    fun getForEachBatchSize(): Int? = null

    fun getUpdateJoin(): UpdateJoin? = null

    fun getDeleteJoin(): DeleteJoin? = null

    fun getSelectIdFromSequenceSql(sequenceName: String): String {
        throw ExecutionException("Sequence is not supported by '${javaClass.name}'")
    }

    fun getOverrideIdentityIdSql(): String? = null

    fun isDeletedAliasRequired(): Boolean = false

    fun isDeleteNeedsAsKeyword(): Boolean = false

    fun isUpdateNeedsAsKeyword(): Boolean = false

    /**
     * Whether UPDATE statement requires alias before table name.
     *
     * For SQL Server, this returns `true` to generate:
     * `update alias SET ... FROM table alias WHERE ...`
     *
     * For other databases, this returns `false` (default) to generate:
     * `update table [as] alias SET ...`
     *
     * @return whether update alias is required before table name
     */
    fun isUpdateAliasRequired(): Boolean = false

    fun getOffsetOptimizationNumField(): String? = null

    fun isMultiInsertionSupported(): Boolean = true

    fun isArraySupported(): Boolean = false

    fun isAnyEqualityOfArraySupported(): Boolean = isArraySupported()

    /**
     * Appends an array literal for inline SQL logging.
     *
     * @return `true` if rendered; otherwise `false`, leaving the builder unchanged
     */
    fun appendArrayLiteral(builder: StringBuilder, values: TypedList<*>): Boolean = false

    @Throws(SQLException::class)
    fun <T : Any> getArray(rs: ResultSet, col: Int, arrayType: Class<Array<T>>): Array<T>? {
        throw UnsupportedOperationException("`Dialect.getArray` is not supported")
    }

    fun isTupleSupported(): Boolean = true

    fun isTupleComparisonSupported(): Boolean = isTupleSupported()

    val isTupleCountSupported: Boolean
        get() = false

    fun isTableOfSubQueryMutable(): Boolean = true

    fun getConstantTableName(): String? = null

    /**
     * Whether selections of a rootless base query must be explicitly typed
     * when that query is rendered as a derived table.
     */
    fun isRootlessSelectionCastRequired(): Boolean = false

    /**
     * The cast used to type a rootless selection must preserve its value
     * without relying on the precision or scale of a target column.
     */
    fun getRootlessSelectionCastType(javaType: Class<*>): String? =
        if (isRootlessSelectionCastRequired()) sqlType(javaType) else null

    fun getInsertFromSelectRenderer(): InsertFromSelectRenderer = InsertFromSelectRenderers.DEFAULT

    val jsonBaseType: Class<*>
        get() = String::class.java

    @Throws(SQLException::class)
    fun jsonToBaseValue(json: String?): Any? = json

    @Throws(SQLException::class)
    fun baseValueToJson(baseValue: Any?): String? = baseValue as String?

    fun isForeignKeySupported(): Boolean = true

    val isIgnoreCaseLikeSupported: Boolean
        get() = false

    fun resolveJdbcType(sqlType: Class<*>): Int = Types.OTHER

    fun unknownReader(sqlType: Class<*>): Reader<*>? = null

    fun transCacheOperatorTableDDL(): String {
        throw UnsupportedOperationException(
            "The current dialect \"${javaClass.name}\" does not know how to create table `JIMMER_TRANS_CACHE_OPERATOR`"
        )
    }

    fun getMaxInListSize(): Int = 1000

    override fun arrayTypeSuffix(): String = "[]"

    fun isIdFetchableByKeyUpdate(): Boolean = false

    fun isInsertedIdReturningRequired(): Boolean = false

    fun isExplicitBatchRequired(): Boolean = false

    /**
     * Can batch operation returns
     * generated Ids and affected row counts
     */
    fun isBatchDumb(): Boolean = false

    fun isUpsertSupported(): Boolean = false

    fun isNoIdUpsertSupported(): Boolean = isUpsertSupported()

    fun isUpsertWithOptimisticLockSupported(): Boolean = false

    /**
     * Whether native upsert can put a predicate on the update branch so that
     * a non-matching conflict executes no update at all.
     */
    fun isUpsertWithUpdateWhereSupported(): Boolean = false

    fun isUpsertWithMultipleUniqueConstraintSupported(): Boolean = true

    fun isUpsertWithNullableKeySupported(): Boolean = false

    fun isUpsertWithConflictPredicateSupported(): Boolean = false

    fun isUpdateByValuesReturningSupported(): Boolean = false

    /**
     * The SQL type that a parameter of the `values` source of
     * [updateByValues] must be cast to, or null if the parameter can be used as it is.
     *
     * A database may infer the column types of a `values` table from its
     * parameters, so parameters whose type is unknown to the database must be
     * cast explicitly before they can be assigned to the columns of the updated table.
     */
    fun getUpdateByValuesSourceCastType(getter: ValueGetter): String? = null

    fun isUpdateReturningSupported(): Boolean = false

    fun isInsertReturningSupported(): Boolean = false

    fun isUpsertReturningSupported(): Boolean = false

    fun isInsertBatchReturningByOrderSupported(): Boolean = false

    fun isTransactionAbortedByError(): Boolean = false

    fun isBatchUpdateExceptionUnreliable(): Boolean = false

    fun update(ctx: UpdateContext)

    fun insertReturning(ctx: InsertReturningContext) {
        throw UnsupportedOperationException(
            "The insert-returning statement is not supported by \"${javaClass.name}\""
        )
    }

    fun updateByValues(ctx: UpdateByValuesContext) {
        throw UnsupportedOperationException(
            "The update-by-values statement is not supported by \"${javaClass.name}\""
        )
    }

    fun updateReturning(ctx: UpdateReturningContext) {
        throw UnsupportedOperationException(
            "The update-returning statement is not supported by \"${javaClass.name}\""
        )
    }

    fun upsert(ctx: UpsertContext)

    interface UpdateContext {

        fun isIdInteger(): Boolean

        fun isUpdatedByKey(): Boolean

        fun hasUpdatedColumns(): Boolean

        fun isFakeUpdateRequired(): Boolean

        fun sql(sql: String): UpdateContext

        fun sql(getter: ValueGetter): UpdateContext

        fun enter(type: AbstractSqlBuilder.ScopeType): UpdateContext

        fun separator(): UpdateContext

        fun leave(): UpdateContext

        fun appendTableName(): UpdateContext

        fun appendAssignments(): UpdateContext

        fun appendPredicates(): UpdateContext

        fun appendId(): UpdateContext
    }

    interface InsertReturningContext {

        fun sql(sql: String): InsertReturningContext

        fun enter(type: AbstractSqlBuilder.ScopeType): InsertReturningContext

        fun separator(): InsertReturningContext

        fun leave(): InsertReturningContext

        fun appendTableName(): InsertReturningContext

        fun appendInsertedColumns(): InsertReturningContext

        fun appendInsertingValues(): InsertReturningContext

        fun appendReturning(prefix: String): InsertReturningContext
    }

    interface UpdateByValuesContext {

        fun sql(sql: String): UpdateByValuesContext

        fun enter(type: AbstractSqlBuilder.ScopeType): UpdateByValuesContext

        fun separator(): UpdateByValuesContext

        fun leave(): UpdateByValuesContext

        fun appendTableName(): UpdateByValuesContext

        fun appendSource(): UpdateByValuesContext

        fun appendSourceColumns(): UpdateByValuesContext

        fun appendAssignments(targetPrefix: String, sourcePrefix: String): UpdateByValuesContext

        fun appendPredicates(targetPrefix: String, sourcePrefix: String): UpdateByValuesContext

        fun appendReturning(targetPrefix: String): UpdateByValuesContext
    }

    interface UpdateReturningContext {

        fun sql(sql: String): UpdateReturningContext

        fun appendUpdateStatement(): UpdateReturningContext

        fun appendUpdateStatementWithReturning(): UpdateReturningContext

        fun appendReturningColumns(): UpdateReturningContext
    }

    interface UpsertContext {

        fun hasUpdatedColumns(): Boolean

        fun hasUpdateCondition(): Boolean

        fun hasGeneratedId(): Boolean

        fun isFakeUpdateRequired(): Boolean

        fun isUpdateIgnored(): Boolean

        fun isComplete(): Boolean

        fun isIdInteger(): Boolean

        fun hasConflictPredicate(): Boolean

        fun isCurrentRowReturningRequired(): Boolean = false

        fun getConflictGetters(): List<ValueGetter>

        fun sql(sql: String): UpsertContext

        fun sql(getter: ValueGetter): UpsertContext

        fun enter(type: AbstractSqlBuilder.ScopeType): UpsertContext

        fun separator(): UpsertContext

        fun leave(): UpsertContext

        fun appendTableName(): UpsertContext

        fun appendInsertedColumns(prefix: String): UpsertContext

        fun appendConflictColumns(): UpsertContext

        fun appendConflictPredicate(alias: String?): UpsertContext

        fun appendInsertingValues(): UpsertContext

        fun appendInsertingRows(): UpsertContext =
            enter(AbstractSqlBuilder.ScopeType.TUPLE)
                .appendInsertingValues()
                .leave()

        fun appendUpdatingAssignments(
            targetPrefix: String,
            targetSuffix: String,
            sourcePrefix: String,
            sourceSuffix: String
        ): UpsertContext

        fun appendFakeUpdateAssignment(targetPrefix: String, targetSuffix: String): UpsertContext

        fun appendConditionalUpdatingAssignments(
            sourcePrefix: String,
            sourceSuffix: String,
            valuePrefix: String,
            valueSuffix: String
        ): UpsertContext

        fun appendUpdateCondition(
            targetPrefix: String,
            targetSuffix: String,
            sourcePrefix: String,
            sourceSuffix: String
        ): UpsertContext

        fun appendGeneratedId(): UpsertContext

        fun appendReturning(prefix: String): UpsertContext {
            throw UnsupportedOperationException(
                "The upsert-returning statement is not supported by \"${javaClass.name}\""
            )
        }

        fun appendId(): UpsertContext
    }

    fun renderLPad(
        builder: AbstractSqlBuilder<*>,
        currentPrecedence: Int,
        expression: Ast,
        length: Ast,
        padString: Ast
    ) {
        builder.sql("lpad(")
            .ast(expression, currentPrecedence)
            .sql(", ")
            .ast(length, currentPrecedence)
            .sql(", ")
            .ast(padString, currentPrecedence)
            .sql(")")
    }

    fun renderRPad(
        builder: AbstractSqlBuilder<*>,
        currentPrecedence: Int,
        expression: Ast,
        length: Ast,
        padString: Ast
    ) {
        builder.sql("rpad(")
            .ast(expression, currentPrecedence)
            .sql(", ")
            .ast(length, currentPrecedence)
            .sql(", ")
            .ast(padString, currentPrecedence)
            .sql(")")
    }

    fun renderPosition(
        builder: AbstractSqlBuilder<*>,
        currentPrecedence: Int,
        subStrAst: Ast,
        expressionAst: Ast,
        startAst: Ast?
    ) {
        if (startAst != null) {
            throw IllegalArgumentException(
                "The dialect \"${javaClass.name}\" does not support the third `start` parameter of `position`"
            )
        }
        builder.sql("position(")
            .ast(subStrAst, currentPrecedence)
            .sql(" in ")
            .ast(expressionAst, currentPrecedence)
            .sql(")")
    }

    fun renderLeft(
        builder: AbstractSqlBuilder<*>,
        currentPrecedence: Int,
        expressionAst: Ast,
        lengthAst: Ast
    ) {
        builder.sql("left(")
            .ast(expressionAst, currentPrecedence)
            .sql(", ")
            .ast(lengthAst, currentPrecedence)
            .sql(")")
    }

    fun renderRight(
        builder: AbstractSqlBuilder<*>,
        currentPrecedence: Int,
        expressionAst: Ast,
        lengthAst: Ast
    ) {
        builder.sql("right(")
            .ast(expressionAst, currentPrecedence)
            .sql(", ")
            .ast(lengthAst, currentPrecedence)
            .sql(")")
    }

    fun renderSubString(
        builder: AbstractSqlBuilder<*>,
        currentPrecedence: Int,
        expressionAst: Ast,
        startAst: Ast,
        lengthAst: Ast?
    ) {
        builder.sql("substring(")
            .ast(expressionAst, currentPrecedence)
            .sql(", ")
            .ast(startAst, currentPrecedence)
        if (lengthAst != null) {
            builder.sql(", ")
                .ast(lengthAst, currentPrecedence)
        }
        builder.sql(")")
    }

    fun renderTimePlus(
        builder: AbstractSqlBuilder<*>,
        currentPrecedence: Int,
        expressionAst: Ast,
        valueAst: Ast,
        timeUnit: SqlTimeUnit
    ) {
        builder.sql("dateadd(")
        when (timeUnit) {
            SqlTimeUnit.NANOSECONDS,
            SqlTimeUnit.MICROSECONDS,
            SqlTimeUnit.MILLISECONDS -> builder.sql("millisecond, ")
            SqlTimeUnit.SECONDS -> builder.sql("second, ")
            SqlTimeUnit.MINUTES -> builder.sql("minute, ")
            SqlTimeUnit.HOURS -> builder.sql("hour, ")
            SqlTimeUnit.DAYS -> builder.sql("day, ")
            SqlTimeUnit.WEEKS -> builder.sql("week, ")
            SqlTimeUnit.MONTHS,
            SqlTimeUnit.QUARTERS -> builder.sql("month, ")
            SqlTimeUnit.YEARS,
            SqlTimeUnit.DECADES,
            SqlTimeUnit.CENTURIES -> builder.sql("year, ")
            else -> throw IllegalStateException(
                "Time plus/minus by unit \"$timeUnit\" is not supported by \"${this.javaClass.name}\""
            )
        }

        builder.ast(valueAst, 0)
        when (timeUnit) {
            SqlTimeUnit.NANOSECONDS -> builder.sql(" / 1000000")
            SqlTimeUnit.MICROSECONDS -> builder.sql(" / 1000")
            SqlTimeUnit.QUARTERS -> builder.sql(" * 3")
            SqlTimeUnit.DECADES -> builder.sql(" * 10")
            SqlTimeUnit.CENTURIES -> builder.sql(" * 100")
            else -> {}
        }
        builder.sql(", ")
        builder.ast(expressionAst, 0)
        builder.sql(")")
    }

    fun renderTimeDiff(
        builder: AbstractSqlBuilder<*>,
        currentPrecedence: Int,
        expressionAst: Ast,
        otherAst: Ast,
        timeUnit: SqlTimeUnit
    ) {
        builder
            .sql("(")
            .ast(expressionAst, ExpressionPrecedences.PLUS)
            .sql(" - ")
            .ast(otherAst, ExpressionPrecedences.PLUS)
            .sql(")")
        when (timeUnit) {
            SqlTimeUnit.NANOSECONDS -> builder.sql(" * 86400000000000")
            SqlTimeUnit.MICROSECONDS -> builder.sql(" * 86400000000")
            SqlTimeUnit.MILLISECONDS -> builder.sql(" * 86400000")
            SqlTimeUnit.SECONDS -> builder.sql(" * 86400")
            SqlTimeUnit.MINUTES -> builder.sql(" * 1440")
            SqlTimeUnit.HOURS -> builder.sql(" * 24")
            SqlTimeUnit.DAYS -> {}
            SqlTimeUnit.WEEKS -> builder.sql(" / 7")
            SqlTimeUnit.MONTHS -> builder.sql(" / 30.44")
            SqlTimeUnit.QUARTERS -> builder.sql(" / 91.31")
            SqlTimeUnit.YEARS -> builder.sql(" / 365.24")
            SqlTimeUnit.DECADES -> builder.sql(" / 3652.4")
            SqlTimeUnit.CENTURIES -> builder.sql(" / 36524")
            else -> {}
        }
    }

    @Throws(SQLException::class)
    fun getTimestamp(rs: ResultSet, col: Int): Timestamp? = rs.getTimestamp(col)

    fun renderForUpdate(builder: AbstractSqlBuilder<*>, forUpdate: ForUpdate)
}
