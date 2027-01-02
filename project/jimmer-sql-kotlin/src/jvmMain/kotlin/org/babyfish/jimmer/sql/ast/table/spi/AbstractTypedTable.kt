package org.babyfish.jimmer.sql.ast.table.spi

import org.babyfish.jimmer.View
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.TargetLevel
import org.babyfish.jimmer.meta.TypedProp
import org.babyfish.jimmer.sql.ImmutableProps
import org.babyfish.jimmer.sql.JoinType
import org.babyfish.jimmer.sql.ast.NumericExpression
import org.babyfish.jimmer.sql.ast.Predicate
import org.babyfish.jimmer.sql.ast.PropExpression
import org.babyfish.jimmer.sql.ast.Selection
import org.babyfish.jimmer.sql.ast.impl.AssociatedPredicate
import org.babyfish.jimmer.sql.ast.impl.ExampleImpl
import org.babyfish.jimmer.sql.ast.impl.PropExpressionImpl
import org.babyfish.jimmer.sql.ast.impl.base.BaseTableOwner
import org.babyfish.jimmer.sql.ast.impl.table.FetcherSelectionImpl
import org.babyfish.jimmer.sql.ast.impl.table.JWeakJoinLambdaFactory
import org.babyfish.jimmer.sql.ast.impl.table.RootTableResolver
import org.babyfish.jimmer.sql.ast.impl.table.TableImplementor
import org.babyfish.jimmer.sql.ast.impl.table.TableProxies
import org.babyfish.jimmer.sql.ast.impl.table.WeakJoinHandle
import org.babyfish.jimmer.sql.ast.impl.table.WeakJoinLambda
import org.babyfish.jimmer.sql.ast.query.Example
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.ast.table.WeakJoin
import org.babyfish.jimmer.sql.fetcher.DtoMetadata
import org.babyfish.jimmer.sql.fetcher.Fetcher
import java.util.Objects
import java.util.concurrent.atomic.AtomicLong
import java.util.function.Function

@Suppress("UNCHECKED_CAST")
abstract class AbstractTypedTable<E> : TableProxy<E> {

    final override val immutableType: ImmutableType

    @JvmField
    protected val raw: TableImplementor<E>?

    private val delayedOperation: DelayedOperation<E>?

    private val joinDisabledReason: String?

    private val baseTableOwner: BaseTableOwner?

    private val identifier: Any

    protected constructor(type: ImmutableType) {
        this.immutableType = type
        this.raw = null
        this.delayedOperation = null
        this.joinDisabledReason = null
        this.baseTableOwner = null
        this.identifier = Any()
    }

    protected constructor(entityType: Class<E>) {
        this.immutableType = ImmutableType.get(entityType)
        this.raw = null
        this.delayedOperation = null
        this.joinDisabledReason = null
        this.baseTableOwner = null
        this.identifier = Any()
    }

    protected constructor(
        entityType: Class<E>,
        delayedOperation: DelayedOperation<E>?
    ) {
        this.immutableType = ImmutableType.get(entityType)
        this.raw = null
        this.delayedOperation = delayedOperation
        this.joinDisabledReason = null
        this.baseTableOwner = null
        this.identifier = Any()
    }

    protected constructor(raw: TableImplementor<E>) {
        this.immutableType = raw.immutableType
        this.raw = raw
        this.joinDisabledReason = null
        this.delayedOperation = null
        this.baseTableOwner = null
        this.identifier = Any()
    }

    protected constructor(
        base: AbstractTypedTable<E>,
        joinDisabledReason: String?
    ) {
        this.immutableType = base.immutableType
        this.raw = base.raw
        this.delayedOperation = base.delayedOperation
        this.joinDisabledReason = joinDisabledReason ?: base.joinDisabledReason
        this.baseTableOwner = base.baseTableOwner
        this.identifier = base.identifier
    }

    protected constructor(
        base: AbstractTypedTable<E>,
        baseTableOwner: BaseTableOwner?
    ) {
        this.immutableType = base.immutableType
        this.raw = base.raw?.baseTableOwner(baseTableOwner)
        this.delayedOperation = base.delayedOperation?.baseTableOwner(baseTableOwner)
        this.joinDisabledReason = base.joinDisabledReason
        this.identifier = base.identifier
        this.baseTableOwner = baseTableOwner
    }

