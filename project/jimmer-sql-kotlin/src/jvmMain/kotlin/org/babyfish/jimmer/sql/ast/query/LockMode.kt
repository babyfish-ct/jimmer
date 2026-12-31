package org.babyfish.jimmer.sql.ast.query

enum class LockMode(
    private val shared: Boolean,
    private val postgresOnly: Boolean
) {
    /**
     * - SQLServer: WITH (UPDLOCK)
     * - Other database: FOR UPDATE
     */
    UPDATE(false, false),

    /**
     * - Postgres: FOR SHARE
     * - MySQL: LOCK IN SHARE MODE
     */
    SHARE(true, false),

    /**
     * Postgres only, `for no key update`
     */
    PG_NO_KEY_UPDATE(false, true),

    /**
     * Postgres only, `for key share`
     */
    PG_KEY_SHARE(true, true);

    val isShared: Boolean
        get() = shared

    val isPostgresOnly: Boolean
        get() = postgresOnly
}
