package org.babyfish.jimmer.sql.ast.impl

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import org.babyfish.jimmer.sql.ast.impl.render.BatchSqlBuilder

open class SaveInputValueExpression<V> internal constructor(
    private val prop: ImmutableProp
) : AbstractExpression<V>() {

    override fun determineHasVirtualPredicate(): Boolean = false

    override fun onResolveVirtualPredicate(ctx: AstContext): Ast = this

    override fun accept(visitor: AstVisitor) {
        visitor.visitSaveInputValue(prop)
    }

    override fun renderTo(builder: AbstractSqlBuilder<*>) {
        if (builder.renderSaveInputValue(prop)) {
            return
        }
        if (builder !is BatchSqlBuilder) {
            throw IllegalStateException(
                "The \"" +
                    SaveInputValueExpression::class.java.name +
                    "\" does not accept simple sql builder"
            )
        }
        (builder as BatchSqlBuilder).value(prop)
    }

    @Suppress("UNCHECKED_CAST")
    override val type: Class<V>
        get() = prop.returnClass as Class<V>

    override fun precedence(): Int = 0

    class Str internal constructor(prop: ImmutableProp) :
        SaveInputValueExpression<String>(prop), StringExpressionImplementor {

        override val type: Class<String>
            get() = String::class.java
    }

    class Num<N> internal constructor(prop: ImmutableProp) :
        SaveInputValueExpression<N>(prop), NumericExpressionImplementor<N>
        where N : Number, N : Comparable<N>

    class Cmp<V : Comparable<*>> internal constructor(prop: ImmutableProp) :
        SaveInputValueExpression<V>(prop), ComparableExpressionImplementor<V>
}
