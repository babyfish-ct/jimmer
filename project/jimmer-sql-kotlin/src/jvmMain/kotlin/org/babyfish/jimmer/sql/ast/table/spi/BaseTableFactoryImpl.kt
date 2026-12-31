package org.babyfish.jimmer.sql.ast.table.spi

import org.babyfish.jimmer.sql.ast.table.BaseTable
import java.util.function.Function

class BaseTableFactoryImpl<T : TableLike<*>, NT : TableLike<*>>(
    private val nonNullCreator: Function<BaseTable, T>,
    private val nullableCreator: Function<BaseTable, NT>
) : BaseTableFactory<T, NT> {

    override fun createNonNull(baseTable: BaseTable): T =
        nonNullCreator.apply(baseTable)

    override fun createNullable(baseTable: BaseTable): NT =
        nullableCreator.apply(baseTable)
}
