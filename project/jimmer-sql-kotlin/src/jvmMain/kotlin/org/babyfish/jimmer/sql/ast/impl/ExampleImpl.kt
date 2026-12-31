package org.babyfish.jimmer.sql.ast.impl

import org.babyfish.jimmer.lang.NewChain
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.PropId
import org.babyfish.jimmer.meta.TargetLevel
import org.babyfish.jimmer.meta.TypedProp
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.sql.JoinType
import org.babyfish.jimmer.sql.ast.Expression
import org.babyfish.jimmer.sql.ast.LikeMode
import org.babyfish.jimmer.sql.ast.Predicate
import org.babyfish.jimmer.sql.ast.StringExpression
import org.babyfish.jimmer.sql.ast.impl.query.MutableRootQueryImpl
import org.babyfish.jimmer.sql.ast.query.Example
import org.babyfish.jimmer.sql.ast.query.Example.MatchMode
import org.babyfish.jimmer.sql.ast.table.Table

open class ExampleImpl<E> : Example<E> {

    private val spi: ImmutableSpi

    private val matchMode: MatchMode

    private val likeMode: LikeMode

    private val trim: Boolean

    private val propDataMap: Map<ImmutableProp, PropData>

    constructor(obj: E?) {
        if (obj !is ImmutableSpi) {
            throw IllegalArgumentException("example must be immutable instance")
        }
        this.spi = obj
        this.matchMode = MatchMode.NOT_EMPTY
        this.likeMode = LikeMode.EXACT
        this.trim = false
        this.propDataMap = HashMap()
    }

    private constructor(base: ExampleImpl<E>, data: PropData) {
        val newPropDataMap = HashMap(base.propDataMap)
        newPropDataMap[data.prop] = data
        this.spi = base.spi
        this.matchMode = base.matchMode
        this.likeMode = base.likeMode
        this.trim = base.trim
        this.propDataMap = newPropDataMap
    }

    private constructor(base: ExampleImpl<E>, matchMode: MatchMode) {
        this.spi = base.spi
        this.matchMode = matchMode
        this.likeMode = base.likeMode
        this.trim = base.trim
        this.propDataMap = base.propDataMap
    }

    private constructor(base: ExampleImpl<E>, trim: Boolean) {
        this.spi = base.spi
        this.matchMode = base.matchMode
        this.likeMode = base.likeMode
        this.trim = trim
        this.propDataMap = base.propDataMap
    }

    override fun match(mode: MatchMode): Example<E> =
        if (this.matchMode == mode) this else ExampleImpl(this, mode)

    override fun match(prop: TypedProp<E, *>, matchMode: MatchMode): Example<E> {
        var data = propDataMap[prop.unwrap()]
        if (data != null && data.matchMode == matchMode) {
            return this
        }
        data = PropData(
            prop.unwrap(),
            matchMode,
            data != null && data.trim,
            data != null && data.ignoreZero,
            data != null && data.likeInsensitive,
            if (data != null) data.likeMode else LikeMode.EXACT
        )
        return ExampleImpl(this, data)
    }

    override fun trim(): Example<E> =
        if (this.trim) this else ExampleImpl(this, true)

    override fun trim(prop: TypedProp.Scalar<E, String>): Example<E> {
        var data = propDataMap[prop.unwrap()]
        if (data != null && data.trim) {
            return this
        }
        data = PropData(
            prop.unwrap(),
            data?.matchMode,
            true,
            data != null && data.ignoreZero,
            data != null && data.likeInsensitive,
            if (data != null) data.likeMode else LikeMode.EXACT
        )
        return ExampleImpl(this, data)
    }

    override fun ignoreZero(prop: TypedProp.Scalar<E, out Number>): Example<E> {
        var data = propDataMap[prop.unwrap()]
        if (data != null && data.ignoreZero) {
            return this
        }
        data = PropData(
            prop.unwrap(),
            data?.matchMode,
            data != null && data.trim,
            true,
            data != null && data.likeInsensitive,
            if (data != null) data.likeMode else LikeMode.EXACT
        )
        return ExampleImpl(this, data)
    }

