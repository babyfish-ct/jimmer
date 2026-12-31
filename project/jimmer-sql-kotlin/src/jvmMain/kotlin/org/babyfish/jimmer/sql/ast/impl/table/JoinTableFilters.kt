package org.babyfish.jimmer.sql.ast.impl.table

import org.babyfish.jimmer.meta.LogicalDeletedInfo
import org.babyfish.jimmer.sql.ast.impl.Variables
import org.babyfish.jimmer.sql.meta.JoinTableFilterInfo
import org.babyfish.jimmer.sql.runtime.LogicalDeletedBehavior
import org.babyfish.jimmer.sql.runtime.SqlBuilder

object JoinTableFilters {

    @JvmStatic
    fun render(
        behavior: LogicalDeletedBehavior,
        info: LogicalDeletedInfo,
        alias: String?,
        builder: SqlBuilder
    ) {
        if (behavior == LogicalDeletedBehavior.IGNORED) {
            return
        }
        val isInverse = behavior == LogicalDeletedBehavior.REVERSED
        if (alias != null) {
            builder.sql(alias).sql(".")
        }
        builder.sql(info.columnName ?: "null")
        val action = info.action
        if (action is LogicalDeletedInfo.Action.Eq) {
            var value: Any? = action.value
            value = Variables.process(value, info.type, builder.sqlClient())
            builder.sql(if (isInverse) " <> " else " = ").rawVariable(value)
        } else if (action is LogicalDeletedInfo.Action.Ne) {
            var value: Any? = action.value
            value = Variables.process(value, info.type, builder.sqlClient())
            builder.sql(if (isInverse) " = " else " <> ").rawVariable(value)
        } else if (action is LogicalDeletedInfo.Action.IsNull) {
            builder.sql(" is null")
        } else if (action is LogicalDeletedInfo.Action.IsNotNull) {
            builder.sql(" is not null")
        }
    }

    @JvmStatic
    fun render(info: JoinTableFilterInfo, alias: String?, builder: SqlBuilder) {
        if (alias != null) {
            builder.sql(alias).sql(".")
        }
        builder.sql(info.columnName)
        if (info.values.size == 1) {
            builder.sql(" = ").variable(info.values.iterator().next())
        } else {
            var addComma = false
            builder.sql(" in (")
            for (value in info.values) {
                if (addComma) {
                    builder.sql(", ")
                } else {
                    addComma = true
                }
                builder.variable(value)
            }
            builder.sql(")")
        }
    }
}
