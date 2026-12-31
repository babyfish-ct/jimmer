package org.babyfish.jimmer.sql.loader

import org.babyfish.jimmer.sql.ast.Executable
import org.babyfish.jimmer.sql.loader.graphql.ListLoader
import org.babyfish.jimmer.sql.loader.graphql.ValueLoader
import org.babyfish.jimmer.sql.runtime.SqlConnection
import kotlin.test.Test
import kotlin.test.assertEquals

class GraphqlLoaderContractTest {

    @Test
    fun testValueLoaderDefaults() {
        val loader = object : ValueLoader<String, Int> {
            override fun forConnection(con: SqlConnection?) = this
            override fun loadCommand(source: String): Executable<Int> =
                object : Executable<Int> {
                    override fun execute(con: SqlConnection?): Int = source.length
                }
            override fun batchLoadCommand(sources: Collection<String>): Executable<Map<String, Int>> =
                object : Executable<Map<String, Int>> {
                    override fun execute(con: SqlConnection?): Map<String, Int> =
                        sources.associateWith { it.length }
                }
        }
        assertEquals(3, loader.load("abc"))
        assertEquals(mapOf("a" to 1, "bb" to 2), loader.batchLoad(listOf("a", "bb")))
    }

    @Test
    fun testListLoaderDefaults() {
        val loader = object : ListLoader<String, String> {
            override fun forConnection(con: SqlConnection?) = this
            override fun loadCommand(source: String, limit: Int, offset: Int): Executable<List<String>> =
                object : Executable<List<String>> {
                    override fun execute(con: SqlConnection?): List<String> =
                        listOf("$source:$limit:$offset")
                }
            override fun batchLoadCommand(sources: Collection<String>): Executable<Map<String, List<String>>> =
                object : Executable<Map<String, List<String>>> {
                    override fun execute(con: SqlConnection?): Map<String, List<String>> =
                        sources.associateWith { listOf(it) }
                }
        }
        assertEquals(listOf("x:5:2"), loader.load("x", 5, 2))
        assertEquals(mapOf("x" to listOf("x")), loader.batchLoad(listOf("x")))
    }
}