    override fun eq(other: Table<E>): Predicate {
        val raw = raw
        if (raw != null) {
            return raw.eq(other)
        }
        if (other.immutableType !== immutableType) {
            throw IllegalArgumentException("Cannot compare tables of different types")
        }
        val idProp = immutableType.idProp
        return this.get<Any?>(idProp).eq(other.get<Any?>(idProp))
    }

    override fun eq(example: Example<E>): Predicate =
        (example as ExampleImpl<E>).toPredicate(this)

    override fun eq(example: E): Predicate =
        eq(Example.of(example))

    override fun eq(view: View<E>): Predicate =
        eq(Example.of(view))

    override fun isNull(): Predicate {
        val raw = raw
        if (raw != null) {
            return raw.isNull()
        }
        val idPropName = immutableType.idProp.name
        return this.get<Any?>(idPropName).isNull()
    }

    override fun isNotNull(): Predicate {
        val raw = raw
        if (raw != null) {
            return raw.isNotNull()
        }
        val idPropName = immutableType.idProp.name
        return this.get<Any?>(idPropName).isNotNull()
    }

    override fun count(): NumericExpression<Long> {
        val raw = raw
        if (raw != null) {
            return raw.count()
        }
        val idPropName = immutableType.idProp.name
        return this.get<Any?>(idPropName).count()
    }

    override fun count(distinct: Boolean): NumericExpression<Long> {
        val raw = raw
        if (raw != null) {
            return raw.count()
        }
        val idPropName = immutableType.idProp.name
        return this.get<Any?>(idPropName).count()
    }

    override fun <X> get(prop: String): PropExpression<X> {
        val raw = raw
        if (raw != null) {
            return raw.get(prop)
        }
        val immutableProp = immutableType.getProp(prop)
        val idViewBaseProp = immutableProp.idViewBaseProp
        if (idViewBaseProp != null) {
            return getAssociatedId(prop)
        }
        return PropExpressionImpl.of(this, immutableProp, false) as PropExpression<X>
    }

    override fun <X> get(prop: ImmutableProp): PropExpression<X> {
        val raw = raw
        if (raw != null) {
            return raw.get(prop)
        }
        val idViewBaseProp = prop.idViewBaseProp
        if (idViewBaseProp != null && idViewBaseProp.isReference(TargetLevel.ENTITY)) {
            return getAssociatedId(idViewBaseProp)
        }
        return PropExpressionImpl.of(this, prop, false) as PropExpression<X>
    }

    override fun <X> getId(): PropExpression<X> {
        val raw = raw
        if (raw != null) {
            return raw.getId()
        }
        return get(immutableType.idProp)
    }

    override fun <X> getAssociatedId(prop: String): PropExpression<X> {
        val raw = raw
        if (raw != null) {
            return raw.getAssociatedId(prop)
        }
        val immutableProp = immutableType.getProp(prop)
        val joinedTable: Table<*> = join(
            immutableProp,
            if (immutableProp.isNullable) JoinType.LEFT else JoinType.INNER
        )
        return PropExpressionImpl.of(joinedTable, immutableProp.targetType.idProp, true) as PropExpression<X>
    }

    override fun <X> getAssociatedId(prop: ImmutableProp): PropExpression<X> {
        val raw = raw
        if (raw != null) {
            return raw.getAssociatedId(prop)
        }
        val joinedTable: Table<*> = join(
            prop,
            if (prop.isNullable) JoinType.LEFT else JoinType.INNER
        )
        return PropExpressionImpl.of(joinedTable, joinedTable.immutableType.idProp, true) as PropExpression<X>
    }

    protected fun <EXP : PropExpression<*>> __get(prop: ImmutableProp): EXP {
        val raw = raw
        if (raw != null) {
            return raw.get<Any?>(prop) as EXP
        }
        val idViewBaseProp = prop.idViewBaseProp
        if (idViewBaseProp != null && idViewBaseProp.isReference(TargetLevel.ENTITY)) {
            return getAssociatedId<Any?>(prop) as EXP
        }
        return PropExpressionImpl.of(this, prop, false) as EXP
    }

    protected fun <EXP : PropExpression<*>> __getAssociatedId(prop: ImmutableProp): EXP {
        val raw = raw
        if (raw != null) {
            return raw.getAssociatedId<Any?>(prop) as EXP
        }
        val joinedTable: Table<*> = join(
            prop,
            if (prop.isNullable) JoinType.LEFT else JoinType.INNER
        )
        return PropExpressionImpl.of(joinedTable, prop.targetType.idProp, true) as EXP
    }

