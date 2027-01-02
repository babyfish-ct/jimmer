package org.babyfish.jimmer.sql.ast.table

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.TypedProp
import org.babyfish.jimmer.sql.JoinType
import org.babyfish.jimmer.sql.ast.Predicate
import org.babyfish.jimmer.sql.ast.PropExpression
import org.babyfish.jimmer.sql.compat.PlatformClass
import org.babyfish.jimmer.sql.compat.PlatformFunction

actual interface Props {

    val immutableType: ImmutableType

    fun <X> get(prop: ImmutableProp): PropExpression<X>

    fun <X> get(prop: String): PropExpression<X>

    fun <X> getId(): PropExpression<X>

    fun <X> getAssociatedId(prop: ImmutableProp): PropExpression<X>

    fun <X> getAssociatedId(prop: String): PropExpression<X>

    fun <XT : Table<*>> join(prop: ImmutableProp): XT

    fun <XT : Table<*>> join(prop: String): XT

    fun <XT : Table<*>> join(prop: ImmutableProp, joinType: JoinType): XT

    fun <XT : Table<*>> join(prop: String, joinType: JoinType): XT

    fun <X> inverseGetAssociatedId(prop: ImmutableProp): PropExpression<X>

    fun <XT : Table<*>> inverseJoin(prop: ImmutableProp): XT

    fun <XT : Table<*>> inverseJoin(prop: ImmutableProp, joinType: JoinType): XT

    fun <XT : Table<*>> inverseJoin(prop: TypedProp.Association<*, *>): XT

    fun <XT : Table<*>> inverseJoin(prop: TypedProp.Association<*, *>, joinType: JoinType): XT

    fun <XT : Table<*>> inverseJoin(
        targetTableType: PlatformClass<XT>,
        backPropBlock: PlatformFunction<XT, out Table<*>>
    ): XT

    fun <XT : Table<*>> inverseJoin(
        targetTableType: PlatformClass<XT>,
        backPropBlock: PlatformFunction<XT, out Table<*>>,
        joinType: JoinType
    ): XT

    fun <XT : Table<*>> exists(prop: String, block: PlatformFunction<XT, Predicate>): Predicate?

    fun <XT : Table<*>> exists(prop: ImmutableProp, block: PlatformFunction<XT, Predicate>): Predicate?
}
