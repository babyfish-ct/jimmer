package org.babyfish.jimmer.sql.ast.table

import org.babyfish.jimmer.sql.ast.Predicate
import org.babyfish.jimmer.sql.compat.PlatformClass

interface PolymorphicTable<E> : Table<E> {
    fun <T : Table<*>> treatAs(tableType: PlatformClass<T>): T
    fun <T : Table<*>> tryTreatAs(tableType: PlatformClass<T>): T?
    fun instanceOf(type: PlatformClass<out E>): Predicate
    fun exactType(type: PlatformClass<out E>): Predicate
}
