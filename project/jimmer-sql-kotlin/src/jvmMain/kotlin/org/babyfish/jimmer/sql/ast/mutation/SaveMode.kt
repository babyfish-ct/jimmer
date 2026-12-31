package org.babyfish.jimmer.sql.ast.mutation

import org.babyfish.jimmer.sql.exception.SaveException

/**
 * Notes, this only affect root objects, not associated objects
 *
 * To control associated objects, please view [AssociatedSaveMode]
 *
 * @see AssociatedSaveMode
 */
enum class SaveMode {

    /**
     * Insert or update the aggregate-root object(s).
     *
     * - If it's possible to use low-level database upsert
     *   capabilities, the corresponding SQL will be generated.
     * - Otherwise, Jimmer will first execute a select
     *   statement and decide whether the subsequent operation
     *   should be an insert or update based on the query results.
     *   In this case, the `purpose` field of the
     *   corresponding SQL statement in the SQL log will
     *   provide the query reason. Users can refer to
     *   [QueryReason]
     *   to understand what happened, in an effort to
     *   optimize to the former situation.
     *
     * When a native upsert needs to return an existing row's id or other result fields,
     * it can use a technical update such as `SET column = column`, even if there are
     * no property values to update. This also applies to objects containing only keys and
     * associations: Jimmer can need the existing id to save their associations, without an
     * explicit returning request. An empty set of update assignments does not change this
     * mode into [INSERT_IF_ABSENT] or require a preliminary select.
     *
     * The technical update allows conflict resolution and retrieval of the existing row
     * in one atomic database statement. It is still an SQL update and can contribute to
     * affected-row counts and invoke database update triggers. It does not make saving the
     * entire object graph a single atomic statement.
     */
    UPSERT,

    INSERT_ONLY,

    /**
     * Insert the aggregate-root object(s) if absent, without updating conflicting rows.
     *
     * A conflicting root row is not accepted: [MutationResultItem.isAccepted]
     * is `false`. Requesting result fields does not return the existing row for such
     * an item; the caller can query it separately if needed. Conflict resolution and that
     * subsequent query are separate database statements.
     */
    INSERT_IF_ABSENT,

    UPDATE_ONLY,

    /**
     * This mode is basically the same as
     * [UPSERT],
     * but it handles wild objects differently.
     *
     * A wild object is an object with neither
     * [org.babyfish.jimmer.sql.Id] nor
     * [org.babyfish.jimmer.sql.Key].
     * The difference between this mode and the
     * [UPSERT] mode is as follows:
     *
     * - `UPSERT`: Considers wild
     *   objects illegal, throws
     *   [SaveException.NeitherIdNorKey]
     * - `NON_IDEMPOTENT_UPSERT`:
     *   Ignores the risk of breaking idempotency
     *   and unconditionally inserts wild objects.
     *
     * This mode is actually similar to the
     * `saveOrUpdate` in other frameworks,
     * so most developers are very familiar with it.
     * However, Jimmer does not recommend this mode
     * because it is really not a good idea.
     */
    NON_IDEMPOTENT_UPSERT
}
