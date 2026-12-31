package org.babyfish.jimmer.sql

/**
 * Configuration for many-to-one (or one-to-one) associations directly based on foreign keys.
 *
 * In the following two cases, the parent object will disassociate from the child objects:
 *
 * - When the parent object is deleted (either physically or logically)
 * - When the user overrides the parent object using a save command,
 *   the collection of child objects in the saved data structure is specified,
 *   but does not contain some child objects that already exist in the database,
 *   the existing child objects will be deleted (either physically or logically).
 *   In this case, each child object will dissociate the grandchild objects.
 */
enum class DissociateAction {

    /**
     * The default option, it is equivalent to [LAX] or [CHECK]
     * according to the global configuration `jimmer.default-dissociate-action-checking`
     */
    NONE,

    /**
     * Do nothing, or let database execute the cascade delete.
     *
     * For physical deletion, if the foreign key constraint exists, `on delete cascade` is required.
     *
     * This argument can be used to config the database-level cascade deletion for foreign key in entity table,
     * for foreign key in middle table, please view [JoinTable.cascadeDeletedBySource] and
     * [JoinTable.cascadeDeletedByTarget].
     */
    LAX,

    /**
     * If the deleted parent object has some child objects,
     * throw an exception to prevent the operation.
     */
    CHECK,

    /**
     * If the deleted parent object has some child objects,
     * clear foreign key of child objects.
     */
    SET_NULL,

    /**
     * For physical deletion, if the deleted parent object has
     * some child objects, physically delete child objects too.
     *
     * For logical deletion, if the deleted parent object has
     * some child objects, logically delete child objects too.
     *
     * Notes: If you hope the child objects should be deleted by
     * database through "on delete cascade" option of foreign key of
     * constraint, please don't let ORM to delete them and [LAX]
     * should be used.
     */
    DELETE
}
