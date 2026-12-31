package org.babyfish.jimmer.sql.ast.impl.table

import org.babyfish.jimmer.sql.ast.impl.query.FilterLevel
import org.babyfish.jimmer.sql.runtime.ExecutionPurpose

open class StatementContext(
    open val purpose: ExecutionPurpose,
    open val filterLevel: FilterLevel,
    open val isRootUserFiltersIgnored: Boolean
) {

    constructor(purpose: ExecutionPurpose) : this(purpose, FilterLevel.DEFAULT)

    constructor(purpose: ExecutionPurpose, filterLevel: FilterLevel) :
        this(purpose, filterLevel, false)

    override fun toString(): String =
        "StatementContext{" +
            "purpose=$purpose" +
            ", filterLevel=$filterLevel" +
            ", rootUserFiltersIgnored=$isRootUserFiltersIgnored" +
            "}"
}
