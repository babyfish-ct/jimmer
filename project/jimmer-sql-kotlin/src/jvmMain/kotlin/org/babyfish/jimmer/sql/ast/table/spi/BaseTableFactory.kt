package org.babyfish.jimmer.sql.ast.table.spi

import org.babyfish.jimmer.sql.ast.table.BaseTable
import java.util.function.Function

interface BaseTableFactory<T : TableLike<*>, NT : TableLike<*>> {

    fun createNonNull(baseTable: BaseTable): T

    fun createNullable(baseTable: BaseTable): NT

    companion object {

        @JvmStatic
        fun <T : TableLike<*>> of(creator: Function<BaseTable, T>): BaseTableFactory<T, T> =
            BaseTableFactoryImpl(creator, creator)

        @JvmStatic
        fun <T : TableLike<*>, NT : TableLike<*>> of(
            nonNullCreator: Function<BaseTable, T>,
            nullableCreator: Function<BaseTable, NT>
        ): BaseTableFactory<T, NT> =
            BaseTableFactoryImpl(nonNullCreator, nullableCreator)
    }
}
