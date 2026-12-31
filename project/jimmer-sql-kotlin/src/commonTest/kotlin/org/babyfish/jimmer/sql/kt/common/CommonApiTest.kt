package org.babyfish.jimmer.sql.kt.common

import org.babyfish.jimmer.sql.ast.LikeMode
import org.babyfish.jimmer.sql.ast.TypeMatchMode
import org.babyfish.jimmer.sql.ast.impl.ExpressionPrecedences
import org.babyfish.jimmer.sql.ast.impl.mutation.DisconnectingType
import org.babyfish.jimmer.sql.ast.mutation.AssociatedSaveMode
import org.babyfish.jimmer.sql.ast.mutation.DeleteMode
import org.babyfish.jimmer.sql.ast.mutation.MutationResultItem
import org.babyfish.jimmer.sql.ast.mutation.QueryReason
import org.babyfish.jimmer.sql.ast.mutation.VersionMode
import org.babyfish.jimmer.sql.ast.query.LockMode
import org.babyfish.jimmer.sql.ast.table.spi.BaseTableSelectionKind
import org.babyfish.jimmer.sql.ast.TypeMatchMode.POLYMORPHIC
import org.babyfish.jimmer.sql.event.TriggerType
import org.babyfish.jimmer.sql.exception.EmptyResultException
import org.babyfish.jimmer.sql.exception.ExecutionException
import org.babyfish.jimmer.sql.exception.IllegalResultsException
import org.babyfish.jimmer.sql.exception.SerializationException
import org.babyfish.jimmer.sql.exception.TooManyResultsException
import org.babyfish.jimmer.sql.fetcher.RecursionStrategy
import org.babyfish.jimmer.sql.fetcher.compiler.FetcherCompileException
import org.babyfish.jimmer.sql.kt.ast.KJdbcOptionsDsl
import org.babyfish.jimmer.sql.kt.ast.mutation.KDeleteCommandDsl
import org.babyfish.jimmer.sql.kt.ast.table.KPropsLike
import org.babyfish.jimmer.sql.kt.ast.table.KRecursiveRef
import org.babyfish.jimmer.sql.runtime.DatabaseValidationMode
import org.babyfish.jimmer.sql.runtime.IdOnlyTargetCheckingLevel
import org.babyfish.jimmer.sql.runtime.LogicalDeletedBehavior
import org.babyfish.jimmer.sql.runtime.ParameterIndex
import org.babyfish.jimmer.sql.runtime.TableUsedState
import org.babyfish.jimmer.sql.transaction.Propagation
import org.babyfish.jimmer.sql.transaction.TargetAnnotation
import org.babyfish.jimmer.sql.DissociateAction
import org.babyfish.jimmer.sql.ast.SqlConfigurable
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.test.assertFailsWith

class CommonApiTest {

    @Test
    fun testEnumContracts() {
        assertTrue(LikeMode.EXACT.isStartExact())
        assertTrue(LikeMode.EXACT.isEndExact())
        assertFalse(LikeMode.START.isEndExact())
        assertTrue(LikeMode.END.isEndExact())
        assertFalse(LikeMode.ANYWHERE.isStartExact())
        assertFalse(LikeMode.ANYWHERE.isEndExact())

        assertEquals(setOf("AUTO", "EXACT", "POLYMORPHIC"), TypeMatchMode.values().map { it.name }.toSet())
        assertEquals(POLYMORPHIC, TypeMatchMode.valueOf("POLYMORPHIC"))

        assertEquals(true, LockMode.SHARE.isShared)
        assertEquals(false, LockMode.UPDATE.isShared)
        assertEquals(true, LockMode.PG_KEY_SHARE.isPostgresOnly)
        assertEquals(false, LockMode.SHARE.isPostgresOnly)

        assertEquals(true, BaseTableSelectionKind.NON_NULL_TABLE.isTable)
        assertEquals(false, BaseTableSelectionKind.NON_NULL_TABLE.isNullable)
        assertEquals(false, BaseTableSelectionKind.NULLABLE_EXPRESSION.isTable)
        assertEquals(true, BaseTableSelectionKind.NULLABLE_EXPRESSION.isNullable)

        assertTrue(DisconnectingType.LOGICAL_DELETE.isDelete())
        assertTrue(DisconnectingType.PHYSICAL_DELETE.isDelete())
        assertFalse(DisconnectingType.CHECKING.isDelete())
        assertFalse(DisconnectingType.SET_NULL.isDelete())
    }

