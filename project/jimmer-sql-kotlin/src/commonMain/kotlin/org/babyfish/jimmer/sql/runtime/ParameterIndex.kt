package org.babyfish.jimmer.sql.runtime

open class ParameterIndex {

    private var index: Int = 0

    fun get(): Int = ++index
}
