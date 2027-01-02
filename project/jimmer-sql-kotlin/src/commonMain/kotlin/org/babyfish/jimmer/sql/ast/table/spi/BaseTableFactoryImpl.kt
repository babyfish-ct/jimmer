package org.babyfish.jimmer.sql.ast.table.spi

import org.babyfish.jimmer.sql.ast.table.BaseTable
import org.babyfish.jimmer.sql.compat.PlatformFunction

class BaseTableFactoryImpl<T : TableLike<*>, NT : TableLike<*>>(
    private val nonNullCreator: PlatformFunction<BaseTable, T>,
    private val nullableCreator: PlatformFunction<BaseTable, NT>
) : BaseTableFactory<T, NT> {

    override fun createNonNull(baseTable: BaseTable): T =
        nonNullCreator.apply(baseTable)

    override fun createNullable(baseTable: BaseTable): NT =
        nullableCreator.apply(baseTable)
}