    override fun <XT : Table<*>> join(prop: String): XT {
        val raw = raw
        if (raw != null) {
            __beforeJoin()
            return raw.join(prop)
        }
        return TableProxies.fluent<XT>(
            DelayJoin<XT>(
                this,
                immutableType.getProp(prop),
                JoinType.INNER
            )
        )
    }

    override fun <XT : Table<*>> join(prop: ImmutableProp): XT {
        val raw = raw
        if (raw != null) {
            __beforeJoin()
            return raw.join(prop)
        }
        return TableProxies.fluent<XT>(
            DelayJoin<XT>(
                this,
                prop,
                JoinType.INNER
            )
        )
    }

    override fun <XT : Table<*>> join(prop: String, joinType: JoinType): XT {
        val raw = raw
        if (raw != null) {
            __beforeJoin()
            return raw.join(prop, joinType)
        }
        return TableProxies.fluent<XT>(
            DelayJoin<XT>(
                this,
                immutableType.getProp(prop),
                joinType
            )
        )
    }

    override fun <XT : Table<*>> join(prop: ImmutableProp, joinType: JoinType): XT {
        val raw = raw
        if (raw != null) {
            __beforeJoin()
            return raw.join(prop, joinType)
        }
        return TableProxies.fluent<XT>(
            DelayJoin<XT>(
                this,
                prop,
                joinType
            )
        )
    }

    override fun <X> inverseGetAssociatedId(prop: ImmutableProp): PropExpression<X> {
        val raw = raw
        if (raw != null) {
            return raw.inverseGetAssociatedId(prop)
        }
        val mappedBy = prop.mappedBy
        if (mappedBy != null) {
            return getAssociatedId(mappedBy)
        }
        val joinedTable: Table<*> = inverseJoin(prop)
        return PropExpressionImpl.of(joinedTable, joinedTable.immutableType.idProp, true) as PropExpression<X>
    }

    override fun <XT : Table<*>> inverseJoin(prop: ImmutableProp): XT {
        val raw = raw
        if (raw != null) {
            __beforeJoin()
            return raw.inverseJoin(prop)
        }
        return TableProxies.fluent<XT>(
            DelayInverseJoin<XT>(
                this,
                prop,
                JoinType.INNER
            )
        )
    }

    override fun <XT : Table<*>> inverseJoin(prop: ImmutableProp, joinType: JoinType): XT {
        val raw = raw
        if (raw != null) {
            __beforeJoin()
            return raw.inverseJoin(prop, joinType)
        }
        return TableProxies.fluent<XT>(DelayInverseJoin<XT>(this, prop, joinType))
    }

    override fun <XT : Table<*>> inverseJoin(prop: TypedProp.Association<*, *>): XT {
        val raw = raw
        if (raw != null) {
            __beforeJoin()
            return raw.inverseJoin(prop)
        }
        return TableProxies.fluent<XT>(DelayInverseJoin<XT>(this, prop.unwrap(), JoinType.INNER))
    }

    override fun <XT : Table<*>> inverseJoin(prop: TypedProp.Association<*, *>, joinType: JoinType): XT {
        val raw = raw
        if (raw != null) {
            __beforeJoin()
            return raw.inverseJoin(prop, joinType)
        }
        return TableProxies.fluent<XT>(DelayInverseJoin<XT>(this, prop.unwrap(), joinType))
    }

    override fun <XT : Table<*>> inverseJoin(
        targetTableType: Class<XT>,
        backPropBlock: Function<XT, out Table<*>>
    ): XT {
        val raw = raw
        if (raw != null) {
            __beforeJoin()
            return raw.inverseJoin(targetTableType, backPropBlock)
        }
        return TableProxies.fluent<XT>(
            DelayInverseJoin<XT>(
                this,
                ImmutableProps.join(targetTableType, backPropBlock as Function<XT, Table<*>>),
                JoinType.INNER
            )
        )
    }

    override fun <XT : Table<*>> inverseJoin(
        targetTableType: Class<XT>,
        backPropBlock: Function<XT, out Table<*>>,
        joinType: JoinType
    ): XT {
        val raw = raw
        if (raw != null) {
            __beforeJoin()
            return raw.inverseJoin(targetTableType, backPropBlock, joinType)
        }
        return TableProxies.fluent<XT>(
            DelayInverseJoin<XT>(
                this,
                ImmutableProps.join(targetTableType, backPropBlock as Function<XT, Table<*>>),
                joinType
            )
        )
    }