    @Test
    fun testMutationAndQueryReasonEnums() {
        assertEquals(
            listOf("OPTIMISTIC_LOCK", "ASSIGNMENT"),
            VersionMode.values().map { it.name }
        )
        assertEquals(
            listOf("AUTO", "LOGICAL", "PHYSICAL"),
            DeleteMode.values().map { it.name }
        )
        assertEquals(
            listOf("REPLACE", "MERGE", "APPEND", "APPEND_IF_ABSENT", "UPDATE", "VIOLENTLY_REPLACE"),
            AssociatedSaveMode.values().map { it.name }
        )
        assertTrue(QueryReason.TRIGGER in QueryReason.values())
        assertTrue(QueryReason.UPSERT_NOT_SUPPORTED in QueryReason.values())
        assertTrue(QueryReason.TOO_DEEP in QueryReason.values())
        assertTrue(QueryReason.TARGET_NOT_TRANSFERABLE in QueryReason.values())
        assertTrue(QueryReason.KEY_UNIQUE_CONSTRAINT_REQUIRED in QueryReason.values())
        assertTrue(QueryReason.INTERCEPTOR in QueryReason.values())
        assertTrue(QueryReason.CHECKING in QueryReason.values())
        assertTrue(QueryReason.CANNOT_DELETE_DIRECTLY in QueryReason.values())
    }

    @Test
    fun testRuntimeAndTransactionEnums() {
        assertEquals(listOf("NONE", "WARNING", "ERROR"), DatabaseValidationMode.values().map { it.name })
        assertEquals(listOf("NONE", "FAKE", "ALL"), IdOnlyTargetCheckingLevel.values().map { it.name })
        assertEquals(listOf("DEFAULT", "IGNORED", "REVERSED"), LogicalDeletedBehavior.values().map { it.name })
        assertEquals(listOf("NONE", "ID_ONLY", "USED"), TableUsedState.values().map { it.name })
        assertEquals(
            listOf("REQUIRED", "REQUIRES_NEW", "SUPPORTS", "NOT_SUPPORTED", "NEVER", "MANDATORY"),
            Propagation.values().map { it.name }
        )
        assertTrue(TriggerType.BINLOG_ONLY in TriggerType.values())
        assertTrue(TriggerType.TRANSACTION_ONLY in TriggerType.values())
        assertTrue(TriggerType.BOTH in TriggerType.values())
    }

    @Test
    fun testMutationResultItemDefaults() {
        val item = object : MutationResultItem<String> {
            override val originalEntity: String = "original"
            override val modifiedEntity: String = "modified"
        }
        assertTrue(item.isAccepted)
        assertTrue(item.isModified)

        val unchanged = object : MutationResultItem<String> {
            override val originalEntity: String = "same"
            override val modifiedEntity: String = originalEntity
        }
        assertTrue(unchanged.isAccepted)
        assertFalse(unchanged.isModified)
    }

    @Test
    fun testParameterIndexAndPrecedenceConstants() {
        val index = ParameterIndex()
        assertEquals(1, index.get())
        assertEquals(2, index.get())
        assertEquals(3, index.get())

        assertEquals(2, ExpressionPrecedences.TIMES)
        assertEquals(3, ExpressionPrecedences.PLUS)
        assertEquals(4, ExpressionPrecedences.COMPARISON)
        assertEquals(5, ExpressionPrecedences.NOT)
        assertEquals(6, ExpressionPrecedences.AND)
        assertEquals(7, ExpressionPrecedences.OR)
    }

