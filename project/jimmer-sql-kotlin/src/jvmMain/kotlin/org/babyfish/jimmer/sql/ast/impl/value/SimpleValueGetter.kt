package org.babyfish.jimmer.sql.ast.impl.value

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.sql.ast.impl.AstContext
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import org.babyfish.jimmer.sql.ast.impl.table.RealTable
import org.babyfish.jimmer.sql.ast.impl.table.TableImplementor
import org.babyfish.jimmer.sql.ast.impl.table.TableProxies
import org.babyfish.jimmer.sql.ast.impl.table.TableUtils
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import org.babyfish.jimmer.sql.runtime.SqlBuilder
import java.util.Objects

class SimpleValueGetter(
    sqlClientImplementor: JSqlClientImplementor,
    override val valueProp: ImmutableProp,
    private val columnProp: ImmutableProp,
    private val table: Table<*>?,
    private val rawId: Boolean,
    columnName: String,
    private val foreignKey: Boolean
) : AbstractValueGetter(sqlClientImplementor, valueProp) {

    override val columnName: String? =
        Objects.requireNonNull(columnName, "The column name cannot be null")

    override fun getRaw(value: Any?): Any? = value

    override fun hashCode(): Int = valueProp.hashCode()

    override fun equals(obj: Any?): Boolean {
        if (this === obj) {
            return true
        }
        if (obj !is SimpleValueGetter) {
            return false
        }
        return valueProp == obj.valueProp
    }

    override fun toString(): String = valueProp.toString()

    override val isForeignKey: Boolean
        get() = foreignKey

    override val isNullable: Boolean
        get() = valueProp.isNullable

    override fun renderTo(builder: AbstractSqlBuilder<*>) {
        val astContext: AstContext? = builder.astContext
        val col = columnName!!
        if (table != null && astContext != null) {
            val sqlBuilder = builder.assertSimple()
            val tableImplementor: TableImplementor<*> =
                TableProxies.resolveForRender(table, builder)
            if (valueProp.isId && (rawId || TableUtils.isRawIdAllowed(tableImplementor, builder.sqlClient()))) {
                val realTable = tableImplementor.realTableForRender(builder)
                val middleTableAlias = sqlBuilder.middleTableAlias(realTable)
                if (middleTableAlias != null) {
                    builder.sql(middleTableAlias).sql(".").sql(col)
                } else {
                    val branchAlias = TableImplementor.joinedTypeBranchForeignKeyAlias(
                        builder,
                        tableImplementor
                    )
                    if (branchAlias != null) {
                        builder.sql(branchAlias).sql(".").sql(col)
                    } else {
                        tableImplementor
                            .parent!!
                            .realTableForRender(builder)
                            .renderColumn(builder, col, true, null, null)
                    }
                }
            } else {
                if (AbstractValueGetter.renderJoinedTypeBranchColumn(builder, tableImplementor, columnProp, col)) {
                    return
                }
                tableImplementor.realTableForRender(builder).renderColumn(builder, col, false, null, null)
            }
            return
        }
        builder.sql(col)
    }
}
