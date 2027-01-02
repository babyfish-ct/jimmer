package org.babyfish.jimmer.sql.ast.impl.value

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import org.babyfish.jimmer.sql.ast.impl.table.RealTable
import org.babyfish.jimmer.sql.ast.impl.table.TableImplementor
import org.babyfish.jimmer.sql.ast.impl.table.TableProxies
import org.babyfish.jimmer.sql.ast.impl.table.TableUtils
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import org.babyfish.jimmer.sql.runtime.SqlBuilder
import java.util.Objects

class EmbeddedValueGetter(
    sqlClient: JSqlClientImplementor,
    private val props: List<ImmutableProp>,
    private val table: Table<*>?,
    private val join: Boolean,
    private val rawId: Boolean,
    override val valueProp: ImmutableProp,
    private val columnProp: ImmutableProp,
    columnName: String,
    private val foreignKey: Boolean
) : AbstractValueGetter(sqlClient, valueProp) {

    override val columnName: String? =
        Objects.requireNonNull(columnName, "The column name cannot be null")

    private val hash: Int =
        (columnName.hashCode() * 31 + props.hashCode()) * 31 + foreignKey.hashCode()

    fun props(): List<ImmutableProp> = props

    override fun getRaw(row: Any?): Any? {
        var current = row
        for (prop in props) {
            if (current == null) {
                return null
            }
            current = (current as ImmutableSpi).__get(prop.id)
        }
        return current
    }

    override fun hashCode(): Int = hash

    override fun equals(obj: Any?): Boolean {
        if (this === obj) {
            return true
        }
        if (obj !is EmbeddedValueGetter) {
            return false
        }
        return hash == obj.hash &&
            columnName == obj.columnName &&
            foreignKey == obj.foreignKey &&
            props == obj.props
    }

    override fun toString(): String {
        if (props.isEmpty()) {
            return columnName!!
        }
        return props.joinToString(".") { it.name }
    }

    override val isForeignKey: Boolean
        get() = foreignKey

    override val isNullable: Boolean
        get() = props.any { it.isNullable }

    override fun renderTo(builder: AbstractSqlBuilder<*>) {
        val astContext = builder.astContext
        val col = columnName!!
        if (table != null && astContext != null) {
            val sqlBuilder = builder.assertSimple()
            val tableImplementor: TableImplementor<*> =
                TableProxies.resolveForRender(table, builder)
            if (AbstractValueGetter.renderJoinedTypeBranchColumn(builder, tableImplementor, columnProp, col)) {
                return
            }
            if (join && (rawId || TableUtils.isRawIdAllowed(tableImplementor, builder.sqlClient()))) {
                val realTable = tableImplementor.realTableForRender(builder)
                val middleTableAlias = sqlBuilder.middleTableAlias(realTable)
                if (middleTableAlias != null) {
                    builder.sql(middleTableAlias)
                } else {
                    val branchAlias = TableImplementor.joinedTypeBranchForeignKeyAlias(
                        builder,
                        tableImplementor
                    )
                    if (branchAlias != null) {
                        builder.sql(branchAlias)
                    } else {
                        sqlBuilder.sqlAlias(tableImplementor.parent!!.realTableForRender(builder))
                    }
                }
            } else {
                sqlBuilder.sqlAlias(tableImplementor.realTableForRender(builder))
            }
            builder.sql(".")
        }
        builder.sql(col)
    }
}
