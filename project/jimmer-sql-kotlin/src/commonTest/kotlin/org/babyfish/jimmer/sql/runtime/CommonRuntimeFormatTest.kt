package org.babyfish.jimmer.sql.runtime

import org.babyfish.jimmer.kt.new
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.sql.ast.impl.query.ForUpdate
import org.babyfish.jimmer.sql.ast.query.LockMode
import org.babyfish.jimmer.sql.ast.query.LockWait
import org.babyfish.jimmer.sql.compat.PlatformClass
import org.babyfish.jimmer.sql.compat.PlatformObjects
import org.babyfish.jimmer.sql.compat.PlatformThreadLocal
import org.babyfish.jimmer.sql.compat.jCopyOnWriteList
import org.babyfish.jimmer.sql.compat.platformClassComponentType
import org.babyfish.jimmer.sql.compat.platformClassIsArray
import org.babyfish.jimmer.sql.compat.platformClassOf
import org.babyfish.jimmer.sql.compat.platformClassSimpleName
import org.babyfish.jimmer.sql.compat.immutableTypeOf
import org.babyfish.jimmer.sql.db.DbType
import org.babyfish.jimmer.sql.db.ParameterList
import org.babyfish.jimmer.sql.db.SqlCommand
import org.babyfish.jimmer.sql.db.SqlCommandBuilder
import org.babyfish.jimmer.sql.db.SqlFragment
import org.babyfish.jimmer.sql.db.SqlFormatter
import org.babyfish.jimmer.sql.db.SqlParameter
import org.babyfish.jimmer.sql.db.SqlPreviewResult
import org.babyfish.jimmer.sql.db.SqlRenderContext
import org.babyfish.jimmer.sql.dialect.DeleteJoin
import org.babyfish.jimmer.sql.dialect.UpdateJoin
import org.babyfish.jimmer.sql.kt.common.model.CommonSqlBook
import org.babyfish.jimmer.sql.kt.common.model.CommonSqlBookState
import org.babyfish.jimmer.sql.kt.common.model.CommonSqlBookStore
import org.babyfish.jimmer.sql.kt.common.model.by
import org.babyfish.jimmer.sql.runtime.DefaultDatabaseNamingStrategy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

private fun book(): CommonSqlBook = new(CommonSqlBook::class).by {
    bookId = 1L
    bookName = "book"
    bookEdition = 1
    bookDescription = "desc"
    bookState = CommonSqlBookState.ACTIVE
}

private fun store(): CommonSqlBookStore = new(CommonSqlBookStore::class).by {
    storeId = 2L
    storeName = "store"
}

private fun bookType(): ImmutableType = (book() as ImmutableSpi).__type()

private fun storeType(): ImmutableType = (store() as ImmutableSpi).__type()

private fun bookProp(name: String): ImmutableProp = bookType().getProp(name)

private class CustomNaming(lowercase: Boolean) : DefaultDatabaseNamingStrategy(lowercase) {
    override fun snake(text: String): String = "s_$text"
}

private object TestMicroServiceExchange : MicroServiceExchange {
    override fun findByIds(
        microServiceName: String,
        ids: Collection<*>,
        fetcher: org.babyfish.jimmer.sql.fetcher.Fetcher<*>
    ): List<ImmutableSpi> = emptyList()

    override fun findByAssociatedIds(
        microServiceName: String,
        prop: ImmutableProp,
        targetIds: Collection<*>,
        fetcher: org.babyfish.jimmer.sql.fetcher.Fetcher<*>
    ): List<org.babyfish.jimmer.sql.ast.tuple.Tuple2<Any?, ImmutableSpi>> = emptyList()
}

class CommonNamingTest {

    @Test
    fun testUpperDatabaseNamingStrategy() {
        val strategy = DefaultDatabaseNamingStrategy.UPPER_CASE
        assertEquals("COMMON_SQL_BOOK", strategy.tableName(bookType()))
        assertEquals("COMMON_SQL_BOOK_ID_SEQ", strategy.sequenceName(bookType()))
        assertEquals("BOOK_NAME", strategy.columnName(bookProp("bookName")))
        assertEquals("BOOK_EDITION", strategy.columnName(bookProp("bookEdition")))
        assertEquals("STORE_ID", strategy.foreignKeyColumnName(bookProp("store")))
    }

