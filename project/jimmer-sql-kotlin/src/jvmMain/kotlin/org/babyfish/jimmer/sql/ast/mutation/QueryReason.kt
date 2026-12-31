package org.babyfish.jimmer.sql.ast.mutation

/**
 * Jimmer's save command supports upsert operations and tries to leverage the
 * database's native upsert capabilities whenever possible,
 * rather than executing an additional select statement to determine whether
 * the subsequent operation should be an insert or update.
 *
 * However, the database's native upsert capability is not suitable for
 * all situations. When necessary, Jimmer may still execute a select statement
 * within the save command. When this occurs, this enumeration can inform
 * users why this is happening.
 *
 * In addition to the save command, delete commands and delete statements
 * may also need to execute some select statements in certain scenarios.
 * This enumeration includes these cases as well.
 */
enum class QueryReason {

    NONE,

    /**
     * In-transaction trigger is enabled, meaning Jimmer's trigger type is set to
     * `TRANSACTION_ONLY` or `BOTH`.
     *
     * This mechanism is highly similar to
     * [AT mode of Apache Seata](https://github.com/apache/incubator-seata),
     * where an additional select statement is executed before modifying the data to get
     * the old values, simulating database trigger-like functionality before the transaction
     * is committed.
     *
     * No handling is required for this situation, as this is precisely what you need.
     */
    TRIGGER,

    /**
     * The entity type being operated on has been applied with a DraftInterceptor to
     * facilitate data adjustment before being saved to the database.
     *
     * The DraftInterceptor's functionality is relatively powerful, capable of
     * informing developers whether an object is about to be saved or modified.
     * At this point, the database has not been modified, so a select statement
     * must be used to determine whether the subsequent operation is an insert
     * or update and to notify the user.
     *
     * If you don't want this behavior, you can use a `DraftPreProcessor` instead.
     * Its functionality is similar to `DraftInterceptor` but relatively weaker,
     * not distinguishing between insert and update scenarios, thus avoiding
     * this issue.
     */
    INTERCEPTOR,

    /**
     * Associated objects with only [org.babyfish.jimmer.sql.Id] properties
     * are not cascade-saved and merely serve as dependencies for the current entity.
     *
     * However, users can choose to validate whether these id-only associated
     * objects represent valid data before saving the current object. This is
     * particularly useful for [org.babyfish.jimmer.sql.ForeignKeyType.FAKE]
     * foreign keys.
     */
    CHECKING,

    /**
     * Jimmer will delete objects in any of the following situations:
     *
     * - Direct use of the delete command
     * - Direct use of a delete statement, but upon discovering that the
     *   object being deleted has child objects and the user requires Jimmer
     *   to handle these child objects, the delete statement is converted into
     *   a delete command
     * - Using a save command, but Jimmer determines that the current object
     *   has discarded some associated objects, requiring dissociation
     *   operations for these no longer needed associated objects, and the
     *   corresponding dissociation operation is configured for deletion
     *
     * To delete an object, one must consider that it may have child objects,
     * which need to be deleted first. However, child objects can have even deeper
     * child objects, creating an infinite recursion problem.
     *
     * Although Jimmer handles the deleted object tree according to a
     * fixed depth (set through the global configuration
     * `jimmer.max-mutation-join-depth`, default is 2), this fixed depth is
     * not infinite, when the object tree might have a greater depth,
     * select statements must be used to recursively delete the object tree.
     */
    TOO_DEEP,

    /**
     * When save data structure,
     * Jimmer can recursively delete subtrees that are no longer needed,
     * which will cause the deleted table to same with the table in the self-query.
     *
     * However, this operation is not supported in some databases,
     * such as MySQL, please view [here](https://stackoverflow.com/questions/45494/mysql-error-1093-cant-specify-target-table-for-update-in-from-clause)
     * to know more
     */
    CANNOT_MUTATE_TABLE_OF_SUB_QUERY,

