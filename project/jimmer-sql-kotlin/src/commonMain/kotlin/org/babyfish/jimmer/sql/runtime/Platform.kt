package org.babyfish.jimmer.sql.runtime

/** Platform-neutral connection handle. Concrete targets bind it to their database SPI. */
expect interface SqlConnection

/** Platform-neutral prepared statement handle. */
expect interface SqlPreparedStatement

/** Platform-neutral database exception. */
expect class SqlException : Exception