    override fun <XT : Table<*>> exists(
        prop: String,
        block: Function<XT, Predicate>
    ): Predicate? = exists(immutableType.getProp(prop), block)

    override fun <XT : Table<*>> exists(
        prop: ImmutableProp,
        block: Function<XT, Predicate>
    ): Predicate? {
        val raw = raw
        if (raw != null) {
            return raw.exists(prop, block)
        }
        return AssociatedPredicate(
            this,
            prop,
            block as Function<Table<*>, Predicate?>
        )
    }

    override fun fetch(fetcher: Fetcher<E>?): Selection<E> {
        if (fetcher == null) {
            return this
        }
        val raw = raw
        if (raw != null) {
            return raw.fetch(fetcher)
        }
        return FetcherSelectionImpl(this, fetcher)
    }

    override fun <V : View<E>> fetch(viewType: Class<V>?): Selection<V> {
        val raw = raw
        if (raw != null) {
            return raw.fetch(viewType)
        }
        val metadata = DtoMetadata.of<E, V>(viewType!!)
        return FetcherSelectionImpl(this, metadata)
    }

    override fun __parent(): Table<*>? {
        val raw = raw
        if (raw != null) {
            return raw.parent
        }
        val delayedOperation = delayedOperation
        if (delayedOperation != null) {
            return delayedOperation.parent()
        }
        return null
    }

    override fun __prop(): ImmutableProp? {
        val raw = raw
        if (raw != null) {
            return raw.joinProp
        }
        val delayedOperation = delayedOperation
        if (delayedOperation != null) {
            return delayedOperation.prop()
        }
        return null
    }

    override fun __weakJoinHandle(): WeakJoinHandle? {
        val raw = raw
        if (raw != null) {
            return raw.weakJoinHandle
        }
        val delayedOperation = delayedOperation
        if (delayedOperation != null) {
            return delayedOperation.weakJoinHandle()
        }
        return null
    }

    override fun __isInverse(): Boolean =
        delayedOperation is DelayInverseJoin<*>

    override fun __unwrap(): TableImplementor<E>? =
        raw

    override fun __resolve(resolver: RootTableResolver?): TableImplementor<E> {
        val raw = raw
        if (raw != null) {
            return raw
        }
        val delayedOperation = delayedOperation
        if (delayedOperation != null) {
            return delayedOperation.resolve(resolver)
        }
        if (resolver == null) {
            throw IllegalArgumentException("resolver cannot be null when the table proxy is not wrapper")
        }
        return resolver.resolveRootTable(this)
    }

    override fun __joinType(): JoinType {
        val raw = raw
        if (raw != null) {
            return raw.joinType
        }
        return when (val delayedOperation = delayedOperation) {
            is DelayJoin<*> -> delayedOperation.joinType
            is DelayTreatAs<*> -> delayedOperation.joinType
            is DelayInverseJoin<*> -> delayedOperation.joinType
            else -> JoinType.INNER
        }
    }

    protected open fun __beforeJoin() {
        val joinDisabledReason = joinDisabledReason
        if (joinDisabledReason != null) {
            throw IllegalStateException("Table join is disabled. $joinDisabledReason")
        }
    }

    override fun toString(): String {
        val raw = raw
        if (raw != null) {
            return raw.toString()
        }
        val delayedOperation = delayedOperation
        if (delayedOperation != null) {
            return delayedOperation.toString()
        }
        val builder = StringBuilder()
        builder.append(immutableType.javaClass.simpleName)
        if (baseTableOwner != null) {
            builder.append(":withBaseTableOwner")
        }
        return builder.toString()
    }

    protected fun <X> joinOperation(prop: String): DelayedOperation<X> =
        DelayJoin<X>(this, immutableType.getProp(prop), JoinType.INNER)

    protected fun <X> joinOperation(prop: ImmutableProp): DelayedOperation<X> =
        DelayJoin<X>(this, prop, JoinType.INNER)

    protected fun <X> joinOperation(prop: String, joinType: JoinType): DelayedOperation<X> =
        DelayJoin<X>(this, immutableType.getProp(prop), joinType)

    protected fun <X> joinOperation(prop: ImmutableProp, joinType: JoinType): DelayedOperation<X> =
        DelayJoin<X>(this, prop, joinType)

    protected fun <X> joinOperation(
        weakJoinType: Class<out WeakJoin<*, *>>,
        joinType: JoinType
    ): DelayedOperation<X> =
        DelayJoin<X>(this, weakJoinType, joinType)

