package org.babyfish.jimmer.sql.runtime

import org.babyfish.jimmer.sql.ast.Selection

interface TupleMapper<T> : TupleCreator<T> {

    fun getSelections(): List<Selection<*>>
}