    @Test
    fun testLowerDatabaseNamingStrategy() {
        val strategy = DefaultDatabaseNamingStrategy.LOWER_CASE
        assertEquals("common_sql_book", strategy.tableName(bookType()))
        assertEquals("common_sql_book_id_seq", strategy.sequenceName(bookType()))
        assertEquals("book_name", strategy.columnName(bookProp("bookName")))
        assertEquals("store_id", strategy.foreignKeyColumnName(bookProp("store")))
    }

    @Test
    fun testMiddleTableNamingUpperAndLower() {
        val prop = bookProp("store")
        val upper = DefaultDatabaseNamingStrategy.UPPER_CASE
        assertEquals("COMMON_SQL_BOOK_COMMON_SQL_BOOK_STORE_MAPPING", upper.middleTableName(prop))
        assertEquals("COMMON_SQL_BOOK_ID", upper.middleTableBackRefColumnName(prop))
        assertEquals("COMMON_SQL_BOOK_STORE_ID", upper.middleTableTargetRefColumnName(prop))
        val lower = DefaultDatabaseNamingStrategy.LOWER_CASE
        assertEquals("common_sql_book_common_sql_book_store_mapping", lower.middleTableName(prop))
        assertEquals("common_sql_book_id", lower.middleTableBackRefColumnName(prop))
        assertEquals("common_sql_book_store_id", lower.middleTableTargetRefColumnName(prop))
    }

    @Test
    fun testCustomSnakeImplementation() {
        val naming = CustomNaming(true)
        assertEquals("s_CommonSqlBook", naming.tableName(bookType()))
        assertEquals("s_bookName", naming.columnName(bookProp("bookName")))
        assertEquals("s_store_id", naming.foreignKeyColumnName(bookProp("store")))
        assertEquals("s_CommonSqlBook_id_seq", naming.sequenceName(bookType()))
    }

    @Test
    fun testNamingStrategySingletonIdentity() {
        assertNotNull(DefaultDatabaseNamingStrategy.UPPER_CASE)
        assertNotNull(DefaultDatabaseNamingStrategy.LOWER_CASE)
        assertNotEquals(
            DefaultDatabaseNamingStrategy.UPPER_CASE.tableName(bookType()),
            DefaultDatabaseNamingStrategy.LOWER_CASE.tableName(bookType())
        )
    }
}

class CommonSqlFormatterExtraTest {

    @Test
    fun testFormatterSkipsQuestionMarksInsideQuotes() {
        val command = SqlCommand(
            """select '?' as a, "?" as b, `?` as c, 'it''s ?' as d from t where id = ? and name = ?""",
            listOf(SqlParameter(1, 1L), SqlParameter(2, "x"))
        )
        assertEquals(
            """select '?' as a, "?" as b, `?` as c, 'it''s ?' as d from t where id = 1 and name = 'x'""",
            SqlFormatter.format(command)
        )
    }

    @Test
    fun testFormatterHandlesDoubledQuotesAndUnterminatedQuote() {
        val command = SqlCommand("select 'a''b' where x = ?", listOf(SqlParameter(1, "v")))
        assertEquals("select 'a''b' where x = 'v'", SqlFormatter.format(command))
        assertEquals("select 'unterminated ?", SqlFormatter.format("select 'unterminated ?", emptyList()))
    }

    @Test
    fun testFormatterParameterTypes() {
        val command = SqlCommand(
            "select ?, ?, ?, ?, ?, ?, ?",
            listOf(
                SqlParameter(1, null),
                SqlParameter(2, true),
                SqlParameter(3, 42),
                SqlParameter(4, 'c'),
                SqlParameter(5, "O'Reilly"),
                SqlParameter(6, byteArrayOf(0, 15, -1)),
                SqlParameter(7, Any())
            )
        )
        val formatted = SqlFormatter.format(command)
        assertTrue(formatted.contains("null"))
        assertTrue(formatted.contains("true"))
        assertTrue(formatted.contains("42"))
        assertTrue(formatted.contains("'c'"))
        assertTrue(formatted.contains("'O''Reilly'"))
        assertTrue(formatted.contains("'0x000fff'"))
    }

