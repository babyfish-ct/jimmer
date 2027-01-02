package org.babyfish.jimmer.sql.ast.mutation

expect interface AffectedTable {
    companion object {
        fun of(type: Any): AffectedTable
    }
}
