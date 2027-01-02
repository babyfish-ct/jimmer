package org.babyfish.jimmer.sql.ast.query.specification

import org.babyfish.jimmer.meta.EmbeddedLevel
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.TargetLevel
import org.babyfish.jimmer.sql.JoinType
import org.babyfish.jimmer.sql.ast.*
import org.babyfish.jimmer.sql.ast.impl.AbstractMutableStatementImpl
import org.babyfish.jimmer.sql.ast.impl.query.MutableSubQueryImpl
import org.babyfish.jimmer.sql.ast.impl.table.TableImplementor
import org.babyfish.jimmer.sql.ast.impl.table.TableProxies
import org.babyfish.jimmer.sql.ast.query.MutableQuery
import org.babyfish.jimmer.sql.ast.table.PolymorphicTable
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.ast.table.spi.TableLike
import org.babyfish.jimmer.sql.ast.table.spi.TableProxy
import java.util.*

open class PredicateApplier(query: MutableQuery) {

    private var context: Context

    private val captureFrames: Deque<PredicateCaptureFrame> = ArrayDeque()

    init {
        val statement = query as AbstractMutableStatementImpl
        context = Context(null, statement, null)
    }

    open fun capture(block: Runnable): Predicate? {
        val oldContext = context
        val statement = context.statement()
        val frame = PredicateCaptureFrame(statement)
        captureFrames.push(frame)
        try {
            block.run()
            return Predicate.and(*frame.toArray())
        } finally {
            captureFrames.pop()
            context = oldContext
        }
    }

    open fun where(vararg predicates: Predicate?) {
        where(context.statement(), *predicates)
    }

    open fun apply(specification: JSpecification<*, *>) {
        Specifications.apply(this, specification)
    }

    open fun applyWithTypeContext(specification: JSpecification<*, *>) {
        applyTypePredicate(specification.entityType())
        val oldContext = context
        context = context.forType(specification.entityType())
        try {
            applyBody(specification)
        } finally {
            context = oldContext
        }
    }

    open fun applyBody(specification: JSpecification<*, *>) {
        @Suppress("UNCHECKED_CAST")
        val typedSpecification = specification as JSpecification<Any, TableLike<Any>>
        typedSpecification.applyTo(SpecificationArgs<Any, TableLike<Any>>(this))
    }

    open fun applyTypePredicate(type: Class<*>) {
        val table = context.table()
        val tableType = table.immutableType
        if (tableType.inheritanceInfo != null &&
            tableType.javaClass != type &&
            tableType.javaClass.isAssignableFrom(type)
        ) {
            where(TableProxies.instanceOf(table, type))
        }
    }

    open fun push(prop: ImmutableProp) {
        val ctx = context
        if (prop.isAssociation(TargetLevel.PERSISTENT)) {
            context = Context(ctx, prop.isReference(TargetLevel.PERSISTENT), prop)
        } else if (prop.isEmbedded(EmbeddedLevel.SCALAR)) {
            context = Context(ctx, prop)
        } else {
            throw IllegalArgumentException("\"$prop\" is not association property")
        }
    }

    open fun pop() {
        val ctx = context
        val parentCtx = ctx.parent
        if (parentCtx == null) {
            throw IllegalStateException("No context to be pop")
        }
        context = parentCtx
    }

    val query: AbstractMutableStatementImpl
        get() = context.statement()

    val table: Table<*>
        get() = context.table()

    val tableImplementor: TableImplementor<*>
        get() {
            val table = context.table()
            if (table is TableImplementor<*>) {
                return table
            }
            if (table is TableProxy<*>) {
                val implementor = table.__unwrap()
                if (implementor != null) {
                    return implementor
                }
            }
            throw IllegalStateException(
                "The current table cannot be resolved to \"" +
                    TableImplementor::class.java.name +
                    "\" immediately"
            )
        }

    open fun eq(props: Array<ImmutableProp>, value: Any?) {
        if (isNullOrEmpty(value)) {
            return
        }
        val predicates = arrayOfNulls<Predicate>(props.size)
        for (i in predicates.size - 1 downTo 0) {
            predicates[i] = context.get<Any?>(props[i]).eq(value)
        }
        where(context.statement(), orPredicates(predicates))
    }

    open fun ne(prop: ImmutableProp, value: Any?) {
        if (isNullOrEmpty(value)) {
            return
        }
        where(context.statement(), context.get<Any?>(prop).ne(value))
    }

    @Suppress("UNCHECKED_CAST")
    open fun gt(prop: ImmutableProp, value: Any?) {
        if (value == null) {
            return
        }
        val expr = context.get<Comparable<Comparable<*>>>(prop) as
            ComparableExpression<Comparable<Comparable<*>>>
        where(context.statement(), expr.gt(value as Comparable<Comparable<*>>))
    }

