package org.babyfish.jimmer.sql.ast.expr

import org.babyfish.jimmer.sql.ast.LikeMode
import org.babyfish.jimmer.sql.db.DbType
import org.babyfish.jimmer.sql.db.SqlCommand
import org.babyfish.jimmer.sql.db.SqlParameter
import org.babyfish.jimmer.sql.db.SqlRenderContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private fun render(node: ExpressionNode<*>, dialect: String? = "postgresql"): SqlCommand {
    val context = SqlRenderContext(dialect)
    node.render(context)
    return context.buildCommand()
}

private fun renderPredicate(node: PredicateNode, dialect: String? = "postgresql"): SqlCommand = render(node, dialect)

class CommonExpressionEdgeTest {

    @Test
    fun testLeafExpressions() {
        assertEquals("?", render(ConstantExpression(1L, DbType.LONG)).sql)
        assertEquals(listOf(1L), render(ConstantExpression(1L, DbType.LONG)).parameters.map { it.value })
        assertEquals("null", render(NullExpression).sql)
        assertEquals("b.id", render(ColumnExpression<Long>("b.id", DbType.LONG)).sql)
        val raw = render(RawExpression<Any>("x + ", listOf(ConstantExpression(1))))
        assertEquals("x + ?", raw.sql)
        assertEquals(listOf<Any?>(1), raw.parameters.map { it.value })
        assertEquals("now()", render(RawExpression<Any>("now()")).sql)
    }

    @Test
    fun testComparisonPredicatesLegacyAndModern() {
        val left = ColumnExpression<Long>("x")
        val right = ConstantExpression(1L, DbType.LONG)
        assertEquals("(x = ?)", render(ComparisonPredicate(left, BinaryOperator.EQ, right), null).sql)
        assertEquals("x = ?", render(ComparisonPredicate(left, BinaryOperator.EQ, right)).sql)
        assertEquals("x <> ?", render(left.ne(ConstantExpression(1L))).sql)
        assertEquals("x < ?", render(left.lt(ConstantExpression(1L))).sql)
        assertEquals("x <= ?", render(left.le(ConstantExpression(1L))).sql)
        assertEquals("x > ?", render(left.gt(ConstantExpression(1L))).sql)
        assertEquals("x >= ?", render(left.ge(ConstantExpression(1L))).sql)
    }

    @Test
    fun testAllBinaryOperatorsAndSqlSymbols() {
        assertEquals(
            listOf("=", "<>", "<", "<=", ">", ">=", "+", "-", "*", "/", "%"),
            BinaryOperator.entries.map { it.sql }
        )
        val node = BinaryExpression<Long>(
            ColumnExpression<Long>("a"),
            BinaryOperator.PLUS,
            ColumnExpression<Long>("b"),
            DbType.LONG
        )
        assertEquals("(a + b)", render(node).sql)
        assertEquals("(a * b)", render(BinaryExpression<Long>(ColumnExpression<Long>("a"), BinaryOperator.MULTIPLY, ColumnExpression<Long>("b"))).sql)
    }

    @Test
    fun testUnaryAndNullCheckExpressions() {
        assertEquals("not(a)", render(UnaryExpression<Boolean>("not", ColumnExpression<Boolean>("a"))).sql)
        assertEquals("x is null", renderPredicate(ColumnExpression<String>("x").isNull()).sql)
        assertEquals("x is not null", renderPredicate(ColumnExpression<String>("x").isNotNull()).sql)
        assertEquals("x is null", renderPredicate(NullCheckPredicate(ColumnExpression<String>("x"), false), null).sql)
    }

    @Test
    fun testLogicalPredicatesLegacyParentheses() {
        val a = ComparisonPredicate(ColumnExpression<Any>("a"), BinaryOperator.EQ, ConstantExpression<Any>(1))
        val b = ComparisonPredicate(ColumnExpression<Any>("b"), BinaryOperator.EQ, ConstantExpression<Any>(2))
        val node = a.and(b).or(ComparisonPredicate(ColumnExpression<Any>("c"), BinaryOperator.EQ, ConstantExpression<Any>(3)))
        assertEquals("(((a = ?) and (b = ?)) or (c = ?))", renderPredicate(node, null).sql)
        assertEquals(listOf(1, 2, 3), renderPredicate(node, null).parameters.map { it.value })
    }