    @Test
    fun testFormatterLeavesExtraAndMissingPlaceholders() {
        val command = SqlCommand("select ? + ?", listOf(SqlParameter(1, 10)))
        assertEquals("select 10 + ?", SqlFormatter.format(command))
        val noParams = SqlCommand("select ?")
        assertEquals("select ?", SqlFormatter.format(noParams))
    }

    @Test
    fun testFormatterPrettyAndNoParameters() {
        val command = SqlCommand("select a, b, c from t", emptyList())
        assertEquals("select a, b, c from t", SqlFormatter.format(command))
        assertEquals("select a,\n  b,\n  c from t", SqlFormatter.formatPretty(command))
        val pretty = SqlFormatter.formatPretty(SqlCommand("select a, b where x = ?", listOf(SqlParameter(1, 1))))
        assertEquals("select a,\n  b where x = 1", pretty)
    }

    @Test
    fun testParameterListContract() {
        assertTrue(ParameterList.EMPTY.isEmpty())
        assertEquals(0, ParameterList.EMPTY.size)
        assertEquals(ParameterList.EMPTY, ParameterList.of())
        assertSame(ParameterList.EMPTY, ParameterList.of(emptyList()))
        val p1 = SqlParameter(1, 1)
        val p2 = SqlParameter(2, 2)
        val list = ParameterList.of(p1)
        assertEquals(1, list.size)
        assertEquals(p1, list[0])
        assertEquals(listOf(p1), list.asList())
        assertEquals(listOf(p1), list.toList())
        val plus = list.plus(p2)
        assertEquals(listOf(p1, p2), plus.asList())
        assertEquals(plus.hashCode(), ParameterList.of(p1, p2).hashCode())
        assertEquals(ParameterList.of(p1, p2), list.plus(p2))
        assertEquals(listOf(p1).toString(), list.toString())
    }

    @Test
    fun testSqlFragmentAndPreviewResult() {
        val fragment = SqlFragment("id = ?", ParameterList.of(SqlParameter(1, 5L, DbType.LONG)))
        val command = fragment.toCommand()
        assertEquals("id = ?", command.sql)
        assertEquals(5L, command.parameters[0].value)
        assertEquals(DbType.LONG, command.parameters[0].type)
        val preview = SqlPreviewResult(command, "id = 5")
        assertEquals("id = ?", preview.sql)
        assertEquals(listOf(5L), preview.parameters.map { it.value })
        assertEquals("id = 5", preview.formattedSql)
        assertEquals(SqlCommand("select 1"), SqlFragment("select 1").toCommand())
    }

    @Test
    fun testSqlRenderContextAppendCommandAndFragment() {
        val context = SqlRenderContext("postgresql")
            .append("select * from (")
            .appendCommand(SqlCommand("select ?", listOf(SqlParameter(1, 1))))
            .append(") t where x = ")
            .appendFragment(SqlFragment("?", ParameterList.of(SqlParameter(1, 2))))
        assertEquals("select * from (select ?) t where x = ?", context.buildCommand().sql)
        assertEquals(listOf(1, 2), context.buildCommand().parameters.map { it.value })
        assertEquals(2, context.parameterList.size)
        assertEquals("select * from (select ?) t where x = ?", context.toString())
    }

    @Test
    fun testSqlRenderContextPrettyPreview() {
        val context = SqlRenderContext().append("select ").append("a, b").append(" from t")
        val normal = context.preview()
        val pretty = context.preview(pretty = true)
        assertEquals("select a, b from t", normal.formattedSql)
        assertEquals("select a,\n  b from t", pretty.formattedSql)
    }

    @Test
    fun testSqlRenderContextIndentSpaceNewLine() {
        val context = SqlRenderContext()
            .indent(2)
            .append("select")
            .newLine()
            .indent(1)
            .append("1")
            .space()
            .append('+')
            .space()
            .append("2")
        assertEquals("    select\n  1 + 2", context.buildCommand().sql)
    }

