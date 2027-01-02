package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.sql.ast.Executable
import org.babyfish.jimmer.sql.ast.mutation.MutableDelete
import org.babyfish.jimmer.sql.ast.mutation.MutableUpdate
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import java.util.function.BiConsumer

object Mutations {

    @JvmStatic
    fun <T : Table<*>> createUpdate(
        sqlClient: JSqlClientImplementor,
        tableType: Class<T>,
        block: BiConsumer<MutableUpdate, T>
    ): Executable<Int> {
        val update = MutableUpdateImpl(
            sqlClient,
            ImmutableType.get(tableType)
        )
        block.accept(update, update.getTable<T>())
        return update
    }

    @JvmStatic
    fun createUpdate(
        sqlClient: JSqlClientImplementor,
        type: ImmutableType,
        block: BiConsumer<MutableUpdate, Table<*>>
    ): Executable<Int> {
        val update = MutableUpdateImpl(
            sqlClient,
            type
        )
        block.accept(update, update.getTable<Table<*>>())
        return update
    }

    @JvmStatic
    fun <T : Table<*>> createDelete(
        sqlClient: JSqlClientImplementor,
        tableType: Class<T>,
        block: BiConsumer<MutableDelete, T>
    ): Executable<Int> {
        val delete = MutableDeleteImpl(
            sqlClient,
            ImmutableType.get(tableType)
        )
        block.accept(delete, delete.getTable<T>())
        return delete
    }

    @JvmStatic
    fun createDelete(
        sqlClient: JSqlClientImplementor,
        type: ImmutableType,
        block: BiConsumer<MutableDelete, Table<*>>
    ): Executable<Int> {
        val delete = MutableDeleteImpl(
            sqlClient,
            type
        )
        block.accept(delete, delete.getTable<Table<*>>())
        return delete
    }
}
