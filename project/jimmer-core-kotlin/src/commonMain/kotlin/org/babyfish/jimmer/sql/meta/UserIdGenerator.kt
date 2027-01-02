package org.babyfish.jimmer.sql.meta

import org.babyfish.jimmer.compat.PlatformClass

/**
 * Generates an entity id in application code, without waiting for an insert result.
 *
 * Save commands can use this generator with native upsert when the dialect and
 * other save options allow it. Matching by key is chosen before generation:
 * a generated id is used only by the insert arm and never replaces the id of a matched row.
 */
interface UserIdGenerator<T> : IdGenerator {

    /**
     * Creates an id for a potential new row of the specified entity type.
     *
     * This method can be called even when upsert ultimately matches an existing row
     * or rejects the insert. The generated value is then unused; calling this method
     * does not imply that a row will be inserted.
     *
     * @param entityType The entity type being saved
     * @return A new, non-null id
     */
    fun generate(entityType: PlatformClass<*>?): T

    class None : UserIdGenerator<Any> {

        override fun generate(entityType: PlatformClass<*>?): Any {
            throw UnsupportedOperationException()
        }
    }
}
