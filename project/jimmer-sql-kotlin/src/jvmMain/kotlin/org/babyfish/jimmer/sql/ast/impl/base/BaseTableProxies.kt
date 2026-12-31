package org.babyfish.jimmer.sql.ast.impl.base

import org.babyfish.jimmer.sql.ast.table.BaseTable
import org.babyfish.jimmer.sql.ast.table.spi.BaseTableFactory
import org.babyfish.jimmer.sql.ast.table.spi.BaseTableProxy
import org.babyfish.jimmer.sql.ast.table.spi.TableLike

class BaseTableProxies private constructor() {

    companion object {

        @JvmStatic
        fun unwrap(baseTable: BaseTable): BaseTable {
            if (baseTable is BaseTableProxy) {
                return baseTable.__unwrap()
            }
            return baseTable
        }

        @JvmStatic
        fun resolve(table: TableLike<*>?): BaseTable {
            if (table is BaseTable) {
                return unwrap(table)
            }
            val owner = BaseTableOwner.of(table)
            if (owner != null) {
                return owner.baseTable
            }
            throw IllegalArgumentException("source must be a typed base-table symbol or a table selected by a base query")
        }

        @JvmStatic
        @Suppress("UNCHECKED_CAST")
        fun <T : TableLike<*>> wrap(baseTable: BaseTable): T {
            val symbol = unwrap(baseTable) as BaseTableSymbol
            val factory = symbol.baseTableFactory
            if (factory == null) {
                return symbol as T
            }
            return factory.createNonNull(symbol) as T
        }
    }
}