    @Suppress("UNCHECKED_CAST")
    open fun ge(prop: ImmutableProp, value: Any?) {
        if (value == null) {
            return
        }
        val expr = context.get<Comparable<Comparable<*>>>(prop) as
            ComparableExpression<Comparable<Comparable<*>>>
        where(context.statement(), expr.ge(value as Comparable<Comparable<*>>))
    }

    @Suppress("UNCHECKED_CAST")
    open fun lt(prop: ImmutableProp, value: Any?) {
        if (value == null) {
            return
        }
        val expr = context.get<Comparable<Comparable<*>>>(prop) as
            ComparableExpression<Comparable<Comparable<*>>>
        where(context.statement(), expr.lt(value as Comparable<Comparable<*>>))
    }

    @Suppress("UNCHECKED_CAST")
    open fun le(prop: ImmutableProp, value: Any?) {
        if (value == null) {
            return
        }
        val expr = context.get<Comparable<Comparable<*>>>(prop) as
            ComparableExpression<Comparable<Comparable<*>>>
        where(context.statement(), expr.le(value as Comparable<Comparable<*>>))
    }

    open fun isNull(props: Array<ImmutableProp>, value: Boolean) {
        if (!value) {
            return
        }
        val predicates = arrayOfNulls<Predicate>(props.size)
        for (i in predicates.size - 1 downTo 0) {
            predicates[i] = if (props[i].isAssociation(TargetLevel.ENTITY)) {
                context.table().getAssociatedId<Any?>(props[i]).isNull()
            } else {
                context.get<Any?>(props[i]).isNull()
            }
        }
        where(context.statement(), orPredicates(predicates))
    }

    open fun isNotNull(props: Array<ImmutableProp>, value: Boolean) {
        if (!value) {
            return
        }
        val predicates = arrayOfNulls<Predicate>(props.size)
        for (i in predicates.size - 1 downTo 0) {
            predicates[i] = if (props[i].isAssociation(TargetLevel.ENTITY)) {
                context.table().getAssociatedId<Any?>(props[i]).isNotNull()
            } else {
                context.get<Any?>(props[i]).isNotNull()
            }
        }
        where(context.statement(), orPredicates(predicates))
    }

    open fun like(
        props: Array<ImmutableProp>,
        value: String?,
        insensitive: Boolean,
        matchStart: Boolean,
        matchEnd: Boolean
    ) {
        if (isNullOrEmpty(value)) {
            return
        }
        val mode = likeMode(matchStart, matchEnd)
        val pattern = value!!
        val predicates = arrayOfNulls<Predicate>(props.size)
        for (i in predicates.size - 1 downTo 0) {
            predicates[i] = if (insensitive) {
                (context.get<String>(props[i]) as StringExpression).ilike(pattern, mode)
            } else {
                (context.get<String>(props[i]) as StringExpression).like(pattern, mode)
            }
        }
        where(context.statement(), orPredicates(predicates))
    }

    open fun notLike(
        prop: ImmutableProp,
        value: String?,
        insensitive: Boolean,
        matchStart: Boolean,
        matchEnd: Boolean
    ) {
        if (isNullOrEmpty(value)) {
            return
        }
        val mode = likeMode(matchStart, matchEnd)
        val pattern = value!!
        val predicate = if (insensitive) {
            (context.get<String>(prop) as StringExpression).ilike(pattern, mode)
        } else {
            (context.get<String>(prop) as StringExpression).like(pattern, mode)
        }
        where(context.statement(), Predicate.not(predicate))
    }

    @Suppress("UNCHECKED_CAST")
    open fun valueIn(props: Array<ImmutableProp>, values: Collection<*>?) {
        if (values == null || values.isEmpty()) {
            return
        }
        val predicates = arrayOfNulls<Predicate>(props.size)
        for (i in predicates.size - 1 downTo 0) {
            predicates[i] = context.get<Any?>(props[i]).`in`(values as Collection<Any?>)
        }
        where(context.statement(), orPredicates(predicates))
    }

    @Suppress("UNCHECKED_CAST")
    open fun valueNotIn(prop: ImmutableProp, values: Collection<*>?) {
        if (values == null || values.isEmpty()) {
            return
        }
        where(
            context.statement(),
            context.get<Any?>(prop).notIn(values as Collection<Any?>)
        )
    }

    open fun associatedIdEq(props: Array<ImmutableProp>, associatedId: Any?) {
        if (associatedId == null) {
            return
        }
        val predicates = arrayOfNulls<Predicate>(props.size)
        for (i in predicates.size - 1 downTo 0) {
            val prop = props[i]
            predicates[i] = if (prop.isReferenceList(TargetLevel.ENTITY)) {
                context.table().exists<Table<*>>(prop) { target ->
                    target.getId<Any?>().eq(associatedId)
                }
            } else {
                context.table().getAssociatedId<Any?>(prop).eq(associatedId)
            }
        }
        where(context.statement(), orPredicates(predicates))
    }

