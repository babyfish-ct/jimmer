package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.meta.*
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.sql.ast.PropExpression
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.meta.ColumnDefinition
import org.babyfish.jimmer.sql.meta.MetadataStrategy
import org.babyfish.jimmer.sql.meta.SingleColumn

interface MutationItem {

    val prop: ImmutableProp

    val props: List<ImmutableProp>

    val value: Any?

    fun columnName(strategy: MetadataStrategy): String

    fun expression(table: Table<*>): PropExpression<Any>

    companion object {

        /**
         * When property is an entity reference property, `value` can be
         * either associated object or associated id
         */
        @JvmStatic
        fun create(prop: ImmutableProp, value: Any?): List<MutationItem> {
            var v = value
            if (prop.isReference(TargetLevel.ENTITY)) {
                val targetIdProp = prop.targetType!!.idProp!!
                // Important value can be either associated object or associated id
                if (v is ImmutableSpi && v.__type().isEntity) {
                    val spi = v
                    val idPropId = targetIdProp.id
                    if (spi.__isLoaded(idPropId)) {
                        v = spi.__get(idPropId)
                    }
                }
                if (targetIdProp.isEmbedded(EmbeddedLevel.SCALAR)) {
                    return ChainedMutationItemImpl.expand(prop, targetIdProp.targetType!!, v)
                }
                return listOf(
                    object : ChainedMutationItemImpl(
                        listOf(prop, targetIdProp),
                        v,
                        0
                    ) {
                        override fun expression(table: Table<*>): PropExpression<Any> {
                            return table.getAssociatedId(prop)
                        }
                    }
                )
            }
            if (prop.isEmbedded(EmbeddedLevel.SCALAR)) {
                return ChainedMutationItemImpl.expand(prop, prop.targetType!!, v)
            }
            return listOf(SingleMutationImpl(prop, v))
        }
    }
}

class SingleMutationImpl(
    override val prop: ImmutableProp,
    override val value: Any?
) : MutationItem {

    override val props: List<ImmutableProp>
        get() = java.util.Collections.singletonList(prop)

    override fun columnName(strategy: MetadataStrategy): String {
        return prop.getStorage<SingleColumn>(strategy)!!.name
    }

    override fun expression(table: Table<*>): PropExpression<Any> {
        return table.get(prop)
    }

    override fun toString(): String {
        return "SingleMutationImpl{" +
            "prop=" + prop +
            ", value=" + value +
            '}'
    }
}

open class ChainedMutationItemImpl(
    override val props: List<ImmutableProp>,
    override val value: Any?,
    private val columnIndex: Int
) : MutationItem {

    init {
        if (value === Context.UNLOADED) {
            throw AssertionError("The value should not be UNLOADED flag")
        }
    }

    override val prop: ImmutableProp
        get() = props[props.size - 1]

    override fun columnName(strategy: MetadataStrategy): String {
        return props[0].getStorage<ColumnDefinition>(strategy)!!.name(columnIndex)
    }

    override fun expression(table: Table<*>): PropExpression<Any> {
        var expr: PropExpression<Any>? = null
        for (prop in props) {
            if (expr != null) {
                expr = (expr as PropExpression.Embedded<Any>).get<PropExpression<Any>>(prop)
            } else {
                expr = table.get(prop)
            }
        }
        return expr!!
    }

    override fun toString(): String {
        return "ChainedMutationItemImpl{" +
            "props=" + props +
            ", value=" + value +
            ", columnIndex=" + columnIndex +
            '}'
    }

    companion object {

        @JvmStatic
        fun expand(parentProp: ImmutableProp?, type: ImmutableType, obj: Any?): List<MutationItem> {
            val ctx = Context()
            if (parentProp != null) {
                ctx.push(parentProp)
            }
            collectItems(type, obj, ctx)
            return ctx.toMutationItems()
        }

        private fun collectItems(type: ImmutableType, obj: Any?, ctx: Context) {
            for (prop in type.props.values) {
                if (prop.isFormula) {
                    continue
                }
                val value: Any?
                if (obj != null && obj !== Context.UNLOADED) {
                    val spi = obj as ImmutableSpi
                    val propId = prop.id
                    value = if (spi.__isLoaded(propId)) spi.__get(propId) else Context.UNLOADED
                } else {
                    value = obj
                }
                if (prop.isEmbedded(EmbeddedLevel.BOTH)) {
                    ctx.push(prop)
                    try {
                        collectItems(prop.targetType!!, value, ctx)
                    } finally {
                        ctx.pop()
                    }
                } else {
                    ctx.addResult(prop, value)
                }
            }
        }
    }

    private class Context {

        private val stack = ArrayList<ImmutableProp>()

        private var columnIndex = 0

        private val results = ArrayList<MutationItem>()

        fun push(prop: ImmutableProp) {
            stack.add(prop)
        }

        fun pop() {
            stack.removeAt(stack.size - 1)
        }

        fun addResult(prop: ImmutableProp, value: Any?) {
            if (value === UNLOADED) {
                columnIndex++
                return
            }
            val props = ArrayList<ImmutableProp>(stack.size + 1)
            props.addAll(stack)
            props.add(prop)
            val item: MutationItem = ChainedMutationItemImpl(
                java.util.Collections.unmodifiableList(props),
                value,
                columnIndex++
            )
            results.add(item)
        }

        fun toMutationItems(): List<MutationItem> {
            return java.util.Collections.unmodifiableList(results)
        }

        companion object {
            val UNLOADED = Any()
        }
    }
}
