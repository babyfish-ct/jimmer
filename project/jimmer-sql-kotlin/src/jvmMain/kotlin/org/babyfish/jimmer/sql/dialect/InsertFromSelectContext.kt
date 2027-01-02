package org.babyfish.jimmer.sql.dialect

import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder

/**
 * Semantic rendering context for a native insert/upsert-from-select statement.
 *
 * The dialect owns the SQL grammar. This context owns mutation metadata and
 * AST rendering, so dialect implementations do not depend on mutation internals.
 */
interface InsertFromSelectContext {

    fun getMode(): InsertFromSelectMode

    fun hasReturning(): Boolean

    fun hasUpdateAssignments(): Boolean

    fun hasUpdatePredicates(): Boolean

    /**
     * Whether key-based conflict detection is restricted to active rows by a
     * logical-delete predicate.
     */
    fun hasConflictPredicate(): Boolean

    /**
     * Whether every source expression used by the update branch can be
     * represented by the corresponding inserted column.
     */
    fun isUpdateExpressionAliasingSupported(): Boolean

    /**
     * Whether the update branch consists only of direct assignments from the
     * inserted values and has no update predicate.
     */
    fun isSimpleInsertedValueUpdate(): Boolean

    /**
     * Whether reacting to any unique-constraint conflict is equivalent to
     * reacting to the explicitly selected conflict target.
     */
    fun isConflictTargetUnambiguous(): Boolean

    /**
     * Whether the selected conflict target is safe for native conflict
     * detection when one or more of its properties are nullable.
     *
     * This is always `true` for a non-null conflict target. For a nullable key
     * it is true only when the model declares nulls to be not distinct and the
     * current dialect supports that conflict semantics.
     */
    fun isNullableConflictTargetSupported(): Boolean

    fun sql(sql: String): InsertFromSelectContext

    fun enter(type: AbstractSqlBuilder.ScopeType): InsertFromSelectContext

    fun separator(): InsertFromSelectContext

    fun leave(): InsertFromSelectContext

    fun appendTableName(): InsertFromSelectContext

    fun appendTargetAlias(): InsertFromSelectContext

    fun appendInsertColumns(): InsertFromSelectContext

    fun appendConflictColumns(): InsertFromSelectContext

    /**
     * Append the active-row predicate for a conditional logical-delete key.
     * When `targetAlias` is true, the target-table alias is rendered for
     * merge-style SQL; it is omitted in an `ON CONFLICT` target predicate.
     */
    fun appendConflictPredicate(targetAlias: Boolean): InsertFromSelectContext

    fun appendSourceSelect(): InsertFromSelectContext

    fun appendSourceTable(): InsertFromSelectContext

    fun appendConflictCondition(): InsertFromSelectContext

    fun appendInsertValues(): InsertFromSelectContext

    /**
     * Append update assignments. When `insertedValuePrefix` is non-null,
     * source expressions are replaced by the corresponding inserted column,
     * wrapped by the supplied prefix and suffix.
     */
    fun appendUpdateAssignments(
        targetAlias: Boolean,
        insertedValuePrefix: String?,
        insertedValueSuffix: String?
    ): InsertFromSelectContext

    fun appendFakeUpdateAssignment(
        leftTargetAlias: Boolean,
        rightTargetAlias: Boolean
    ): InsertFromSelectContext

    fun appendUpdatePredicates(
        insertedValuePrefix: String?,
        insertedValueSuffix: String?
    ): InsertFromSelectContext

    fun appendReturning(): InsertFromSelectContext
}
