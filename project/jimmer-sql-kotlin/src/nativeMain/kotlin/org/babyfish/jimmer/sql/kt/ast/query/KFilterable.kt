package org.babyfish.jimmer.sql.kt.ast.query

import org.babyfish.jimmer.compat.PlatformSupplier
import org.babyfish.jimmer.kt.DslScope
import org.babyfish.jimmer.sql.kt.ast.expression.KNonNullExpression
import org.babyfish.jimmer.sql.kt.ast.table.KPropsLike

@DslScope
interface KFilterable<P : KPropsLike> : KSubQueryProvider<P> {

    val table: P

    val where: Where
        get() = Where(this)

    fun where(vararg predicates: KNonNullExpression<Boolean>?)

    fun where(block: () -> KNonNullExpression<Boolean>?)

    fun where(condition: Boolean, predicate: KNonNullExpression<Boolean>?) {
        if (condition) where(predicate)
    }

    fun whereIf(condition: Boolean, predicate: KNonNullExpression<Boolean>?) {
        if (condition) where(predicate)
    }

    fun whereIf(condition: Boolean, block: PlatformSupplier<KNonNullExpression<Boolean>?>) {
        if (condition) where(block.get())
    }

    fun whereIf(condition: Boolean, block: () -> KNonNullExpression<Boolean>?) {
        if (condition) where(block)
    }
}

@kotlin.jvm.JvmInline
value class Where(
    private val filterable: KFilterable<*>
) {
    operator fun plusAssign(predicate: KNonNullExpression<Boolean>?) {
        filterable.where(predicate)
    }
}
