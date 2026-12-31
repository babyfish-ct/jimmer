package org.babyfish.jimmer.sql.runtime

enum class DatabaseValidationMode {

    /**
     * Default option, no automatic database validation is required.
     *
     * You need this configuration in the following two cases:
     * - You do not want to validate the database.
     * - You want to manually validate the database for specific purposes,
     *   such as precisely controlling the timing of validation.
     *   *In this case, you need to manually call the `validateDatabase`
     *   method of the `sqlClient` object.*
     */
    NONE,

    /**
     * Automatically validate the database,
     * and if there are validation errors, throw an exception.
     */
    WARNING,

    /**
     * Automatically validate the database,
     * and if there are validation errors, print a warning.
     */
    ERROR
}
