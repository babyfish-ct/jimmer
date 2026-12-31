package org.babyfish.jimmer.sql.ast.impl.base

import org.babyfish.jimmer.sql.ast.table.BaseTable
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.ast.table.spi.BaseTableFactory

/**
 * Exposes the selected entity table while keeping its base-query owner.
 */
enum class EntityBaseTableFactory : BaseTableFactory<Table<*>, Table<*>> {

    INSTANCE;

    override fun createNonNull(baseTable: BaseTable): Table<*> =
        (BaseTableProxies.unwrap(baseTable) as BaseTableSymbol).selections[0] as Table<*>

    override fun createNullable(baseTable: BaseTable): Table<*> = createNonNull(baseTable)
}
