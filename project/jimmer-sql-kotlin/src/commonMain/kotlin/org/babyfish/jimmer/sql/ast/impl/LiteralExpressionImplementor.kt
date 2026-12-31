package org.babyfish.jimmer.sql.ast.impl

import org.babyfish.jimmer.meta.ImmutableProp

interface LiteralExpressionImplementor<T> {

    fun getValue(): T

    /**
     * Retains the property context used to select its scalar provider when rendering this literal.
     */
    fun bindProp(prop: ImmutableProp)

    /**
     * Retains property contexts for tuple items; non-property items have null entries.
     */
    fun bindProps(props: Array<ImmutableProp?>)
}