    protected fun <X> joinOperation(
        targetTableType: Class<out Table<*>>,
        joinType: JoinType,
        weakJoinLambda: WeakJoin<*, *>
    ): DelayedOperation<X> =
        DelayJoin<X>(this, targetTableType, joinType, weakJoinLambda)

    protected fun <X> treatAsOperation(treatedAs: ImmutableType, joinType: JoinType): DelayedOperation<X> =
        DelayTreatAs<X>(this, treatedAs, joinType)

    override fun __baseTableOwner(): BaseTableOwner? {
        if (baseTableOwner != null) {
            return baseTableOwner
        }
        val raw = raw
        if (raw != null) {
            return raw.baseTableOwner
        }
        val delayedOperation = delayedOperation
        if (delayedOperation != null) {
            val parent = delayedOperation.parent()
            if (parent is TableProxy<*>) {
                return parent.__baseTableOwner()
            }
            if (parent is TableImplementor<*>) {
                return parent.baseTableOwner
            }
        }
        return null
    }

    interface DelayedOperation<E> {

        fun parent(): Table<*>?

        fun prop(): ImmutableProp?

        fun weakJoinHandle(): WeakJoinHandle?

        fun targetType(): ImmutableType

        fun resolve(ctx: RootTableResolver?): TableImplementor<E>

        fun baseTableOwner(baseTableOwner: BaseTableOwner?): DelayedOperation<E>
    }

