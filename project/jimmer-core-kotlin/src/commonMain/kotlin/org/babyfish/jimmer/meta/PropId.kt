package org.babyfish.jimmer.meta

expect abstract class PropId internal constructor() {

    abstract fun asIndex(): Int

    abstract fun asName(): String

    companion object {
        fun byIndex(index: Int): PropId
        fun byName(name: String?): PropId
    }
}
