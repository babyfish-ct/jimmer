package org.babyfish.jimmer.sql.kt.common

import org.babyfish.jimmer.sql.ast.mutation.QueryReason
import org.babyfish.jimmer.sql.runtime.ExecutionPurpose
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertSame

class ExecutionPurposeTest {

    @Test
    fun testConstants() {
        assertSame(ExecutionPurpose.QUERY, ExecutionPurpose.QUERY)
        assertEquals(ExecutionPurpose.Type.QUERY, ExecutionPurpose.QUERY.type)
        assertEquals(ExecutionPurpose.Type.UPDATE, ExecutionPurpose.UPDATE.type)
        assertEquals(ExecutionPurpose.Type.LOAD, ExecutionPurpose.LOAD.type)
        assertEquals(ExecutionPurpose.Type.EXPORT, ExecutionPurpose.EXPORT.type)
        assertEquals(ExecutionPurpose.Type.MUTATE, ExecutionPurpose.MUTATE.type)
        assertEquals(ExecutionPurpose.Type.EVICT, ExecutionPurpose.EVICT.type)
        assertEquals(
            listOf("QUERY", "UPDATE", "DELETE", "LOAD", "EXPORT", "MUTATE", "EVICT", "COMMAND"),
            ExecutionPurpose.Type.values().map { it.name }
        )
    }

    @Test
    fun testDeletePurpose() {
        val delete = ExecutionPurpose.delete(QueryReason.NONE)
        assertEquals(ExecutionPurpose.Type.COMMAND, delete.type)
        assertEquals(QueryReason.NONE, delete.queryReason)
        assertEquals("DELETE", delete.toString())
        assertEquals(delete, ExecutionPurpose.delete(QueryReason.NONE))
        assertEquals(delete.hashCode(), ExecutionPurpose.delete(QueryReason.NONE).hashCode())
        assertNotEquals(delete, ExecutionPurpose.delete(QueryReason.TRIGGER))
        val triggerDelete = ExecutionPurpose.delete(QueryReason.TRIGGER)
        assertEquals("DELETE(TRIGGER)", triggerDelete.toString())
        assertEquals(QueryReason.TRIGGER, triggerDelete.queryReason)
    }

    @Test
    fun testCommandPurpose() {
        val command = ExecutionPurpose.command(QueryReason.NONE)
        assertEquals(ExecutionPurpose.Type.COMMAND, command.type)
        assertEquals(QueryReason.NONE, command.queryReason)
        assertEquals("COMMAND", command.toString())
        assertEquals(command, ExecutionPurpose.command(QueryReason.NONE))
        assertEquals(command.hashCode(), ExecutionPurpose.command(QueryReason.NONE).hashCode())
        assertNotEquals(command, ExecutionPurpose.command(QueryReason.CHECKING))
        assertEquals("COMMAND(CHECKING)", ExecutionPurpose.command(QueryReason.CHECKING).toString())
    }
}
