package org.babyfish.jimmer.sql.ast.impl.base

import org.babyfish.jimmer.sql.ast.impl.table.RealTable

class BaseQueryRead(
    val realBaseTable: RealTable,
    private val columnIndexes: IntArray
) {

    constructor(realBaseTable: RealTable, columnIndex: Int) :
        this(realBaseTable, intArrayOf(columnIndex))

    fun size(): Int = columnIndexes.size

    fun index(index: Int): Int = columnIndexes[index]
}