    /**
     * Sometimes, Jimmer requires multi-column in expression, i.e.,
     * ```
     * where (C1, C2, ...Cn) in (
     *     (V11, V12, ... V1n),
     *     (V21, V22, ... V2n),
     *     ...
     *     (Vm1, Vm2, ... Vmn)
     * )
     * ```
     * However, the current database does not support multi-column in,
     * for example: org.babyfish.jimmer.sql.dialect.SqlServerDialect
     */
    TUPLE_IS_UNSUPPORTED,

    /**
     * If the associated property is
     * [org.babyfish.jimmer.sql.OneToMany] association
     * or an inverse [org.babyfish.jimmer.sql.OneToOne]
     * (Inverse means `mappedBy` is specified,
     * eg: `@OneToOne(mappedBy="...")`) association, then
     * the associated objects are child objects of the current object.
     *
     * This cascading save behavior poses a business-level risk:
     * assuming some child objects may already belong to other parent
     * objects, the save command would snatch them away, making them
     * become child objects of the current entity.
     *
     * By default, Jimmer adopts a very conservative approach,
     * executing a select query to ensure this child object contention
     * does not occur.
     *
     * If you believe this is not an issue and do not want to execute
     * additional select queries for this purpose, you can disable this
     * behavior. There are two ways to do this:
     *
     * 1. Configuration at the current save command level:
     *    ```
     *    sqlClient.saveCommand(entity)
     *         .setTargetTransferMode(
     *             TreeNodeProps.CHILD_NODES,
     *             TargetTransferMode.ALLOWED
     *         )
     *    ```
     *    or
     *    ```
     *    sqlClient.saveCommand(entity)
     *         .setTargetTransferModeAll(
     *             TargetTransferMode.ALLOWED
     *         )
     *    ```
     * 2. Global configuration:
     *    - Not using jimmer spring starter:
     *      ```
     *      JSqlClient sqlClient = JSqlClient
     *           .newBuilder()
     *           .setTargetTransferable(true)
     *           .build()
     *      ```
     *    - Using jimmer spring starter: Set the global configuration
     *      `jimmer.target-transferable` to true
     *
     * Note: If both the current save command level configuration and the global configuration exist simultaneously, the former takes precedence.
     */
    TARGET_NOT_TRANSFERABLE,

    /**
     * The current database does not support upsert operations,
     * or its upsert operation has not been integrated with Jimmer
     */
    UPSERT_NOT_SUPPORTED,

    /**
     * For some databases such as SqlLite, when using
     * database-level upsert(insert or update) operations,
     * if the object id is not specified, JDBC cannot
     * get the id allocated by the database.
     * Therefore, data-level upsert operations without
     * id should be abandoned.
     */
    NO_ID_UPSERT_NOT_SUPPORTED,

    /**
     * The current database does not support mixing optimistic locking
     * checks in upsert operations (so far, among the dialects implemented
     * in Jimmer, only Postgres supports this)
     */
    OPTIMISTIC_LOCK,

    /**
     * The update arm of an upsert has a selective predicate. The existing
     * row is locked before mutation so a predicate rejection performs no
     * update at all and cannot fire an update trigger.
     */
    UPDATE_WHERE,

    /**
     * The explicit conflict key must determine the matched row even though
     * an id is supplied for the insert arm.
     */
    EXPLICIT_CONFLICT_TARGET,

    /**
     * The current entity type being operated on is annotated with
     * [org.babyfish.jimmer.sql.KeyUniqueConstraint].
     *
     * Note that you shouldn't simply add this annotation just to
     * eliminate this query behavior. This annotation represents the
     * developer's promise to Jimmer that corresponding unique constraints
     * or unique indexes exist in the data.
     *
     * Taking unique constraints as an example
     * ```
     * alter table your_table
     *     add constraint uq_your_constraint
     *         unique(
     *             K1, K2, ... Kn,
     *             LD
     *         );
     * ```
     * Where `K1, K2, ... KN` represent the column set corresponding
     * to the entity's [org.babyfish.jimmer.sql.Key] columns;
     * `LD` represents the field corresponding to the
     * [org.babyfish.jimmer.sql.LogicalDeleted] column.
     *
     * If the entity supports logical deletion, it's recommended to
     * use a method that can well distinguish different versions of data
     * without introducing nullable long type values. For example
     * ```
     * @LogicalDeleted
     * long deletedMillis();
     * ```
     *
     * Note that middle tables specified by
     * [org.babyfish.jimmer.sql.JoinTable] don't have this
     * configuration, but they definitely need to establish primary keys
     * based on all columns (two required foreign keys, one optional
     * logical deletion column, one optional type discrimination column).
     */
    KEY_UNIQUE_CONSTRAINT_REQUIRED,

