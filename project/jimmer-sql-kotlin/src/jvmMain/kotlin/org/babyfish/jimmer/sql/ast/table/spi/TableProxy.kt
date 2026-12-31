package org.babyfish.jimmer.sql.ast.table.spi

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.sql.JoinType
import org.babyfish.jimmer.sql.ast.impl.base.BaseTableOwner
import org.babyfish.jimmer.sql.ast.impl.table.RootTableResolver
import org.babyfish.jimmer.sql.ast.impl.table.TableImplementor
import org.babyfish.jimmer.sql.ast.impl.table.WeakJoinHandle
import org.babyfish.jimmer.sql.ast.table.Table

interface TableProxy<E> : Table<E> {

    fun __parent(): Table<*>?

    fun __prop(): ImmutableProp?

    fun __weakJoinHandle(): WeakJoinHandle?

    fun __isInverse(): Boolean

    fun __unwrap(): TableImplementor<E>?

    fun __resolve(resolver: RootTableResolver?): TableImplementor<E>

    fun <P : TableProxy<E>> __disableJoin(reason: String): P

    fun __baseTableOwner(baseTableOwner: BaseTableOwner?): TableProxy<E>

    fun __baseTableOwner(): BaseTableOwner?

    fun __joinType(): JoinType
}
