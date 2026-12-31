package org.babyfish.jimmer.sql.ast.impl.table

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.sql.JoinType
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.ast.table.spi.PropExpressionImplementor
import org.babyfish.jimmer.sql.ast.table.spi.TableProxy
import java.util.LinkedList

object IsNullUtils {

    @JvmStatic
    fun isValidIsNullExpression(propExpression: PropExpressionImplementor<*>) {
        var pe: PropExpressionImplementor<*>? = propExpression
        while (pe != null) {
            if (pe.isNullable) {
                return
            }
            pe = pe.base
        }
        var table: Table<*>? = propExpression.table
        while (table != null) {
            if (table is TableProxy<*>) {
                var prop: ImmutableProp? = table.__prop()
                if (table.__isInverse()) {
                    prop = prop?.opposite
                }
                if (prop != null) {
                    val currentJoinType = table.__joinType()
                    if (currentJoinType == JoinType.LEFT || currentJoinType == JoinType.FULL) {
                        return
                    }
                }
                table = table.__parent()
            } else {
                val impl = table as TableImplementor<*>
                var prop: ImmutableProp? = impl.joinProp
                if (impl.isInverse) {
                    prop = prop?.opposite
                }
                if (prop != null) {
                    val currentJoinType = impl.joinType
                    if (currentJoinType == JoinType.LEFT || currentJoinType == JoinType.FULL) {
                        return
                    }
                }
                table = impl.parent
            }
        }

        val pathNames = LinkedList<String>()
        var pe2: PropExpressionImplementor<*>? = propExpression
        while (pe2 != null) {
            if (pe2.isNullable) {
                pathNames.add(0, pe2.prop.name)
            }
            pe2 = pe2.base
        }
        var table2: Table<*>? = propExpression.table
        while (table2 != null) {
            if (table2 is TableProxy<*>) {
                var prop: ImmutableProp? = table2.__prop()
                if (table2.__isInverse()) {
                    prop = prop?.opposite
                }
                if (prop != null) {
                    pathNames.add(0, "${prop.name}(${table2.__joinType().name})")
                } else if (table2.__weakJoinHandle() != null) {
                    pathNames.add(
                        0,
                        "weakJoin<${table2.__weakJoinHandle()!!.weakJoinType.simpleName}>"
                    )
                } else {
                    pathNames.add(0, table2.immutableType.javaClass.simpleName)
                }
                table2 = table2.__parent()
            } else {
                val impl = table2 as TableImplementor<*>
                var prop: ImmutableProp? = impl.joinProp
                if (impl.isInverse) {
                    prop = prop?.opposite
                }
                if (prop != null) {
                    pathNames.add(0, "${prop.name}(${impl.joinType.name})")
                }
                if (impl.weakJoinHandle != null) {
                    pathNames.add(
                        0,
                        "weakJoin<${impl.weakJoinHandle!!.weakJoinType.simpleName}>"
                    )
                } else {
                    pathNames.add(0, table2.immutableType.javaClass.simpleName)
                }
                table2 = impl.parent
            }
        }
        val path = pathNames.joinToString(".")
        throw IllegalArgumentException(
            "Unable to instantiate the \"is null\" predicate, the path \"" +
                path +
                "\" is neither non-null expression " +
                "nor path with left or full table join"
        )
    }
}
