package org.babyfish.jimmer.sql.ast.table.spi

import kotlin.jvm.JvmStatic

import org.babyfish.jimmer.sql.ast.table.BaseTable
import org.babyfish.jimmer.sql.compat.PlatformFunction

interface BaseTableFactory<T : TableLike<*>, NT : TableLike<*>> {

    fun createNonNull(baseTable: BaseTable): T

    fun createNullable(baseTable: BaseTable): NT

    companion object {

        @JvmStatic
        fun <T : TableLike<*>> of(creator: PlatformFunction<BaseTable, T>): BaseTableFactory<T, T> =
            BaseTableFactoryImpl(creator, creator)

        @JvmStatic
        fun <T : TableLike<*>, NT : TableLike<*>> of(
            nonNullCreator: PlatformFunction<BaseTable, T>,
            nullableCreator: PlatformFunction<BaseTable, NT>
        ): BaseTableFactory<T, NT> =
            BaseTableFactoryImpl(nonNullCreator, nullableCreator)
    }
}