    @Test
    fun testLogicalPredicatesPrecedence() {
        val a = ColumnExpression<Int>("a").eq(ConstantExpression(1))
        val b = ColumnExpression<Int>("b").eq(ConstantExpression(2))
        val c = ColumnExpression<Int>("c").eq(ConstantExpression(3))
        assertEquals("a = ? and (b = ? or c = ?)", renderPredicate(a.and(b.or(c))).sql)
        assertEquals("a = ? and b = ? or c = ?", renderPredicate(a.and(b).or(c)).sql)
        assertEquals("not a = ?", renderPredicate(a.not()).sql)
        assertEquals("not (a = ? and b = ?)", renderPredicate(a.and(b).not()).sql)
    }

    @Test
    fun testBetweenPredicateModernAndLegacy() {
        val x = ColumnExpression<Int>("x")
        val min = ConstantExpression(1)
        val max = ConstantExpression(10)
        val between = BetweenPredicate(x, min, max)
        val negated = BetweenPredicate(x, min, max, negated = true)
        assertEquals("x between ? and ?", renderPredicate(between).sql)
        assertEquals("x not between ? and ?", renderPredicate(negated).sql)
        assertEquals("((x >= ?) and (x <= ?))", renderPredicate(between, null).sql)
        assertEquals("not (((x >= ?) and (x <= ?)))", renderPredicate(negated, null).sql)
    }

    @Test
    fun testInPredicateVariants() {
        val x = ColumnExpression<Int>("x")
        assertEquals("x in (?, ?)", renderPredicate(x.inList(listOf(ConstantExpression(1), ConstantExpression(2)))).sql)
        assertEquals("x not in (?, ?)", renderPredicate(x.notInList(listOf(ConstantExpression(1), ConstantExpression(2)))).sql)
        assertEquals("1 = 0", renderPredicate(x.inList(emptyList())).sql)
        assertEquals("1 = 1", renderPredicate(x.notInList(emptyList())).sql)
        assertEquals("x in (?)", renderPredicate(InPredicate(x, listOf(ConstantExpression(1)), nullable = true)).sql)
    }

    @Test
    fun testLikePredicateVariants() {
        val x = ColumnExpression<String>("name")
        val p = ConstantExpression("%a%")
        assertEquals("name like ?", renderPredicate(LikePredicate(x, p)).sql)
        assertEquals("name not like ?", renderPredicate(LikePredicate(x, p, negated = true)).sql)
        assertEquals("name ilike ?", renderPredicate(LikePredicate(x, p, caseInsensitive = true)).sql)
        assertEquals("name not ilike ?", renderPredicate(LikePredicate(x, p, caseInsensitive = true, negated = true)).sql)
        assertEquals("lower(name) like ?", renderPredicate(LikePredicate(x, p, caseInsensitive = true), "sqlite").sql)
        assertEquals("not (lower(name) like ?)", renderPredicate(LikePredicate(x, p, caseInsensitive = true, negated = true), "sqlite").sql)
        assertEquals("name like ?", renderPredicate(LikePredicate(x, p, mode = LikeMode.EXACT)).sql)
    }

    @Test
    fun testLikeClauseKindEntries() {
        assertEquals(listOf("LIKE", "ILIKE"), LikeClauseKind.entries.map { it.name })
        assertEquals(LikeClauseKind.ILIKE, LikeClauseKind.valueOf("ILIKE"))
    }

    @Test
    fun testFunctionAndCoalesceExpressions() {
        val f = FunctionExpression<Int>(
            "substr",
            listOf(ColumnExpression("name"), ConstantExpression(1), ConstantExpression(3))
        )
        assertEquals("substr(name, ?, ?)", render(f).sql)
        assertEquals(listOf(1, 3), render(f).parameters.map { it.value })
        val c = ColumnExpression<String>("a").coalesce(
            ColumnExpression("b"),
            ConstantExpression("x")
        )
        assertEquals("coalesce(a, b, ?)", render(c).sql)
    }

