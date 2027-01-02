package org.babyfish.jimmer.sql.ast.table.spi

import org.babyfish.jimmer.View
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.TypedProp
import org.babyfish.jimmer.sql.JoinType
import org.babyfish.jimmer.sql.ast.*
import org.babyfish.jimmer.sql.ast.impl.base.BaseTableOwner
import org.babyfish.jimmer.sql.ast.impl.table.RootTableResolver
import org.babyfish.jimmer.sql.ast.impl.table.TableImplementor
import org.babyfish.jimmer.sql.ast.impl.table.WeakJoinHandle
import org.babyfish.jimmer.sql.ast.query.Example
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.ast.table.TableEx
import org.babyfish.jimmer.sql.fetcher.Fetcher
import java.util.function.Function

open class UntypedJoinDisabledTableProxy<E>(
    private val table: TableImplementor<E>,
    joinDisabledReason: String?
) : TableProxy<E> {

    private val joinDisabledReason: String = "Table join is disabled. " + joinDisabledReason

    override val immutableType: ImmutableType
        get() = table.immutableType

    override fun <X> get(prop: String): PropExpression<X> =
        table.get(prop)

    override fun <X> get(prop: ImmutableProp): PropExpression<X> =
        table.get(prop)

    override fun <X> getId(): PropExpression<X> =
        table.getId()

    override fun <X> getAssociatedId(prop: ImmutableProp): PropExpression<X> {
        if (!prop.isColumnDefinition) {
            throw IllegalStateException(joinDisabledReason)
        }
        return table.get(prop)
    }

    override fun <X> getAssociatedId(prop: String): PropExpression<X> =
        table.get(prop)

    override fun <XT : Table<*>> join(prop: String): XT {
        throw IllegalStateException(joinDisabledReason)
    }

    override fun <XT : Table<*>> join(prop: ImmutableProp): XT {
        throw IllegalStateException(joinDisabledReason)
    }

    override fun <XT : Table<*>> join(prop: String, joinType: JoinType): XT {
        throw IllegalStateException(joinDisabledReason)
    }

    override fun <XT : Table<*>> join(prop: ImmutableProp, joinType: JoinType): XT {
        throw IllegalStateException(joinDisabledReason)
    }

    override fun <X> inverseGetAssociatedId(prop: ImmutableProp): PropExpression<X> {
        val opposite = prop.opposite
        if (opposite == null || !opposite.isColumnDefinition) {
            throw IllegalStateException(joinDisabledReason)
        }
        return table.inverseGetAssociatedId(prop)
    }

    override fun <XT : Table<*>> inverseJoin(prop: ImmutableProp): XT {
        throw IllegalStateException(joinDisabledReason)
    }

    override fun <XT : Table<*>> inverseJoin(prop: ImmutableProp, joinType: JoinType): XT {
        throw IllegalStateException(joinDisabledReason)
    }

    override fun <XT : Table<*>> inverseJoin(prop: TypedProp.Association<*, *>): XT {
        throw IllegalStateException(joinDisabledReason)
    }

    override fun <XT : Table<*>> inverseJoin(prop: TypedProp.Association<*, *>, joinType: JoinType): XT {
        throw IllegalStateException(joinDisabledReason)
    }

    override fun <XT : Table<*>> inverseJoin(
        targetTableType: Class<XT>,
        backPropBlock: Function<XT, out Table<*>>
    ): XT {
        throw IllegalStateException(joinDisabledReason)
    }

    override fun <XT : Table<*>> inverseJoin(
        targetTableType: Class<XT>,
        backPropBlock: Function<XT, out Table<*>>,
        joinType: JoinType
    ): XT {
        throw IllegalStateException(joinDisabledReason)
    }

    override fun <XT : Table<*>> exists(prop: String, block: Function<XT, Predicate>): Predicate? =
        table.exists(prop, block)

    override fun <XT : Table<*>> exists(prop: ImmutableProp, block: Function<XT, Predicate>): Predicate? =
        table.exists(prop, block)

    override fun eq(other: Table<E>): Predicate =
        table.eq(other)

    override fun eq(example: Example<E>): Predicate =
        table.eq(example)

    override fun eq(example: E): Predicate =
        table.eq(example)

    override fun eq(view: View<E>): Predicate =
        table.eq(view)

    override fun isNull(): Predicate =
        table.isNull()

    override fun isNotNull(): Predicate =
        table.isNotNull()

    override fun count(): NumericExpression<Long> =
        table.count()

    override fun count(distinct: Boolean): NumericExpression<Long> =
        table.count(distinct)

    override fun fetch(fetcher: Fetcher<E>?): Selection<E> =
        table.fetch(fetcher)

    override fun <V : View<E>> fetch(viewType: Class<V>?): Selection<V> =
        table.fetch(viewType)

    override fun asTableEx(): TableEx<E> =
        table.asTableEx()

    override fun __parent(): Table<*>? =
        table.parent

    override fun __prop(): ImmutableProp? =
        table.joinProp

    override fun __weakJoinHandle(): WeakJoinHandle? =
        table.weakJoinHandle

    override fun __isInverse(): Boolean =
        table.isInverse

    override fun __unwrap(): TableImplementor<E>? =
        table

    override fun __resolve(resolver: RootTableResolver?): TableImplementor<E> =
        table

    @Suppress("UNCHECKED_CAST")
    override fun <P : TableProxy<E>> __disableJoin(reason: String): P =
        UntypedJoinDisabledTableProxy(table, reason) as P

    override fun __baseTableOwner(baseTableOwner: BaseTableOwner?): TableProxy<E> {
        throw UnsupportedOperationException()
    }

    override fun __baseTableOwner(): BaseTableOwner? {
        throw UnsupportedOperationException()
    }

    override fun __joinType(): JoinType =
        table.joinType

    override fun hashCode(): Int =
        table.hashCode()

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is Table<*>) return false
        return table == other
    }
}