    @Test
    fun testSqlCommandBuilderAppendSqlRenumbersParameters() {
        val sub = SqlCommandBuilder().append("a = ").parameter(1).append(" and b = ").parameter(2)
        val main = SqlCommandBuilder().append("select * from t where ").appendSql(sub)
        val command = main.build()
        assertEquals("select * from t where a = ? and b = ?", command.sql)
        assertEquals(listOf(1, 2), command.parameters.map { it.index })
        assertEquals(listOf(1, 2), command.parameters.map { it.value })
        assertEquals(2, main.parameterCount)
        assertEquals(command.sql.length, main.length)
    }

    @Test
    fun testSqlCommandBuilderQualifiedNameAndPlaceholder() {
        val builder = SqlCommandBuilder()
            .appendQualifiedName("public", "book")
            .space()
            .appendPlaceholder("where flag = ?", true, DbType.BOOLEAN)
        val command = builder.build()
        assertEquals("public.book where flag = ?", command.sql)
        assertEquals(1, command.parameters.size)
        assertEquals(true, command.parameters[0].value)
    }

    @Test
    fun testSqlCommandBuilderEmpty() {
        val builder = SqlCommandBuilder()
        assertEquals("", builder.build().sql)
        assertTrue(builder.build().parameters.isEmpty())
        assertEquals(0, builder.length)
        assertEquals(0, builder.parameterCount)
    }
}

class CommonRuntimeContractExtraTest {

    @Test
    fun testParameterIndexIncrementsFromOne() {
        val index = ParameterIndex()
        assertEquals(1, index.get())
        assertEquals(2, index.get())
        assertEquals(3, index.get())
    }

    @Test
    fun testCursorsCurrentCursorId() {
        Cursors.setCurrentCursorId(null)
        assertNull(Cursors.currentCursorId())
        assertNull(Cursors.setCurrentCursorId(7L))
        assertEquals(7L, Cursors.currentCursorId())
        assertEquals(7L, Cursors.setCurrentCursorId(8L))
        assertEquals(8L, Cursors.currentCursorId())
        Cursors.setCurrentCursorId(null)
        assertNull(Cursors.currentCursorId())
    }

    @Test
    fun testExportedSavePath() {
        val node1 = ExportedSavePath.Node("books", "Book")
        val node2 = ExportedSavePath.Node("store", "BookStore")
        val path = ExportedSavePath("BookStore", listOf(node1, node2))
        assertEquals("<root>.books.store", path.toString())
        assertEquals("books", node1.prop)
        assertEquals("Book", node1.targetTypeName)
        assertEquals("JsonPathNode{prop='books', targetTypeName='Book'}", node1.toString())
        val empty = ExportedSavePath("Root", emptyList())
        assertEquals("<root>", empty.toString())
        assertFailsWith<NullPointerException> { ExportedSavePath.Node(null, "T") }
        assertFailsWith<NullPointerException> { ExportedSavePath.Node("p", null) }
    }

    @Test
    fun testRuntimeEnums() {
        assertEquals(listOf("DEFAULT", "IGNORED", "REVERSED"), LogicalDeletedBehavior.entries.map { it.name })
        assertEquals(listOf("NONE", "WARNING", "ERROR"), DatabaseValidationMode.entries.map { it.name })
        assertEquals(listOf("NONE", "FAKE", "ALL"), IdOnlyTargetCheckingLevel.entries.map { it.name })
        assertEquals(listOf("NONE", "ID_ONLY", "USED"), TableUsedState.entries.map { it.name })
        assertEquals(
            listOf("QUERY", "UPDATE", "DELETE", "LOAD", "EXPORT", "MUTATE", "EVICT", "COMMAND"),
            ExecutionPurpose.Type.entries.map { it.name }
        )
    }

    @Test
    fun testExecutionPurposeConstants() {
        assertEquals(ExecutionPurpose.Type.QUERY, ExecutionPurpose.QUERY.type)
        assertEquals(ExecutionPurpose.Type.UPDATE, ExecutionPurpose.UPDATE.type)
        assertEquals(ExecutionPurpose.Type.LOAD, ExecutionPurpose.LOAD.type)
        assertEquals(ExecutionPurpose.Type.EXPORT, ExecutionPurpose.EXPORT.type)
        assertEquals(ExecutionPurpose.Type.MUTATE, ExecutionPurpose.MUTATE.type)
        assertEquals(ExecutionPurpose.Type.EVICT, ExecutionPurpose.EVICT.type)
        assertEquals("QUERY", ExecutionPurpose.QUERY.toString())
    }

