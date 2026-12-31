package org.babyfish.jimmer.sql.ast.impl

interface ConstantExpressionImplementor<T> {

    fun getValue(): T
}
