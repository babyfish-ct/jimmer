package org.babyfish.jimmer.sql.ast.impl.table

import org.babyfish.jimmer.sql.ast.impl.base.BaseTableImplementor
import org.babyfish.jimmer.sql.ast.impl.base.BaseTableSymbol
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.ast.table.spi.TableLike
import org.babyfish.jimmer.sql.ast.table.spi.TableProxy
import org.babyfish.jimmer.sql.ast.table.spi.UntypedJoinDisabledTableProxy
import org.babyfish.jimmer.sql.filter.impl.LogicalDeletedFilterProvider
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor

object TableUtils {

    @JvmStatic
    fun parent(tableLike: TableLike<*>): TableLike<*>? {
        if (tableLike is BaseTableSymbol) {
            return tableLike.parent
        }
        return parent(tableLike as Table<*>)
    }

    @JvmStatic
    fun parent(table: Table<*>): Table<*>? {
        if (table is TableProxy<*>) {
            return table.__parent()
        }
        return (table as TableImplementor<*>).parent
    }

    @JvmStatic
    fun hasBaseTable(tableLike: TableLikeImplementor<*>?): Boolean {
        if (tableLike == null) {
            return false
        }
        if (tableLike is BaseTableImplementor) {
            return true
        }
        return tableLike.hasBaseTable()
    }

    @JvmStatic
    fun isInverse(table: Table<*>): Boolean {
        if (table is TableProxy<*>) {
            return table.__isInverse()
        }
        return (table as TableImplementor<*>).isInverse
    }

    @JvmStatic
    fun joinProp(table: Table<*>): org.babyfish.jimmer.meta.ImmutableProp? {
        if (table is TableProxy<*>) {
            return table.__prop()
        }
        return (table as TableImplementor<*>).joinProp
    }

    @JvmStatic
    fun isRawIdAllowed(table: Table<*>, sqlClient: JSqlClientImplementor): Boolean {
        var prop = joinProp(table) ?: return false
        if (isInverse(table)) {
            prop = prop.opposite ?: return false
        }
        if (prop.isRemote) {
            return true
        }
        if (!prop.isTargetForeignKeyReal(sqlClient.metadataStrategy)) {
            return false
        }
        val filter = sqlClient.filters.getFilter(prop.targetType!!)
        return filter == null || filter is LogicalDeletedFilterProvider.IgnoredFilter
    }

    @JvmStatic
    fun disableJoin(table: Table<*>, reason: String): Table<*> {
        if (table is TableImplementor<*>) {
            @Suppress("UNCHECKED_CAST")
            return UntypedJoinDisabledTableProxy(table as TableImplementor<Any>, reason)
        }
        @Suppress("UNCHECKED_CAST")
        return (table as TableProxy<Any>).__disableJoin<TableProxy<Any>>(reason)
    }
}
