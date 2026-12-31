package org.babyfish.jimmer.sql.ast.table

import org.babyfish.jimmer.sql.ast.Predicate

interface PolymorphicTable<E> : Table<E> {

    fun <T : Table<*>> treatAs(tableType: Class<T>): T

    fun <T : Table<*>> tryTreatAs(tableType: Class<T>): T

    fun instanceOf(type: Class<out E>): Predicate

    fun exactType(type: Class<out E>): Predicate
}
