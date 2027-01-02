package org.babyfish.jimmer.sql.dialect

import org.babyfish.jimmer.sql.ast.impl.query.ForUpdate
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import org.babyfish.jimmer.sql.ast.query.LockMode
import org.babyfish.jimmer.sql.ast.query.LockWait
import java.util.function.IntSupplier

/**
 * MariaDB supports MySQL-style upserts and InnoDB cache tables.
 * Shared locking reads use `LOCK IN SHARE MODE`.
 */
open class MariaDbDialect(majorVersion: Int, minorVersion: Int) : MySqlDialect() {

    private val supportsLockTimeout: Boolean =
        majorVersion > 10 || (majorVersion == 10 && minorVersion >= 3)

    private val supportsSkipLocked: Boolean =
        majorVersion > 10 || (majorVersion == 10 && minorVersion >= 6)

    /** Use the locking syntax available across MariaDB versions. */
    constructor() : this(0, 0)

    override fun renderForUpdate(builder: AbstractSqlBuilder<*>, forUpdate: ForUpdate) {
        when (forUpdate.getLockMode()) {
            LockMode.UPDATE -> builder.sql(" for update")
            LockMode.SHARE -> builder.sql(" lock in share mode")
            else -> throw IllegalArgumentException("MariaDB does not support ${forUpdate.getLockMode()}")
        }
        val wait = forUpdate.getLockWait()
        if (wait === LockWait.DEFAULT) {
            return
        }
        if (wait === LockWait.NO_WAIT && supportsLockTimeout) {
            builder.sql(" nowait")
        } else if (wait is IntSupplier && supportsLockTimeout) {
            builder.sql(" wait ").sql(Integer.toString(wait.getAsInt()))
        } else if (wait === LockWait.SKIP_LOCKED && supportsSkipLocked) {
            builder.sql(" skip locked")
        } else {
            throw IllegalArgumentException("The configured MariaDB version does not support $wait")
        }
    }
}