    private class DelayJoin<E> private constructor(
        private val parent: AbstractTypedTable<*>,
        private val order: Long,
        private val prop: ImmutableProp?,
        private val weakJoinHandle: WeakJoinHandle?,
        val joinType: JoinType
    ) : DelayedOperation<E> {

        constructor(
            parent: AbstractTypedTable<*>,
            prop: ImmutableProp,
            joinType: JoinType
        ) : this(
            parent,
            allocateThreadOrder(),
            prop,
            null,
            joinType
        )

        private constructor(
            base: DelayJoin<E>,
            baseTableOwner: BaseTableOwner?
        ) : this(
            base.parent.__baseTableOwner(baseTableOwner) as AbstractTypedTable<*>,
            allocateThreadOrder(),
            base.prop,
            null,
            base.joinType
        )

        constructor(
            parent: AbstractTypedTable<*>,
            weakJoinType: Class<out WeakJoin<*, *>>,
            joinType: JoinType
        ) : this(
            parent,
            allocateThreadOrder(),
            null,
            WeakJoinHandle.of(weakJoinType),
            joinType
        )

        constructor(
            parent: AbstractTypedTable<*>,
            targetTableType: Class<out Table<*>>,
            joinType: JoinType,
            weakJoinLambda: WeakJoin<*, *>
        ) : this(
            parent,
            allocateThreadOrder(),
            null,
            WeakJoinHandle.of(
                JWeakJoinLambdaFactory.get(weakJoinLambda),
                true,
                true,
                weakJoinLambda as WeakJoin<TableLike<*>, TableLike<*>>
            ),
            joinType
        )

        override fun parent(): Table<*>? = parent

        override fun prop(): ImmutableProp? = prop

        override fun weakJoinHandle(): WeakJoinHandle? = weakJoinHandle

        override fun targetType(): ImmutableType =
            if (prop != null) {
                prop.targetType
            } else {
                (weakJoinHandle as WeakJoinHandle.EntityTableHandle).targetType
            }

        override fun resolve(ctx: RootTableResolver?): TableImplementor<E> {
            val tableImplementor = if (prop != null) {
                parent.__resolve(ctx).joinImplementor<E>(prop, joinType, order)
            } else {
                parent.__resolve(ctx).weakJoinImplementor<E>(weakJoinHandle!!, joinType, order)
            }
            return tableImplementor.baseTableOwner(parent.__baseTableOwner())
        }

        override fun baseTableOwner(baseTableOwner: BaseTableOwner?): DelayedOperation<E> =
            DelayJoin<E>(this, baseTableOwner)

        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other == null || javaClass != other.javaClass) return false
            other as DelayJoin<*>
            return parent == other.parent &&
                prop == other.prop &&
                weakJoinHandle == other.weakJoinHandle &&
                joinType == other.joinType
        }

        override fun hashCode(): Int =
            Objects.hash(parent, prop, weakJoinHandle, joinType)

        override fun toString(): String =
            "DelayJoin{parent=$parent, prop=$prop, weakJoinHandle=$weakJoinHandle}"
    }

    private class DelayInverseJoin<E> private constructor(
        private val parent: AbstractTypedTable<*>,
        private val order: Long,
        private val prop: ImmutableProp,
        val joinType: JoinType
    ) : DelayedOperation<E> {

        constructor(
            parent: AbstractTypedTable<*>,
            prop: ImmutableProp,
            joinType: JoinType
        ) : this(
            parent,
            allocateThreadOrder(),
            prop,
            joinType
        )

        private constructor(
            base: DelayInverseJoin<*>,
            baseTableOwner: BaseTableOwner?
        ) : this(
            base.parent.__baseTableOwner(baseTableOwner) as AbstractTypedTable<*>,
            allocateThreadOrder(),
            base.prop,
            base.joinType
        )

        override fun parent(): Table<*>? = parent

        override fun prop(): ImmutableProp? = prop

        override fun weakJoinHandle(): WeakJoinHandle? = null

        override fun targetType(): ImmutableType = prop.declaringType

        override fun resolve(ctx: RootTableResolver?): TableImplementor<E> {
            val tableImplementor =
                parent.__resolve(ctx).inverseJoinImplementor<E>(prop, joinType, order)
            return tableImplementor.baseTableOwner(parent.__baseTableOwner())
        }

        override fun baseTableOwner(baseTableOwner: BaseTableOwner?): DelayedOperation<E> =
            DelayInverseJoin<E>(this, baseTableOwner)

        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other == null || javaClass != other.javaClass) return false
            other as DelayInverseJoin<*>
            return parent == other.parent &&
                prop == other.prop &&
                joinType == other.joinType
        }

        override fun hashCode(): Int =
            Objects.hash(parent, prop, joinType)

        override fun toString(): String {
            val opposite = prop.opposite
            if (opposite != null) {
                return opposite.toString()
            }
            return "$parent[← $prop]"
        }
    }

    private class DelayTreatAs<E>(
        private val parent: AbstractTypedTable<*>,
        private val treatedAs: ImmutableType,
        val joinType: JoinType
    ) : DelayedOperation<E> {

        private constructor(
            base: DelayTreatAs<*>,
            baseTableOwner: BaseTableOwner?
        ) : this(
            base.parent.__baseTableOwner(baseTableOwner) as AbstractTypedTable<*>,
            base.treatedAs,
            base.joinType
        )

        override fun parent(): Table<*>? = parent

        override fun prop(): ImmutableProp? = null

        override fun weakJoinHandle(): WeakJoinHandle? = null

        override fun targetType(): ImmutableType = treatedAs

        override fun resolve(ctx: RootTableResolver?): TableImplementor<E> {
            val tableImplementor =
                parent.__resolve(ctx).treatAsImplementor<E>(treatedAs, joinType)
            return tableImplementor.baseTableOwner(parent.__baseTableOwner())
        }

        override fun baseTableOwner(baseTableOwner: BaseTableOwner?): DelayedOperation<E> =
            DelayTreatAs<E>(this, baseTableOwner)

        override fun toString(): String =
            "DelayTreatAs{parent=$parent, treatedAs=$treatedAs, joinType=$joinType}"
    }

    companion object {

        @JvmStatic
        fun __refEquals(a: TableLike<*>?, b: TableLike<*>?): Boolean {
            if (a === b) {
                return true
            }
            if (a is AbstractTypedTable<*> && b is AbstractTypedTable<*>) {
                val ta = a.__baseTableOwner(null) as AbstractTypedTable<*>
                val tb = b.__baseTableOwner(null) as AbstractTypedTable<*>
                return ta.identifier === tb.identifier
            }
            if (a is TableImplementor<*> && b is TableImplementor<*>) {
                return a.baseTableOwner(null) === b.baseTableOwner(null)
            }
            return false
        }
    }
}

private const val THREAD_ORDER_SEQUENCE_COUNT = 1 shl 6

private val THREAD_ORDER_SEQUENCES: Array<AtomicLong> =
    Array(THREAD_ORDER_SEQUENCE_COUNT) { AtomicLong() }

private fun allocateThreadOrder(): Long {
    var h = Thread.currentThread().hashCode()
    h = h xor (h ushr 16)
    val index = (THREAD_ORDER_SEQUENCE_COUNT - 1) and h
    return THREAD_ORDER_SEQUENCES[index].incrementAndGet()
}