    @Test
    fun testExecutionPurposeDeleteAndCommandEquality() {
        val d1 = ExecutionPurpose.delete(org.babyfish.jimmer.sql.ast.mutation.QueryReason.NONE)
        val d2 = ExecutionPurpose.delete(org.babyfish.jimmer.sql.ast.mutation.QueryReason.NONE)
        val d3 = ExecutionPurpose.delete(org.babyfish.jimmer.sql.ast.mutation.QueryReason.TRIGGER)
        assertEquals("DELETE", d1.toString())
        assertEquals("DELETE(TRIGGER)", d3.toString())
        assertEquals(d1, d2)
        assertEquals(d1.hashCode(), d2.hashCode())
        assertEquals(ExecutionPurpose.Type.COMMAND, d1.type)
        assertNotEquals(d1, d3)
        assertNotEquals(d1, ExecutionPurpose.command(org.babyfish.jimmer.sql.ast.mutation.QueryReason.NONE))
        val c1 = ExecutionPurpose.command(org.babyfish.jimmer.sql.ast.mutation.QueryReason.NONE)
        val c2 = ExecutionPurpose.command(org.babyfish.jimmer.sql.ast.mutation.QueryReason.TRIGGER)
        assertEquals("COMMAND", c1.toString())
        assertEquals("COMMAND(TRIGGER)", c2.toString())
        assertEquals(c1, ExecutionPurpose.command(org.babyfish.jimmer.sql.ast.mutation.QueryReason.NONE))
        assertEquals(c1.hashCode(), ExecutionPurpose.command(org.babyfish.jimmer.sql.ast.mutation.QueryReason.NONE).hashCode())
        assertNotEquals(c1, c2)
    }

    @Test
    fun testForUpdateContract() {
        val default = ForUpdate(null, null)
        assertEquals(LockMode.UPDATE, default.getLockMode())
        assertEquals(LockWait.DEFAULT, default.getLockWait())
        val forUpdate = ForUpdate(LockMode.SHARE, LockWait.NO_WAIT)
        assertEquals(LockMode.SHARE, forUpdate.getLockMode())
        assertEquals(LockWait.NO_WAIT, forUpdate.getLockWait())
        assertEquals(forUpdate, ForUpdate(LockMode.SHARE, LockWait.NO_WAIT))
        assertEquals(forUpdate.hashCode(), ForUpdate(LockMode.SHARE, LockWait.NO_WAIT).hashCode())
        assertNotEquals(default, forUpdate)
        assertNotEquals<Any>(forUpdate, "x")
        assertTrue(forUpdate.toString().contains("lockMode=SHARE"))
        assertFailsWith<IllegalArgumentException> {
            ForUpdate(LockMode.SHARE, LockWait.SKIP_LOCKED)
        }
        assertFailsWith<IllegalArgumentException> {
            ForUpdate(LockMode.PG_KEY_SHARE, LockWait.SKIP_LOCKED)
        }
    }

    @Test
    fun testForUpdateCombine() {
        val a = ForUpdate(LockMode.UPDATE, LockWait.DEFAULT)
        val b = ForUpdate(LockMode.SHARE, LockWait.DEFAULT)
        assertSame(a, ForUpdate.combine(a, null))
        assertSame(b, ForUpdate.combine(null, b))
        assertNull(ForUpdate.combine(null, null))
        assertSame(a, ForUpdate.combine(a, a))
        val e = assertFailsWith<IllegalArgumentException> { ForUpdate.combine(a, b) }
        assertTrue(e.message!!.contains("Conflict ForUpdate"))
    }

