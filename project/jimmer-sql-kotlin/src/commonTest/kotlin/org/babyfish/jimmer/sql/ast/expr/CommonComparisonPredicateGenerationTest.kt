package org.babyfish.jimmer.sql.ast.expr

import org.babyfish.jimmer.sql.ast.LikeMode
import org.babyfish.jimmer.sql.db.DbType
import org.babyfish.jimmer.sql.db.SqlCommand
import org.babyfish.jimmer.sql.db.SqlRenderContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CommonComparisonPredicateGenerationTest {

    private fun render(block: (SqlRenderContext) -> Unit): SqlCommand =
        SqlRenderContext().also(block).buildCommand()

    private fun renderPredicate(predicate: PredicateNode): SqlCommand =
        render { predicate.render(it) }

    private fun values(command: SqlCommand): List<Any?> =
        command.parameters.map { it.value }

    @Test
    fun testSingleEqualityAndInequality() {
        val storeId = ColumnExpression<Long>("STORE_ID", DbType.LONG)
        val value = Expressions.constant(10L, DbType.LONG)

        val eq = renderPredicate(storeId.eq(value))
        assertEquals("(STORE_ID = ?)", eq.sql)
        assertEquals(listOf(10L), values(eq))

        val ne = renderPredicate(storeId.ne(value))
        assertEquals("(STORE_ID <> ?)", ne.sql)
        assertEquals(listOf(10L), values(ne))
    }

    @Test
    fun testMultipleValuesInAndNotIn() {
        val storeId = ColumnExpression<Long>("STORE_ID", DbType.LONG)
        val values = listOf(
            Expressions.constant(1L, DbType.LONG),
            Expressions.constant(2L, DbType.LONG)
        )

        val inList = renderPredicate(storeId.inList(values))
        assertEquals("STORE_ID in (?, ?)", inList.sql)
        assertEquals(listOf(1L, 2L), values(inList))

        val notInList = renderPredicate(storeId.notInList(values))
        assertEquals("STORE_ID not in (?, ?)", notInList.sql)
        assertEquals(listOf(1L, 2L), values(notInList))
    }

    @Test
    fun testEmptyInValuesAndNullPredicates() {
        val storeId = ColumnExpression<Long>("STORE_ID", DbType.LONG)
        val emptyIn = renderPredicate(storeId.inList(emptyList()))
        assertEquals("1 = 0", emptyIn.sql)
        assertTrue(emptyIn.parameters.isEmpty())

        val emptyNotIn = renderPredicate(storeId.notInList(emptyList()))
        assertEquals("1 = 1", emptyNotIn.sql)
        assertTrue(emptyNotIn.parameters.isEmpty())

        assertEquals("STORE_ID is null", renderPredicate(storeId.isNull()).sql)
        assertEquals("STORE_ID is not null", renderPredicate(storeId.isNotNull()).sql)
        assertTrue(renderPredicate(storeId.isNull()).parameters.isEmpty())
    }

    @Test
    fun testAllComparisonOperators() {
        val id = ColumnExpression<Long>("ID", DbType.LONG)
        val value = Expressions.constant(5L, DbType.LONG)
        assertEquals("(ID < ?)", renderPredicate(id.lt(value)).sql)
        assertEquals("(ID <= ?)", renderPredicate(id.le(value)).sql)
        assertEquals("(ID > ?)", renderPredicate(id.gt(value)).sql)
        assertEquals("(ID >= ?)", renderPredicate(id.ge(value)).sql)
        assertEquals("(ID = ?)", renderPredicate(id.eq(value)).sql)
        assertEquals("(ID <> ?)", renderPredicate(id.ne(value)).sql)
        for (predicate in listOf(id.lt(value), id.le(value), id.gt(value), id.ge(value), id.eq(value), id.ne(value))) {
            assertEquals(listOf(5L), values(renderPredicate(predicate)))
        }
    }

    @Test
    fun testLogicalAndNotComposition() {
        val name = ColumnExpression<String>("NAME", DbType.STRING)
        val enabled = ColumnExpression<Boolean>("ENABLED", DbType.BOOLEAN)
        val predicate = name.eq(Expressions.constant("A", DbType.STRING))
            .and(enabled.eq(Expressions.constant(true, DbType.BOOLEAN)))
            .or(name.eq(Expressions.constant("B", DbType.STRING)))
            .not()
        val command = renderPredicate(predicate)
        assertEquals(
            "not ((((NAME = ?) and (ENABLED = ?)) or (NAME = ?)))",
            command.sql
        )
        assertEquals(listOf("A", true, "B"), values(command))
    }

    @Test
    fun testLikeAndCaseInsensitiveLike() {
        val name = ColumnExpression<String>("NAME", DbType.STRING)
        val pattern = Expressions.constant("%kotlin%", DbType.STRING)

        val like = renderPredicate(name.like(pattern, LikeMode.ANYWHERE))
        assertEquals("NAME like ?", like.sql)
        assertEquals(listOf("%kotlin%"), values(like))

        val ilike = renderPredicate(
            LikePredicate(name, pattern, LikeMode.START, caseInsensitive = true)
        )
        assertEquals("NAME ilike ?", ilike.sql)
        assertEquals(listOf("%kotlin%"), values(ilike))

        val notIlike = renderPredicate(
            LikePredicate(name, pattern, LikeMode.END, caseInsensitive = true, negated = true)
        )
        assertEquals("NAME not ilike ?", notIlike.sql)
        assertEquals(listOf("%kotlin%"), values(notIlike))
    }

    @Test
    fun testArithmeticAndUnaryExpressions() {
        val price = ColumnExpression<Long>("PRICE", DbType.LONG)
        val one = Expressions.constant(1L, DbType.LONG)
        val two = Expressions.constant(2L, DbType.LONG)

        val plus = BinaryExpression<Long>(price, BinaryOperator.PLUS, one, DbType.LONG)
        val multiply = BinaryExpression<Long>(plus, BinaryOperator.MULTIPLY, two, DbType.LONG)
        val unary = UnaryExpression<Long>("-", multiply, DbType.LONG)
        val command = render { unary.render(it) }
        assertEquals("-(((PRICE + ?) * ?))", command.sql)
        assertEquals(listOf(1L, 2L), values(command))

        val allOperators = listOf(
            BinaryOperator.PLUS to "(PRICE + ?)",
            BinaryOperator.MINUS to "(PRICE - ?)",
            BinaryOperator.MULTIPLY to "(PRICE * ?)",
            BinaryOperator.DIVIDE to "(PRICE / ?)",
            BinaryOperator.MOD to "(PRICE % ?)"
        )
        for ((operator, expected) in allOperators) {
            val expr = BinaryExpression<Long>(price, operator, one, DbType.LONG)
            assertEquals(expected, render { expr.render(it) }.sql)
        }
    }

    @Test
    fun testAggregatesAndCaseExpressions() {
        val name = ColumnExpression<String>("NAME", DbType.STRING)
        val price = ColumnExpression<Long>("PRICE", DbType.LONG)
        val count = Expressions.count()
        val countDistinct = Expressions.countDistinct(name)
        val sum = Expressions.sum(price)
        val min = Expressions.min(price)
        val max = Expressions.max(price)
        val avg = Expressions.avg(price)
        val command = render {
            count.render(it)
            it.append(", ")
            countDistinct.render(it)
            it.append(", ")
            sum.render(it)
            it.append(", ")
            min.render(it)
            it.append(", ")
            max.render(it)
            it.append(", ")
            avg.render(it)
        }
        assertEquals(
            "count(*), count(distinct NAME), sum(PRICE), min(PRICE), max(PRICE), avg(PRICE)",
            command.sql
        )
        assertTrue(command.parameters.isEmpty())

        val operandCase = CaseExpression(
            whens = listOf(
                WhenClause(
                    name.eq(Expressions.constant("A", DbType.STRING)),
                    Expressions.constant(1, DbType.INT)
                )
            ),
            elseExpression = Expressions.constant(2, DbType.INT),
            operand = name
        )
        val caseCommand = render { operandCase.render(it) }
        assertEquals(
            "case NAME when (NAME = ?) then ? else ? end",
            caseCommand.sql
        )
        assertEquals(listOf("A", 1, 2), values(caseCommand))
    }

    @Test
    fun testTupleProjectionAndComparison() {
        val name = ColumnExpression<String>("NAME", DbType.STRING)
        val edition = ColumnExpression<Int>("EDITION", DbType.INT)
        val tuple = Expressions.tuple(name, edition)
        val target = Expressions.tuple(
            Expressions.constant("SQL", DbType.STRING),
            Expressions.constant(2, DbType.INT)
        )

        val eq = renderPredicate(tuple.eq(target))
        assertEquals("((NAME, EDITION) = (?, ?))", eq.sql)
        assertEquals(listOf("SQL", 2), values(eq))

        val inList = renderPredicate(
            tuple.inList(
                listOf(
                    target,
                    Expressions.tuple(
                        Expressions.constant("Kotlin", DbType.STRING),
                        Expressions.constant(1, DbType.INT)
                    )
                )
            )
        )
        assertEquals("(NAME, EDITION) in ((?, ?), (?, ?))", inList.sql)
        assertEquals(listOf("SQL", 2, "Kotlin", 1), values(inList))
    }
}