    @Test
    fun testCaseExpressionVariants() {
        val searched = CaseExpression<Int>(
            listOf(
                WhenClause(ColumnExpression<Int>("a").eq(ConstantExpression(1)), ConstantExpression(10)),
                WhenClause(ColumnExpression<Int>("a").eq(ConstantExpression(2)), ConstantExpression(20))
            ),
            elseExpression = ConstantExpression(0)
        )
        assertEquals("case when a = ? then ? when a = ? then ? else ? end", render(searched).sql)
        assertEquals(listOf(1, 10, 2, 20, 0), render(searched).parameters.map { it.value })

        val simple = CaseExpression<Int>(
            listOf(WhenClause(ColumnExpression<Int>("b").eq(ConstantExpression(1)), ConstantExpression(10))),
            operand = ColumnExpression<Int>("a")
        )
        assertEquals("case a when b = ? then ? end", render(simple).sql)
    }

    @Test
    fun testAggregations() {
        val x = ColumnExpression<Int>("x")
        assertEquals("count(*)", render(Expressions.count()).sql)
        assertEquals("count(x)", render(Expressions.count(x)).sql)
        assertEquals("count(distinct x)", render(Expressions.countDistinct(x)).sql)
        assertEquals("sum(x)", render(Expressions.sum(x)).sql)
        assertEquals("min(x)", render(Expressions.min(x)).sql)
        assertEquals("max(x)", render(Expressions.max(x)).sql)
        assertEquals("avg(x)", render(Expressions.avg(x)).sql)
        assertEquals(
            listOf("COUNT", "COUNT_DISTINCT", "SUM", "MIN", "MAX", "AVG"),
            AggregationKind.entries.map { it.name }
        )
    }

    @Test
    fun testTupleExpressionAndFactories() {
        val tuple = Expressions.tuple(ConstantExpression(1), ColumnExpression<String>("name"))
        assertEquals("(?, name)", render(tuple).sql)
        val tupleNode = TupleExpression(listOf(ColumnExpression<Any>("a"), ColumnExpression<Any>("b")))
        assertEquals("(a, b)", render(tupleNode).sql)
        assertEquals("()", render(TupleExpression(emptyList())).sql)
    }

    @Test
    fun testExpressionsFactoryMethods() {
        assertEquals("?", render(Expressions.constant(1L, DbType.LONG)).sql)
        assertEquals("b.c", render(Expressions.column("b.c")).sql)
        val raw = render(Expressions.raw("x + ", ConstantExpression(1)))
        assertEquals("x + ?", raw.sql)
        val case = Expressions.case(
            WhenClause<Any?>(
                ColumnExpression<Int>("x").eq(ConstantExpression(1)),
                ConstantExpression<Any?>("a")
            ),
            elseExpression = ConstantExpression<Any?>("b")
        )
        assertEquals("case when x = ? then ? else ? end", render(case).sql)
    }

    @Test
    fun testSelectQueryBuilderEmptySelectionsAndPrefix() {
        val prefix = SqlCommand("with cte as (select ?)", listOf(SqlParameter(1, 1)))
        val command = SelectQueryBuilder(emptyList())
            .prefix(prefix)
            .from("t")
            .build()
        assertEquals("with cte as (select ?) select  from t", command.sql)
        assertEquals(listOf(1), command.parameters.map { it.value })
    }

    @Test
    fun testSelectQueryBuilderFromSubQueryAndAlias() {
        val inner = SqlCommand("select ? as x", listOf(SqlParameter(1, 7)))
        val command = SelectQueryBuilder(listOf(ColumnExpression<Int>("t.x")))
            .from(inner, "t")
            .build()
        assertEquals("select t.x from (select ? as x) t", command.sql)
        assertEquals(listOf(7), command.parameters.map { it.value })
    }

    @Test
    fun testSelectQueryBuilderLimitIntAndZeroOffset() {
        val command = SelectQueryBuilder(
            listOf(ColumnExpression<Any>("x")),
            dialectName = "h2",
            bindLimitAsInt = true
        )
            .from("t")
            .limit(5L)
            .offset(0L)
            .build()
        assertEquals("select x from t limit ?", command.sql)
        assertEquals(listOf(5), command.parameters.map { it.value })
        assertEquals(DbType.INT, command.parameters[0].type)
    }

    @Test
    fun testSelectQueryBuilderLimitLongOffsetAndDialectFormatting() {
        val command = SelectQueryBuilder(listOf(ColumnExpression<Any>("x")), dialectName = "postgresql")
            .from("t")
            .where(ColumnExpression<Int>("x").gt(Expressions.constant(1)))
            .limit(10L)
            .offset(20L)
            .forUpdate()
            .build()
        assertEquals("select x from t where x > ? limit ? offset ? for update", command.sql)
        assertEquals("[1, 10, 20]", command.parameters.map { it.value }.toString())
    }

