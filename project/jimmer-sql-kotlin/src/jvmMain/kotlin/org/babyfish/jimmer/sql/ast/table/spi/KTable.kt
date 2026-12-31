package org.babyfish.jimmer.sql.ast.table.spi

import org.babyfish.jimmer.sql.ast.impl.table.TableImplementor

interface KTable<E> {

    fun getImplementor(): TableImplementor<E>
}