    open fun associatedIdNe(prop: ImmutableProp, associatedId: Any?) {
        if (associatedId == null) {
            return
        }
        val parentTable = context.statement().getTable<Table<*>>()
        val subQuery: MutableSubQueryImpl
        val table: Table<*>
        if (parentTable is TableImplementor<*>) {
            subQuery = MutableSubQueryImpl(context.statement(), prop.targetType)
            table = subQuery.getTable<Table<*>>()
        } else {
            val proxy = TableProxies.fluent<TableProxy<*>>(prop.targetType.javaClass)!!
            subQuery = MutableSubQueryImpl(context.statement(), proxy)
            table = proxy
        }
        subQuery.where(
            table.inverseGetAssociatedId<Any?>(prop).eq(parentTable.getId<Any?>())
        )
        subQuery.where(table.getId<Any?>().eq(associatedId))
        where(context.statement(), subQuery.notExists())
    }

    @Suppress("UNCHECKED_CAST")
    open fun associatedIdIn(props: Array<ImmutableProp>, associatedIds: Collection<*>?) {
        if (associatedIds == null || associatedIds.isEmpty()) {
            return
        }
        val ids = associatedIds as Collection<Any?>
        val predicates = arrayOfNulls<Predicate>(props.size)
        for (i in predicates.size - 1 downTo 0) {
            val prop = props[i]
            predicates[i] = if (prop.isReferenceList(TargetLevel.ENTITY)) {
                context.table().exists<Table<*>>(prop) { target ->
                    target.getId<Any?>().`in`(ids)
                }
            } else {
                context.table().getAssociatedId<Any?>(prop).`in`(ids)
            }
        }
        where(context.statement(), orPredicates(predicates))
    }

    @Suppress("UNCHECKED_CAST")
    open fun associatedIdNotIn(prop: ImmutableProp, associatedIds: Collection<*>?) {
        if (associatedIds == null || associatedIds.isEmpty()) {
            return
        }
        val ids = associatedIds as Collection<Any?>
        val parentTable = context.statement().getTable<Table<*>>()
        val subQuery: MutableSubQueryImpl
        val table: Table<*>
        if (parentTable is TableImplementor<*>) {
            subQuery = MutableSubQueryImpl(context.statement(), prop.targetType)
            table = subQuery.getTable<Table<*>>()
        } else {
            val proxy = TableProxies.fluent<TableProxy<*>>(prop.targetType.javaClass)!!
            subQuery = MutableSubQueryImpl(context.statement(), proxy)
            table = proxy
        }
        subQuery.where(
            table.inverseGetAssociatedId<Any?>(prop).eq(parentTable.getId<Any?>())
        )
        subQuery.where(table.getId<Any?>().`in`(ids))
        where(context.statement(), subQuery.notExists())
    }

    @Suppress("UNCHECKED_CAST")
    private fun orPredicates(predicates: Array<Predicate?>): Predicate? =
        Predicate.or(*(predicates as Array<Predicate>))

    @Suppress("UNCHECKED_CAST")
    private fun where(statement: AbstractMutableStatementImpl, vararg predicates: Predicate?) {
        val frame = captureFrames.peek()
        if (frame != null && statement === frame.statement) {
            frame.add(*predicates)
        } else {
            statement.where(*(predicates as Array<Predicate>))
        }
    }

    private class PredicateCaptureFrame(
        val statement: AbstractMutableStatementImpl
    ) {

        private val predicates = ArrayList<Predicate>()

        fun add(vararg predicates: Predicate?) {
            for (predicate in predicates) {
                if (predicate != null) {
                    this.predicates.add(predicate)
                }
            }
        }

        fun toArray(): Array<Predicate> = predicates.toTypedArray()
    }