    @Test
    fun testSelectQueryBuilderLimitNegativeIgnored() {
        val command = SelectQueryBuilder(listOf(ColumnExpression<Any>("x")))
            .from("t")
            .limit(-1L)
            .offset(0L)
            .build()
        assertEquals("select x from t limit ?", command.sql)
        assertEquals(listOf(-1L), command.parameters.map { it.value })
    }

    @Test
    fun testSelectQueryBuilderWhereAndHavingNullHandling() {
        val pred = ColumnExpression<Int>("x").eq(Expressions.constant(1))
        val command = SelectQueryBuilder(listOf(ColumnExpression<Any>("x")), dialectName = "postgresql")
            .from("t")
            .where(pred)
            .where(null)
            .having(null)
            .build()
        assertEquals("select x from t where x = ?", command.sql)
    }

    @Test
    fun testSelectQueryBuilderMultipleJoinsAndOrders() {
        val command = SelectQueryBuilder(listOf(ColumnExpression<Any>("a")), dialectName = "postgresql")
            .from("a")
            .join("b", "b", JoinKind.INNER, ColumnExpression<Int>("a.id").eq(ColumnExpression<Int>("b.a_id")))
            .join("c", null, JoinKind.LEFT, null)
            .groupBy(ColumnExpression<Any>("a.id"), ColumnExpression<Any>("b.id"))
            .having(Expressions.count().gt(Expressions.constant(1L)))
            .orderBy(ColumnExpression<Any>("a.id"), descending = true, nullsFirst = false)
            .orderBy(ColumnExpression<Any>("b.id"), descending = false, nullsFirst = true)
            .build()
        assertEquals(
            "select a from a inner join b b on a.id = b.a_id left join c " +
                "group by a.id, b.id having count(*) > ? order by a.id desc nulls last, b.id asc nulls first",
            command.sql
        )
    }

    @Test
    fun testJoinKindAndOrderSpec() {
        assertEquals(
            listOf("inner join", "left join", "right join", "full join", "cross join"),
            JoinKind.entries.map { it.sql }
        )
        val spec = OrderSpec(ColumnExpression<Any>("x"), descending = true, nullsFirst = true)
        assertEquals(true, spec.descending)
        assertEquals(true, spec.nullsFirst)
        assertEquals(JoinKind.LEFT, JoinSpec("t", "a", JoinKind.LEFT, null).kind)
    }

    @Test
    fun testInsertBuilderVariants() {
        val command = InsertBuilder(
            "t",
            listOf("a", "b"),
            listOf(Expressions.constant(1), Expressions.constant(2)),
            dialectName = "postgresql"
        ).returning("id", "a").build()
        assertEquals("insert into t (a, b) values (?, ?) returning id, a", command.sql)
        assertEquals(listOf(1, 2), command.parameters.map { it.value })
        val noCols = InsertBuilder("t", emptyList(), emptyList()).build()
        assertEquals("insert into t values ()", noCols.sql)
    }

    @Test
    fun testInsertBuilderValidation() {
        assertFailsWith<IllegalArgumentException> {
            InsertBuilder("t", listOf("a", "b"), listOf(Expressions.constant(1)))
        }
    }

    @Test
    fun testUpdateBuilderMultipleSetsAndWhereAccumulation() {
        val command = UpdateBuilder("t")
            .set("a", Expressions.constant(1))
            .set("b", Expressions.raw("b + ", ConstantExpression(2)))
            .where(ColumnExpression<Int>("id").eq(Expressions.constant(10)))
            .where(ColumnExpression<Int>("version").eq(Expressions.constant(3)))
            .returning("a")
            .build()
        assertEquals("update t set a = ?, b = b + ? where ((id = ?) and (version = ?)) returning a", command.sql)
        assertEquals(listOf(1, 2, 10, 3), command.parameters.map { it.value })
    }

    @Test
    fun testUpdateBuilderRequiresAssignment() {
        assertFailsWith<IllegalStateException> { UpdateBuilder("t").build() }
    }

