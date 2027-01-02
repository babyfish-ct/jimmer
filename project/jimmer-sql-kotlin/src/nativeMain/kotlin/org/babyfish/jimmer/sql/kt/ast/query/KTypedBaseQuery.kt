package org.babyfish.jimmer.sql.kt.ast.query

import org.babyfish.jimmer.sql.ast.table.RecursiveRef
import org.babyfish.jimmer.sql.kt.ast.table.KBaseTableSymbol
import org.babyfish.jimmer.sql.kt.ast.table.KRecursiveRef
import org.babyfish.jimmer.sql.kt.ast.table.KPropsLike

interface KTypedBaseQuery<T : KPropsLike> {
    fun asBaseTable(): KBaseTableSymbol<T>
    fun asCteBaseTable(): KBaseTableSymbol<T>
    infix fun union(other: KTypedBaseQuery<T>): KTypedBaseQuery<T>
    infix fun unionAll(other: KTypedBaseQuery<T>): KTypedBaseQuery<T>
    fun unionAllRecursively(
        recursiveBaseQueryCreator: (KRecursiveRef<T>) -> KConfigurableBaseQuery<T>
    ): KTypedBaseQuery<T>
    infix fun minus(other: KTypedBaseQuery<T>): KTypedBaseQuery<T>
    infix fun intersect(other: KTypedBaseQuery<T>): KTypedBaseQuery<T>
}

inline fun <T : KPropsLike> baseTableSymbol(
    queryCreator: () -> KTypedBaseQuery<T>
): KBaseTableSymbol<T> = queryCreator().asBaseTable()

inline fun <T : KPropsLike> cteBaseTableSymbol(
    queryCreator: () -> KTypedBaseQuery<T>
): KBaseTableSymbol<T> = queryCreator().asCteBaseTable()