    @Test
    fun testRecursionStrategy() {
        val strategy = RecursionStrategy<String> { args -> args.depth < 2 }
        assertTrue(strategy.isRecursive(RecursionStrategy.Args("root", 1)))
        assertFalse(strategy.isRecursive(RecursionStrategy.Args("root", 2)))
        assertEquals("Args{entity=root, depth=1}", RecursionStrategy.Args("root", 1).toString())
    }

    @Test
    fun testExceptionTypes() {
        val empty = assertFailsWith<EmptyResultException> { throw EmptyResultException() }
        assertTrue(empty is IllegalResultsException)
        assertEquals("The result set is empty", empty.message)

        val tooMany = assertFailsWith<TooManyResultsException> { throw TooManyResultsException() }
        assertTrue(tooMany is IllegalResultsException)
        assertEquals("Too many results", tooMany.message)

        val execution = ExecutionException("failed")
        assertEquals("failed", execution.message)
        val cause = IllegalStateException("root")
        assertEquals(cause, ExecutionException("failed", cause).cause)

        assertEquals(cause, SerializationException(cause).cause)

        val fetcherException = FetcherCompileException("bad token", 12, 7)
        assertEquals(12, fetcherException.line)
        assertEquals(7, fetcherException.charPositionInLine)
        assertTrue(fetcherException.message!!.contains("line: 12"))
        assertTrue(fetcherException.message!!.contains("position: 7"))
        assertTrue(fetcherException.message!!.contains("bad token"))
    }

    @Test
    fun testJdbcOptionsDsl() {
        val target = RecordingJdbcConfigurable()
        val dsl = KJdbcOptionsDsl(target)
        dsl.fetchSize = 100
        dsl.queryTimeout = 30
        dsl.apply()
        assertEquals(100, target.fetchSize)
        assertEquals(30, target.queryTimeout)
    }

    @Test
    fun testDeleteCommandDslSurface() {
        val dsl = RecordingDeleteCommandDsl()
        dsl.setMode(DeleteMode.LOGICAL)
        dsl.setTypeMatchMode(TypeMatchMode.EXACT)
        dsl.setDumbBatchAcceptable(true)
        dsl.setTransactionRequired(false)
        assertEquals(DeleteMode.LOGICAL, dsl.recordedMode)
        assertEquals(TypeMatchMode.EXACT, dsl.recordedTypeMatchMode)
        assertEquals(true, dsl.dumbBatchAcceptable)
        assertEquals(false, dsl.transactionRequired)
    }

    @Test
    fun testAnnotationsAndMarkerInterfaces() {
        @TargetAnnotation(Deprecated::class)
        class AnnotatedType
        assertNotNull(AnnotatedType::class)
        assertNotNull(KPropsLike::class)
        assertNotNull(KRecursiveRef::class)
        assertNotNull(DissociateAction::class)
    }

    private class RecordingJdbcConfigurable : SqlConfigurable<RecordingJdbcConfigurable> {
        var fetchSize: Int? = null
        var queryTimeout: Int? = null
        override fun jdbcFetchSize(fetchSize: Int?): RecordingJdbcConfigurable = apply {
            this.fetchSize = fetchSize
        }
        override fun jdbcQueryTimeout(queryTimeout: Int?): RecordingJdbcConfigurable = apply {
            this.queryTimeout = queryTimeout
        }
    }

    private class RecordingDeleteCommandDsl : KDeleteCommandDsl {
        var recordedMode: DeleteMode? = null
        var recordedTypeMatchMode: TypeMatchMode? = null
        var dumbBatchAcceptable: Boolean? = null
        var transactionRequired: Boolean? = null
        override fun setMode(mode: DeleteMode) { recordedMode = mode }
        override fun setTypeMatchMode(mode: TypeMatchMode) { recordedTypeMatchMode = mode }
        override fun setDissociateAction(prop: kotlin.reflect.KProperty1<*, *>, action: DissociateAction) {}
        override fun setDumbBatchAcceptable(acceptable: Boolean) { dumbBatchAcceptable = acceptable }
        override fun setTransactionRequired(required: Boolean) { transactionRequired = required }
    }
}