    @Test
    fun testDeleteBuilderBehavior() {
        val first = ColumnExpression<Int>("id").eq(Expressions.constant(1))
        val second = ColumnExpression<Int>("id").eq(Expressions.constant(2))
        val command = DeleteBuilder("t")
            .where(first)
            .where(second)
            .returning("id", "name")
            .build()
        assertEquals("delete from t where (id = ?) returning id, name", command.sql)
        assertEquals(listOf(2), command.parameters.map { it.value })
        assertEquals("delete from t", DeleteBuilder("t").build().sql)
    }

    @Test
    fun testUpsertBuilderDialectModes() {
        val columns = listOf("id", "name")
        val values = listOf(Expressions.constant(1), Expressions.constant("a"))
        val mysqlInsertIgnore = UpsertBuilder(
            "t", listOf("id"), columns, values, emptyList(), dialectName = "mysql"
        ).build()
        assertEquals("insert ignore into t (id, name) values (?, ?)", mysqlInsertIgnore.sql)
        val mariadbInsertIgnore = UpsertBuilder(
            "t", listOf("id"), columns, values, emptyList(), dialectName = "mariadb"
        ).build()
        assertEquals("insert ignore into t (id, name) values (?, ?)", mariadbInsertIgnore.sql)

        val mysqlUpdate = UpsertBuilder(
            "t",
            listOf("id"),
            columns,
            values,
            listOf("name" to Expressions.constant("b")),
            dialectName = "mysql"
        ).build()
        assertEquals(
            "insert into t (id, name) values (?, ?) on duplicate key update name = ?",
            mysqlUpdate.sql
        )
        assertEquals(listOf(1, "a", "b"), mysqlUpdate.parameters.map { it.value })

        val postgres = UpsertBuilder(
            "t", listOf("id", "code"), columns, values, emptyList(), dialectName = "postgresql"
        ).build()
        assertEquals(
            "insert into t (id, name) values (?, ?) on conflict (id, code) do nothing",
            postgres.sql
        )
    }

    @Test
    fun testUpsertBuilderValidation() {
        val values = listOf(Expressions.constant(1))
        assertFailsWith<IllegalStateException> {
            UpsertBuilder("t", emptyList(), listOf("id"), values, emptyList()).build()
        }
        assertFailsWith<IllegalArgumentException> {
            UpsertBuilder("t", listOf("id"), listOf("id", "name"), values, emptyList()).build()
        }
    }

    @Test
    fun testSelectQueryBuilderDistinctFalseReset() {
        val command = SelectQueryBuilder(listOf(ColumnExpression<Any>("x")))
            .distinct()
            .distinct(false)
            .from("t")
            .build()
        assertEquals("select x from t", command.sql)
    }

    @Test
    fun testSelectQueryBuilderForUpdateToggle() {
        assertFalse(
            SelectQueryBuilder(listOf(ColumnExpression<Any>("x")))
                .from("t")
                .forUpdate()
                .forUpdate(false)
                .build()
                .sql.contains("for update")
        )
    }

    @Test
    fun testPredicatePrecedenceValues() {
        val comparison = ColumnExpression<Int>("x").eq(ConstantExpression(1))
        val not = comparison.not()
        val and = comparison.and(comparison)
        val or = comparison.or(comparison)
        assertEquals(4, predicatePrecedence(comparison))
        assertEquals(5, predicatePrecedence(not))
        assertEquals(6, predicatePrecedence(and))
        assertEquals(7, predicatePrecedence(or))
        assertEquals(7, predicatePrecedence(BetweenPredicate(ColumnExpression<Any>("x"), ConstantExpression<Any>(1), ConstantExpression<Any>(2))))
        assertEquals(0, predicatePrecedence(NullCheckPredicate(ColumnExpression<Any>("x"), false)))
    }

    @Test
    fun testPredicateChildWrapping() {
        val comparison = ColumnExpression<Int>("x").eq(ConstantExpression(1))
        val context = SqlRenderContext("postgresql")
        renderPredicateChild(context, comparison.or(comparison).and(comparison), 6)
        assertEquals("(x = ? or x = ?) and x = ?", context.buildCommand().sql)
        val context2 = SqlRenderContext("postgresql")
        renderPredicateChild(context2, comparison.not(), 6)
        assertEquals("not x = ?", context2.buildCommand().sql)
        assertTrue(renderPredicate(comparison.and(comparison).not()).sql.startsWith("not (x = ?"))
    }
}