    /**
     * The current database is MySQL, if there save object does
     * not have [org.babyfish.jimmer.sql.Id] property,
     * Jimmer uses an `insert ... on duplicate update...`
     * statement based on key properties, for example
     *
     * ```
     * insert into your_table(NAME, EDITION, A, B, C)
     * values('X', 1, 'a', 'b', 'c')
     * on duplicate update
     * ID = last_inserted_id(ID),
     * A = VALUES(A), B = VALUES(B), C = VALUES(C)
     * ```
     *
     * When the inserted columns do not include the primary key,
     * MySQL will make judgments based on all non-primary key
     * unique constraint fields, which may be far more than the
     * definition of [java.security.Key] properties. and
     * [org.babyfish.jimmer.sql.LogicalDeleted] property
     *
     * If you want to eliminate queries, please configure
     * [org.babyfish.jimmer.sql.KeyUniqueConstraint.noMoreUniqueConstraints]
     * as true, promising that there are no other uniqueness constraints based
     * on columns other than those defined by
     * [org.babyfish.jimmer.sql.Key] properties and
     * [org.babyfish.jimmer.sql.LogicalDeleted] in the database.
     */
    NO_MORE_UNIQUE_CONSTRAINTS_REQUIRED,

    /**
     * When saving objects without id properties, Jimmer will
     * make the upsert statement determine whether existing data
     * exists in the database based on [org.babyfish.jimmer.sql.Key]
     * properties and [org.babyfish.jimmer.sql.LogicalDeleted] property.
     *
     * However, unlike id properties, key properties can be null.
     * In relational databases, null is not equal to anything,
     * including itself, which breaks uniqueness constraints.
     * So, when a key of the current data is null, it will have to
     * execute a select statement containing `is null` conditions
     * to make a judgment.
     *
     * Fortunately, some databases can configure the behavior of
     * null values in unique constraints, such as
     * ["Nulls not distinct" of Postgres](https://www.postgresql.org/about/featurematrix/detail/392/)
     *
     * If you have already set the uniqueness constraint based on
     * [org.babyfish.jimmer.sql.Key] properties and
     * [org.babyfish.jimmer.sql.LogicalDeleted] property in
     * the database to `nulls not distinct`, you can set
     * [org.babyfish.jimmer.sql.KeyUniqueConstraint.isNullNotDistinct] to true
     * to resolve this issue.
     *
     * Note: this problem cannot be resolved in the database
     * whose [org.babyfish.jimmer.sql.dialect.Dialect.isUpsertWithNullableKeySupported]
     * returns `true`, for example, postgres;
     * The configuration of [org.babyfish.jimmer.sql.KeyUniqueConstraint.isNullNotDistinct]
     * will always be ignored for other databases
     */
    NULL_NOT_DISTINCT_REQUIRED,

    /**
     * The current entity type uses [org.babyfish.jimmer.sql.KeyUniqueConstraint] and a boolean
     * logical-deleted property, but the current dialect cannot express
     * key-based upsert with the active logical-delete predicate.
     *
     * In this case, Jimmer executes an additional select statement instead
     * of silently changing the expected database uniqueness target.
     */
    LOGICAL_DELETED_CONFLICT_PREDICATE_UNSUPPORTED,

    /**
     * Attempting to save an object without
     * [org.babyfish.jimmer.sql.Id] property, but
     * the corresponding entity has not been configured
     * with identity generation strategy.
     *
     * If the [org.babyfish.jimmer.sql.Id] type is
     * integer, consider enabling identity increment in the
     * database and modifying the entity code as follows:
     *
     * ```
     * @Id
     * @GeneratedValue(strategy = GenerationType.IDENTITY)
     * long id();
     * ```
     */
    IDENTITY_GENERATOR_REQUIRED,

