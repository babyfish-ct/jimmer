package org.babyfish.jimmer.sql.ast.impl.value

import org.babyfish.jimmer.sql.ast.impl.TupleImplementor

class TupleValueGetter(
    private val index: Int,
    private val next: ValueGetter
) : ValueGetter {

    override fun get(value: Any?): Any? =
        next.get((value as TupleImplementor).get(index))

    override fun metadata(): GetterMetadata = next.metadata()

    override fun hashCode(): Int =
        index.hashCode() * 31 + next.hashCode()

    override fun equals(obj: Any?): Boolean {
        if (this === obj) {
            return true
        }
        if (obj !is TupleValueGetter) {
            return false
        }
        return index == obj.index && next == obj.next
    }

    override fun toString(): String =
        "Tuple[$index].$next"
}