    @NewChain
    override fun like(prop: TypedProp.Scalar<E, String>, likeMode: LikeMode): ExampleImpl<E> {
        var data = propDataMap[prop.unwrap()]
        if (data != null && !data.likeInsensitive && data.likeMode == likeMode) {
            return this
        }
        data = PropData(
            prop.unwrap(),
            data?.matchMode,
            data != null && data.trim,
            data != null && data.ignoreZero,
            false,
            likeMode
        )
        return ExampleImpl(this, data)
    }

    @NewChain
    override fun ilike(prop: TypedProp.Scalar<E, String>, likeMode: LikeMode): ExampleImpl<E> {
        var data = propDataMap[prop.unwrap()]
        if (data != null && data.likeInsensitive && data.likeMode == likeMode) {
            return this
        }
        data = PropData(
            prop.unwrap(),
            data?.matchMode,
            data != null && data.trim,
            data != null && data.ignoreZero,
            true,
            likeMode
        )
        return ExampleImpl(this, data)
    }

    fun type(): ImmutableType = spi.__type()

    fun toPredicate(table: Table<*>): Predicate {
        val predicates = ArrayList<Predicate?>()
        for (prop in spi.__type().props.values) {
            if (spi.__isLoaded(prop.id) && prop.isColumnDefinition) {
                var value: Any? = spi.__get(prop.id)
                if (value != null && prop.isReference(TargetLevel.PERSISTENT)) {
                    val targetIdPropId: PropId = prop.targetType!!.idProp!!.id
                    val target = value as ImmutableSpi
                    if (!target.__isLoaded(targetIdPropId)) {
                        continue
                    }
                    value = target.__get(targetIdPropId)
                }
                val expr: Expression<Any?> =
                    expressionOf(table, prop, if (value == null) JoinType.LEFT else JoinType.INNER)
                var predicate: Predicate? = null
                val matchMode = getMatchMode(prop)
                if (value == null) {
                    if (matchMode == MatchMode.NULLABLE) {
                        predicate = expr.isNull()
                    }
                } else if (value is String) {
                    var str = value
                    if (isTrim(prop)) {
                        str = str.trim()
                    }
                    if (str.isEmpty() && matchMode == MatchMode.NOT_EMPTY) {
                        continue
                    }
                    val likeMode = getLikeMode(prop)
                    if (isInsensitive(prop)) {
                        predicate = (expr as StringExpression).ilike(str, likeMode)
                    } else if (likeMode != LikeMode.EXACT) {
                        predicate = (expr as StringExpression).like(str, likeMode)
                    } else {
                        predicate = expr.eq(str)
                    }
                } else if (value is Number) {
                    if (isZeroIgnored(prop) && value.toInt() == 0) {
                        continue
                    }
                    predicate = expr.eq(value)
                } else {
                    predicate = expr.eq(value)
                }
                predicates.add(predicate)
            }
        }
        return unsafeCast(Predicate.and(*predicates.toTypedArray()))
    }

    fun applyTo(query: MutableRootQueryImpl<*>) {
        query.where(toPredicate(query.getTable<Table<*>>()))
    }

    private fun getMatchMode(prop: ImmutableProp): MatchMode =
        propDataMap[prop]?.matchMode ?: matchMode

    private fun isTrim(prop: ImmutableProp): Boolean =
        propDataMap[prop]?.trim == true || trim

    private fun isZeroIgnored(prop: ImmutableProp): Boolean =
        propDataMap[prop]?.ignoreZero == true

    private fun isInsensitive(prop: ImmutableProp): Boolean =
        propDataMap[prop]?.likeInsensitive == true

    private fun getLikeMode(prop: ImmutableProp): LikeMode =
        propDataMap[prop]?.likeMode ?: LikeMode.EXACT

    private class PropData(
        val prop: ImmutableProp,
        val matchMode: MatchMode?,
        val trim: Boolean,
        val ignoreZero: Boolean,
        val likeInsensitive: Boolean,
        val likeMode: LikeMode
    )

    companion object {

        private fun expressionOf(
            table: Table<*>,
            prop: ImmutableProp,
            joinType: JoinType
        ): Expression<Any?> {
            if (prop.isReference(TargetLevel.PERSISTENT)) {
                val joinedExpr = table.join<Table<*>>(prop.name, joinType)
                return joinedExpr.get<Any?>(prop.targetType!!.idProp!!.name)
            }
            return table.get<Any?>(prop.name)
        }

        @Suppress("UNCHECKED_CAST")
        private fun <T> unsafeCast(value: Any?): T = value as T
    }
}
