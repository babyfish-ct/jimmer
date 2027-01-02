package org.babyfish.jimmer.sql.ast.impl

abstract class AbstractPredicate : AbstractExpression<Boolean>(), PredicateImplementor {

    final override val type: Class<Boolean>
        get() = Boolean::class.javaObjectType
}
