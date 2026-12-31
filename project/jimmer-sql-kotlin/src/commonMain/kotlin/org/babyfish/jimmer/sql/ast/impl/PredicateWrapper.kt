package org.babyfish.jimmer.sql.ast.impl

interface PredicateWrapper {

    fun unwrap(): Any

    fun wrap(unwrapped: Any): Any
}