    @Test
    fun testLockModeAndLockWaitContracts() {
        assertFalse(LockMode.UPDATE.isShared)
        assertTrue(LockMode.SHARE.isShared)
        assertFalse(LockMode.UPDATE.isPostgresOnly)
        assertTrue(LockMode.PG_NO_KEY_UPDATE.isPostgresOnly)
        assertTrue(LockMode.PG_KEY_SHARE.isShared)
        assertEquals(listOf("DEFAULT", "NO_WAIT", "SKIP_LOCKED"), listOf(LockWait.DEFAULT, LockWait.NO_WAIT, LockWait.SKIP_LOCKED).map { it.toString().removePrefix("LockWait.") })
        assertSame(LockWait.NO_WAIT, LockWait.seconds(0))
        val seconds = LockWait.seconds(5)
        assertEquals(5, seconds.getAsInt())
        assertEquals(5, seconds.hashCode())
        assertEquals(seconds, LockWait.seconds(5))
        assertEquals("LockWait.seconds(5)", seconds.toString())
        assertFailsWith<UnsupportedOperationException> { LockWait.DEFAULT.getAsInt() }
        assertFailsWith<IllegalArgumentException> { LockWait.seconds(-1) }
    }

    @Test
    fun testDeleteJoinAndUpdateJoinContracts() {
        val d1 = DeleteJoin(DeleteJoin.From.AS_JOIN)
        val d2 = DeleteJoin(DeleteJoin.From.AS_JOIN)
        assertEquals(d1, d2)
        assertEquals(d1.hashCode(), d2.hashCode())
        assertNotEquals(d1, DeleteJoin(DeleteJoin.From.AS_USING))
        assertSame(d1, d1)
        assertNotEquals<Any>(d1, "x")
        assertEquals("DeleteJoin{from=AS_JOIN}", d1.toString())
        assertEquals(listOf("AS_JOIN", "AS_USING"), DeleteJoin.From.entries.map { it.name })

        val u1 = UpdateJoin(true, UpdateJoin.From.UNNECESSARY)
        val u2 = UpdateJoin(true, UpdateJoin.From.UNNECESSARY)
        assertTrue(u1.isJoinedTableUpdatable())
        assertEquals(UpdateJoin.From.UNNECESSARY, u1.getFrom())
        assertEquals(u1, u2)
        assertEquals(u1.hashCode(), u2.hashCode())
        assertNotEquals(u1, UpdateJoin(false, UpdateJoin.From.UNNECESSARY))
        assertNotEquals(u1, UpdateJoin(true, UpdateJoin.From.AS_JOIN))
        assertSame(u1, u1)
        assertNotEquals<Any>(u1, "x")
        assertTrue(u1.toString().contains("joinedTableUpdatable=true"))
        assertEquals(listOf("UNNECESSARY", "AS_ROOT", "AS_JOIN"), UpdateJoin.From.entries.map { it.name })
    }

    @Test
    fun testSqlOptions() {
        assertSame(SqlOptions.EMPTY, SqlOptions.of(null, null))
        assertNull(SqlOptions.EMPTY.fetchSize)
        assertNull(SqlOptions.EMPTY.queryTimeout)
        val options = SqlOptions.of(100, 30)
        assertEquals(100, options.fetchSize)
        assertEquals(30, options.queryTimeout)
        assertEquals(options, SqlOptions.of(100, 30))
        assertEquals(options.hashCode(), SqlOptions.of(100, 30).hashCode())
        assertEquals(options, options.fetchSize(100))
        assertEquals(SqlOptions.of(200, 30), options.fetchSize(200))
        assertEquals(SqlOptions.of(100, 60), options.queryTimeout(60))
        assertEquals(SqlOptions.EMPTY, options.fetchSize(null).queryTimeout(null))
    }

    @Test
    fun testCustomFunctionInterfaces() {
        val initializer = Initializer { }
        val customizer = Customizer { }
        val tupleCreator = TupleCreator<String> { args -> args.joinToString("-") }
        assertEquals("a-b", tupleCreator.createTuple(arrayOf("a", "b")))
        val tupleMapper = object : TupleMapper<Int> {
            override fun getSelections(): List<org.babyfish.jimmer.sql.ast.Selection<*>> = emptyList()
            override fun createTuple(args: Array<Any?>): Int = args.size
        }
        assertEquals(2, tupleMapper.createTuple(arrayOf(1, 2)))
        assertTrue(tupleMapper.getSelections().isEmpty())
        assertNotNull(initializer)
        assertNotNull(customizer)
    }

