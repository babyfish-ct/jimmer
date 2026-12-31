package org.babyfish.jimmer.sql.kt.ast.table

import org.babyfish.jimmer.sql.ast.Selection

interface KTable<E : Any> : KProps<E>, Selection<E> {
    fun asTableEx(): KTableEx<E>
}