    private inner class Context {

        val parent: Context?

        private var _statement: AbstractMutableStatementImpl? = null

        private var borrowParentStatement: Boolean = false

        val prop: ImmutableProp?

        private var _table: Table<*>? = null

        private val _embedded: PropExpression.Embedded<*>?

        private val baseContextForProps: Context?

        constructor(
            parent: Context?,
            statement: AbstractMutableStatementImpl,
            prop: ImmutableProp?
        ) {
            this.parent = parent
            this._statement = statement
            this.prop = prop
            if (parent == null) {
                val table = statement.getTable<Table<*>>()
                if (table !is Table<*>) {
                    throw IllegalArgumentException(
                        "Cannot create predicate applier for the statement because " +
                            "its table is not \"" +
                            Table::class.java.name +
                            "\""
                    )
                }
                this._table = table
            }
            this._embedded = null
            this.baseContextForProps = null
        }

        constructor(
            parent: Context?,
            statement: AbstractMutableStatementImpl,
            table: Table<*>,
            prop: ImmutableProp?
        ) {
            this.parent = parent
            this._statement = statement
            this._table = table
            this.prop = prop
            this._embedded = null
            this.baseContextForProps = parent
        }

        constructor(
            parent: Context?,
            borrowParentStatement: Boolean,
            prop: ImmutableProp?
        ) {
            this.parent = parent
            this.borrowParentStatement = borrowParentStatement
            this.prop = prop
            this._embedded = null
            this.baseContextForProps = null
        }

        constructor(
            parent: Context,
            prop: ImmutableProp
        ) {
            this.parent = parent
            this._statement = parent.statement()
            this._table = parent.table()
            this.prop = prop
            this._embedded = parent._embedded?.let {
                it.get<Expression<*>>(prop) as PropExpression.Embedded<*>
            } ?: (this._table!!.get<Expression<*>>(prop) as PropExpression.Embedded<*>)
            this.baseContextForProps = null
        }

        fun forType(type: Class<*>): Context {
            val table = table()
            val currentJavaClass = table.immutableType.javaClass
            if (type == currentJavaClass || type.isAssignableFrom(currentJavaClass)) {
                return this
            }
            if (!currentJavaClass.isAssignableFrom(type)) {
                throw IllegalArgumentException(
                    "The type \"" +
                        type.getName() +
                        "\" does not belong to the inheritance hierarchy of \"" +
                        currentJavaClass.getName() +
                        "\""
                )
            }
            return Context(
                this,
                statement(),
                tryTreatAs(table, type),
                prop
            )
        }

        @Suppress("UNCHECKED_CAST")
        private fun tryTreatAs(table: Table<*>, type: Class<*>): Table<*> {
            val immutableType = ImmutableType.get(type)
            if (table is TableImplementor<*>) {
                return table.treatAsImplementor<Any>(immutableType, JoinType.LEFT)
            }
            if (table is PolymorphicTable<*>) {
                val proxy: TableProxy<*>? = TableProxies.fluent<TableProxy<*>>(type)
                if (proxy != null) {
                    return (table as PolymorphicTable<*>).tryTreatAs<Table<*>>(
                        proxy.javaClass as Class<Table<*>>
                    )
                }
            }
            throw IllegalStateException(
                "Cannot treat table \"" +
                    table +
                    "\" as \"" +
                    immutableType +
                    "\""
            )
        }

        fun statement(): AbstractMutableStatementImpl {
            var statement = this._statement
            if (statement == null) {
                if (borrowParentStatement) {
                    statement = parent!!.statement()
                    this._statement = statement
                } else {
                    val parentStatement = parent!!.statement()
                    val resolvedSubQuery = if (parentStatement.getTable<Table<*>>() is TableProxy<*>) {
                        val proxy = TableProxies.fluent<TableProxy<*>>(prop!!.targetType.javaClass)
                        if (proxy != null) {
                            MutableSubQueryImpl(parentStatement.sqlClient, proxy)
                        } else {
                            MutableSubQueryImpl(parentStatement, prop!!.targetType)
                        }
                    } else {
                        MutableSubQueryImpl(parentStatement, prop!!.targetType)
                    }
                    resolvedSubQuery.where(
                        parent!!.table().getId<Any?>().eq(
                            resolvedSubQuery.getTable<Table<*>>().inverseGetAssociatedId<Any?>(prop!!)
                        )
                    )
                    this@PredicateApplier.where(parentStatement, resolvedSubQuery.exists())
                    this._statement = resolvedSubQuery
                    statement = resolvedSubQuery
                }
            }
            return statement
        }

        fun table(): Table<*> {
            var table = this._table
            if (table == null) {
                table = if (prop!!.isReferenceList(TargetLevel.PERSISTENT)) {
                    statement().getTable<Table<*>>()
                } else {
                    parent!!.table().join<Table<*>>(prop!!)
                }
                this._table = table
            }
            return table!!
        }

        fun <X> get(prop: ImmutableProp): Expression<X> {
            val embedded = _embedded
            if (embedded != null) {
                return embedded.get<Expression<X>>(prop)
            }
            val baseContext = baseContextForProps
            if (baseContext != null &&
                prop.declaringType.isAssignableFrom(baseContext.table().immutableType)
            ) {
                return baseContext.get<X>(prop)
            }
            return table().get<X>(prop)
        }
    }

    companion object {

        private fun isNullOrEmpty(value: Any?): Boolean =
            value == null || value is String && value.isEmpty()

        private fun likeMode(matchStart: Boolean, matchEnd: Boolean): LikeMode {
            if (matchStart && matchEnd) {
                return LikeMode.EXACT
            }
            if (matchStart) {
                return LikeMode.START
            }
            return if (matchEnd) LikeMode.END else LikeMode.ANYWHERE
        }
    }
}