    /**
     * When the configuration `keyOnlyObjectAsReference`
     * of the association is allowed, the key-only object
     * will be ignored, the keys must be converted to ids
     * by extra select statement.
     */
    KEY_ONLY_AS_REFERENCE,

    /**
     * Direct use of a delete statement, but upon discovering that the
     * object being deleted has child objects and the user requires Jimmer
     * to handle these child objects, the delete statement is converted into
     * a delete command
     */
    CANNOT_DELETE_DIRECTLY,

    /**
     * When explicitly updating objects based on
     * [org.babyfish.jimmer.sql.Key] properties,
     * the objects being saved do not have any other properties that
     * need to be modified.
     * Simply querying the id data to populate the return result is sufficient.
     *
     * No handling is required for this situation.
     */
    GET_ID_WHEN_UPDATE_NOTHING,

    /**
     * When explicitly modifying objects based on
     * [org.babyfish.jimmer.sql.Key] properties, the underlying
     * database lacks the ability to return the ids of existing objects,
     * or this capability has not yet been integrated into Jimmer.
     */
    GET_ID_FOR_KEY_BASE_UPDATE,

    /**
     * When saving joined-inheritance derived type objects by
     * [org.babyfish.jimmer.sql.Key] properties without ids, the root
     * upsert may not return all ids required for writing joined type-branch rows.
     * Jimmer resolves those ids by key after the root upsert.
     */
    GET_ID_FOR_KEY_BASE_UPSERT,

    /**
     * When `typeChangeAllowed` is enabled for a joined inheritance
     * update/upsert, Jimmer reads root rows and their old discriminator values
     * before the guarded root mutation decides which rows are accepted.
     */
    RESOLVE_OLD_TYPE_FOR_CHANGE,

    /**
     * When deleting an inheritance entity exactly, Jimmer may need to clean up
     * associations or joined type branch tables before the root row delete.
     *
     * In this case, Jimmer first resolves the root ids accepted by the
     * requested discriminator predicate. If the requested id belongs to a
     * different type, downstream cleanup is skipped and the delete result is
     * simply not modified. This is a resolve query, not a hidden lock. If
     * serialized delete semantics are required, applications should explicitly
     * lock the target rows or use database cascade.
     */
    RESOLVE_ACCEPTED_INHERITANCE_DELETE_TARGETS,

    /**
     * Saving some objects without Ids using the
     * INSERT_IF_ABSENT/APPEND_IF_ABSENT mode,
     * may result in some objects still lacking an
     * id property after being saved. However, the
     * subsequent saving of associated objects
     * relies on these ids, which can prevent the
     * save command from completing successfully.
     *
     * To address this issue, Jimmer will query
     * the ids for these objects when necessary to
     * ensure that subsequent save operations can
     * proceed.
     */
    GET_ID_FOR_PRE_SAVED_ENTITIES,

    /**
     * After executing SQL insert or update, an exception
     * occurred that violates database constraints.
     * Investigate whether the cause is one of the following:
     *
     * - Was the uniqueness of the id violated? If so, throw
     *   [org.babyfish.jimmer.sql.exception.SaveException.NotUnique].
     * - Was the uniqueness of the key violated? If so, throw
     *   [org.babyfish.jimmer.sql.exception.SaveException.NotUnique].
     * - Does the associated object referenced by the real
     *   foreign key exist? If not, throw
     *   [org.babyfish.jimmer.sql.exception.SaveException.IllegalTargetId].
     *
     * You don't need to handle this situation in any way,
     * as the error has already become a fact.
     *
     * @see org.babyfish.jimmer.sql.runtime.ExceptionTranslator
     */
    INVESTIGATE_CONSTRAINT_VIOLATION_ERROR,

    /**
     * The fetcher or viewType of save command
     * is specified and Jimmer cannot optimize
     * it without query database again.
     */
    FETCHER
}
