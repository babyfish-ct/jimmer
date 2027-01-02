package org.babyfish.jimmer.sql.kt.ast.table

class KBaseTableSymbol<T : KPropsLike>(
    internal val baseTable: T
) {
    override fun toString(): String = "KBaseTableSymbol($baseTable)"
}