    @Test
    fun testMicroServiceExchangeContract() {
        assertTrue(TestMicroServiceExchange.findByIds("svc", listOf(1L), org.babyfish.jimmer.sql.fetcher.Fetchers.of<CommonSqlBook>(bookType())).isEmpty())
        assertTrue(
            TestMicroServiceExchange.findByAssociatedIds(
                "svc",
                bookProp("store"),
                listOf(1L),
                org.babyfish.jimmer.sql.fetcher.Fetchers.of<CommonSqlBookStore>(storeType())
            ).isEmpty()
        )
    }
}

class CommonCompatExtraTest {

    @Test
    fun testPlatformObjects() {
        assertEquals("x", PlatformObjects.requireNonNull("x", "msg"))
        val e = assertFailsWith<NullPointerException> { PlatformObjects.requireNonNull<String>(null, "missing") }
        assertEquals("missing", e.message)
        assertTrue(PlatformObjects.equals(null, null))
        assertTrue(PlatformObjects.equals("a", "a"))
        assertFalse(PlatformObjects.equals("a", null))
        assertFalse(PlatformObjects.equals(null, "a"))
        assertEquals(0, PlatformObjects.hashCode(null))
        assertEquals("a".hashCode(), PlatformObjects.hashCode("a"))
        assertEquals(listOf(1, null, 3).hashCode(), PlatformObjects.hash(1, null, 3))
        assertEquals(1, PlatformObjects.hash())
    }

    @Test
    fun testPlatformThreadLocal() {
        val local = PlatformThreadLocal<String>()
        assertNull(local.get())
        local.set("a")
        assertEquals("a", local.get())
        local.set("b")
        assertEquals("b", local.get())
        local.set(null)
        assertNull(local.get())
        local.set("c")
        local.remove()
        assertNull(local.get())
    }

    @Test
    fun testCopyOnWriteList() {
        val list = jCopyOnWriteList<String>()
        list.add("a")
        list.add("b")
        assertEquals(listOf("a", "b"), list)
        assertTrue(list.contains("a"))
        list.remove("a")
        assertEquals(listOf("b"), list)
        assertEquals("b", list[0])
        list.clear()
        assertTrue(list.isEmpty())
        val snapshot = list.toList()
        list.add("c")
        assertTrue(snapshot.isEmpty())
        assertEquals(listOf("c"), list)
    }

    @Test
    fun testPlatformClassBasics() {
        val stringClass = platformClassOf(String::class)
        assertTrue(stringClass.getName().endsWith("String"))
        assertTrue(stringClass.isInstance("hello"))
        assertFalse(stringClass.isInstance(1))
        assertEquals("hello", stringClass.cast("hello"))
        val anyClass = platformClassOf(Any::class)
        assertTrue(stringClass.isAssignableFrom(stringClass))
        assertFalse(stringClass.isAssignableFrom(anyClass))
        assertTrue(stringClass.getName().endsWith("String"))
        assertNotNull(platformClassSimpleName(stringClass))
    }

    @Test
    fun testPlatformClassArrayMetadata() {
        val arrayClass = platformClassOf(arrayOf("a", "b")::class)
        assertNotNull(arrayClass)
        assertFalse(platformClassIsArray(platformClassOf(String::class)))
        assertNull(platformClassComponentType(platformClassOf(String::class)))
    }

    @Test
    fun testImmutableTypeAndPropLookupHelpers() {
        assertSame(bookType(), immutableTypeOf(platformClassOf(CommonSqlBook::class)))
        assertSame(storeType(), immutableTypeOf(platformClassOf(CommonSqlBookStore::class)))
        assertEquals("bookName", bookProp("bookName").name)
    }

    @Test
    fun testPlatformDateComparison() {
        val a = org.babyfish.jimmer.sql.compat.PlatformDate(1000L)
        val b = org.babyfish.jimmer.sql.compat.PlatformDate(2000L)
        val c = org.babyfish.jimmer.sql.compat.PlatformDate(1000L)
        assertEquals(0, a.compareTo(c))
        assertTrue(a.compareTo(b) < 0)
        assertTrue(b.compareTo(a) > 0)
        assertTrue(a < b)
        assertTrue(b > a)
        assertEquals(1000L, a.getTime())
        assertEquals(2000L, b.getTime())
    }
}
