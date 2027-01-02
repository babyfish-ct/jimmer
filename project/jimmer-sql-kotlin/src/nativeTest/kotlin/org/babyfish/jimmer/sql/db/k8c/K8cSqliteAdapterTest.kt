package org.babyfish.jimmer.sql.db.k8c

import kotlin.test.Test
import kotlin.test.assertEquals

class K8cSqliteAdapterTest {

    @Test
    fun testRewriteTopLevelMinusOperator() {
        assertEquals(
            "select 1 except select 2",
            K8cSqliteAdapter.rewriteSql("select 1 minus select 2")
        )
        assertEquals(
            "select 1 except all select 2",
            K8cSqliteAdapter.rewriteSql("select 1 minus all select 2")
        )
        assertEquals(
            "select 'minus' as value from T except select '2' as value from T",
            K8cSqliteAdapter.rewriteSql(
                "select 'minus' as value from T minus select '2' as value from T"
            )
        )
        assertEquals(
            "select \"minus\" from T except select 2",
            K8cSqliteAdapter.rewriteSql("select \"minus\" from T minus select 2")
        )
    }

    @Test
    fun testRewriteMinusInsideExists() {
        assertEquals(
            "select exists(select 1 except select 2)",
            K8cSqliteAdapter.rewriteSql("select exists((select 1) minus (select 2))")
        )
    }
}
