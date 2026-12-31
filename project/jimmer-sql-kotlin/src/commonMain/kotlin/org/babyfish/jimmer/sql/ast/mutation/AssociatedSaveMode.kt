package org.babyfish.jimmer.sql.ast.mutation

/**
 * If the current entity object has associated objects,
 * and these associated objects have properties beyond just an id,
 * then these associated objects will also be automatically saved.
 *
 * The associations of an entity object can be divided into two types:
 * - Associations based on foreign keys. These associated objects are saved before the current object.
 * - Associations not based on foreign keys (such as associations based on intermediate tables,
 *   one-to-many associations). These associated objects are saved after the current object.
 *
 * This enumeration specifies how to cascade save the second type of associations.
 *
 * @see SaveMode
 */
enum class AssociatedSaveMode {

    /**
     * On the basis of [MERGE], perform dissociation processing for
     * associated objects that are no longer needed by the current entity.
     *
     * Note that this mode requires the associated object to have either an
     * [org.babyfish.jimmer.sql.Id] or [org.babyfish.jimmer.sql.Key] properties
     * otherwise an error will be reported.
     */
    REPLACE,

    /**
     * If the associated object exists, update it; otherwise, insert it.
     *
     * Like [SaveMode.UPSERT], a native upsert can use a technical update such as
     * `SET column = column` to return the existing id needed for associations,
     * even when no property values need updating and no result fields were explicitly
     * requested. This is still an SQL update, with the corresponding database side effects.
     *
     * Note that this mode requires the associated object to have either an
     * [org.babyfish.jimmer.sql.Id] or [org.babyfish.jimmer.sql.Key] properties
     * otherwise an error will be reported.
     */
    MERGE,

    /**
     * Unconditionally insert the associated object. If the associated object already exists,
     * repeated insertion will result in an error.
     */
    APPEND,

    /**
     * Insert the associated object if it is absent.
     * The operation will be ignored if the associated object already exists.
     *
     * An existing target's fields and dependent associations are not saved. Its id
     * can still be looked up to link it to an accepted owner when the ignored insert
     * does not return that id. Existing links of the owner are preserved; this mode
     * adds missing links rather than replacing the association.
     */
    APPEND_IF_ABSENT,

    /**
     * Unconditionally update the associated object. If the associated object doesn't already exist,
     * update will result in an error.
     */
    UPDATE,

    /**
     * It functions the same as [REPLACE],
     * but has lower usage requirements and lower performance.
     *
     * [REPLACE] uses the [org.babyfish.jimmer.sql.Id] or
     * [org.babyfish.jimmer.sql.Key] properties of the associated object to
     * cleverly compare the data structure in the database with the data structure
     * that the user is trying to save, finding the differences between the two.
     * It's similar to the `virtual DOM diff` in React in the web domain.
     *
     * The operation method is very simple, first clearing all old associated
     * objects (If the association is NOT parent based on foreign key,
     * because parent object(s) will NEVER be detached),
     * then reinserting new associated objects. The performance is not as good
     * as [REPLACE] and may even cause event storms when using triggers.
     * However, it can accept associated objects that have neither
     * [org.babyfish.jimmer.sql.Id] nor [org.babyfish.jimmer.sql.Key].
     *
     * Unless you really need to accept associated objects that have neither
     * [org.babyfish.jimmer.sql.Id] nor [org.babyfish.jimmer.sql.Key],
     * please do NOT use this mode.
     */
    VIOLENTLY_REPLACE
}
