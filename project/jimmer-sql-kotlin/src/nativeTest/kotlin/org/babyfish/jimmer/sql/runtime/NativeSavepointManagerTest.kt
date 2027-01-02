package org.babyfish.jimmer.sql.runtime

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertSame
import org.babyfish.jimmer.sql.db.DbConnection
import org.babyfish.jimmer.sql.db.DbPreparedStatement
import org.babyfish.jimmer.sql.db.DbSavepoint
import org.babyfish.jimmer.sql.db.DbStatement
import org.babyfish.jimmer.sql.exception.ExecutionException

private object SavepointFakeCli : SqlClientImplementor

private class SavepointFakeConnection : DbConnection {
    var autoCommit = false
    var savepoint: DbSavepoint? = object : DbSavepoint {}
    var rolledBackTo: DbSavepoint? = null
    var released: DbSavepoint? = null
    var failSet = false
    override fun createStatement(): DbStatement = error("unused")
    override fun prepareStatement(sql: String, generatedKeys: Boolean): DbPreparedStatement = error("unused")
    override fun commit() {}
    override fun rollback() {}
    override fun setAutoCommit(autoCommit: Boolean) { this.autoCommit = autoCommit }
    override fun getAutoCommit(): Boolean = autoCommit
    override fun isClosed(): Boolean = false
    override fun setSavepoint(): DbSavepoint? {
        if (failSet) throw IllegalStateException("boom")
        return savepoint
    }
    override fun rollback(savepoint: DbSavepoint) { rolledBackTo = savepoint }
    override fun releaseSavepoint(savepoint: DbSavepoint) { released = savepoint }
    override fun close() {}
}

class NativeSavepointManagerTest {
    @Test
    fun testSavepointLifecycle() {
        val connection = SavepointFakeConnection()
        connection.autoCommit = true
        assertNull(SavepointManager.setIfNeeded(connection, SavepointFakeCli))

        connection.autoCommit = false
        val savepoint = SavepointManager.setIfNeeded(connection, SavepointFakeCli)
        assertEquals(connection.savepoint, savepoint)
        SavepointManager.rollback(connection, savepoint)
        SavepointManager.release(connection, savepoint)
        assertSame(savepoint, connection.rolledBackTo)
        assertSame(savepoint, connection.released)

        connection.failSet = true
        assertFailsWith<ExecutionException> {
            SavepointManager.setIfNeeded(connection, SavepointFakeCli)
        }
        SavepointManager.rollback(connection, null)
        SavepointManager.release(connection, null)
    }
}
