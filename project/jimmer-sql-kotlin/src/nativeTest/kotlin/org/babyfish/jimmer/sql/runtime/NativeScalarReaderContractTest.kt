package org.babyfish.jimmer.sql.runtime

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame
import org.babyfish.jimmer.sql.compat.PlatformClass
import org.babyfish.jimmer.sql.compat.platformClassOf
import org.babyfish.jimmer.sql.db.DbResultSet
import org.babyfish.jimmer.sql.db.DbResultSetMetaData
import org.babyfish.jimmer.sql.db.DbType
import org.babyfish.jimmer.sql.runtime.SqlClientImplementor

private object ScalarReaderFakeClient : SqlClientImplementor

private class ScalarReaderFakeResultSet(private val values: List<Any?>) : DbResultSet {
    private var row = false
    private var index = 0
    override fun next(): Boolean {
        if (row) return false
        row = true
        return true
    }
    override fun get(index: Int): Any? {
        this.index = index - 1
        return values[this.index]
    }
    override fun get(name: String): Any? = values[this.index]
    override fun wasNull(): Boolean = values[index] == null
    override fun getMetaData(): DbResultSetMetaData = object : DbResultSetMetaData {
        override fun getColumnCount(): Int = values.size
        override fun getColumnLabel(index: Int): String = "c$index"
        override fun getColumnType(index: Int): DbType = DbType.STRING
    }
    override fun close() {}
}

class NativeScalarReaderContractTest {

    @Test
    fun testScalarProviderUtils() {
        val dialect = org.babyfish.jimmer.sql.dialect.DefaultDialect()
        @Suppress("UNCHECKED_CAST")
        val stringClass = org.babyfish.jimmer.sql.compat.platformClassOf(String::class) as PlatformClass<String>
        val plain = object : ScalarProvider<Int, String> {
            override val scalarType: PlatformClass<*> = org.babyfish.jimmer.sql.compat.platformClassOf(Int::class)
            override val sqlType: PlatformClass<String> = stringClass
            override fun toScalar(sqlValue: String): Int = sqlValue.toInt()
            override fun toSql(scalarValue: Int): String = scalarValue.toString()
        }
        assertEquals("42", org.babyfish.jimmer.sql.ScalarProviderUtils.toSql(42, plain, dialect))
        assertEquals(stringClass, org.babyfish.jimmer.sql.ScalarProviderUtils.getSqlType(plain, dialect))

        val json = object : ScalarProvider<String, String> {
            override val scalarType: PlatformClass<*> = stringClass
            override val sqlType: PlatformClass<String> = stringClass
            override fun toScalar(sqlValue: String): String = sqlValue
            override fun toSql(scalarValue: String): String = "{json:$scalarValue}"
            override fun isJsonScalar(): Boolean = true
        }
        assertEquals("{json:x}", org.babyfish.jimmer.sql.ScalarProviderUtils.toSql("x", json, dialect))
        assertEquals(dialect.jsonBaseType, org.babyfish.jimmer.sql.ScalarProviderUtils.getSqlType(json, dialect))
    }

    @Test
    fun testScalarProviderAndReader() {
        @Suppress("UNCHECKED_CAST")
        val intClass = platformClassOf(Int::class) as PlatformClass<Int>
        @Suppress("UNCHECKED_CAST")
        val boolClass = platformClassOf(Boolean::class) as PlatformClass<Boolean>
        val provider = object : AbstractScalarProvider<String, Int>(
            platformClassOf(String::class),
            intClass
        ) {
            override fun toScalar(sqlValue: Int): String = "#$sqlValue"
            override fun toSql(scalarValue: String): Int = scalarValue.removePrefix("#").toInt()
        }
        assertEquals("#12", provider.toScalar(12))
        assertEquals(12, provider.toSql("#12"))
        assertEquals("kotlin.String", provider.scalarType.getName())
        assertSame(intClass, provider.sqlType)
        assertEquals(false, provider.isJsonScalar())

        assertFailsWith<IllegalArgumentException> {
            object : AbstractScalarProvider<String, Boolean>(
                platformClassOf(String::class),
                boolClass
            ) {
                override fun isJsonScalar(): Boolean = true
                override fun toScalar(sqlValue: Boolean): String = sqlValue.toString()
                override fun toSql(scalarValue: String): Boolean = scalarValue.toBoolean()
            }
        }

        val reader = object : Reader<String> {
            override fun read(rs: DbResultSet, ctx: Reader.Context): String {
                val value = rs.get(ctx.col())
                return value.toString()
            }
            override fun skip(ctx: Reader.Context) {
                ctx.addCol(1)
            }
        }
        val ctx = Reader.Context(null, ScalarReaderFakeClient)
        assertEquals(1, ctx.col())
        assertEquals(2, ctx.col())
        ctx.resetCol()
        assertEquals(1, ctx.col())
        ctx.resetCol()
        val rs = ScalarReaderFakeResultSet(listOf("a", "b"))
        rs.next()
        assertEquals("a", reader.read(rs, ctx))
        reader.skip(ctx)
        assertEquals(3, ctx.col())
        val tupleReader = Reader.tuple(reader, reader)
        val tuple = tupleReader.read(rs, Reader.Context(null, ScalarReaderFakeClient))
        assertEquals("a", tuple._1)
        assertEquals("b", tuple._2)
    }
}
