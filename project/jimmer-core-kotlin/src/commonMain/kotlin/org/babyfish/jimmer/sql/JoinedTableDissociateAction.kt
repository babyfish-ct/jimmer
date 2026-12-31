package org.babyfish.jimmer.sql

/**
 * Physical delete dissociation action for [InheritanceType.JOINED]
 * inheritance type-branch tables.
 */
enum class JoinedTableDissociateAction {

    /**
     * Jimmer deletes joined type-branch table rows explicitly before deleting the root table row.
     *
     * This is the portable default because not every database/schema uses `ON DELETE CASCADE`.
     */
    DELETE,

    /**
     * Jimmer relies on database-level `ON DELETE CASCADE` from joined type-branch tables to the root table.
     *
     * This is the recommended action when the database and schema support it. It avoids extra delete
     * statements for joined type-branch tables and has the same semantic role as [DissociateAction.LAX]
     * has for association foreign keys.
     */
    LAX
}
