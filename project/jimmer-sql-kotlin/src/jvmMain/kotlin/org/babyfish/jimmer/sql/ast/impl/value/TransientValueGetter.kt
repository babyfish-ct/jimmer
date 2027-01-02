package org.babyfish.jimmer.sql.ast.impl.value

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor

class TransientValueGetter(
    sqlClient: JSqlClientImplementor,
    private val props: List<ImmutableProp>
) : AbstractValueGetter(sqlClient, props[props.size - 1]) {

    private val hash: Int = props.hashCode()

    override fun getRaw(row: Any?): Any? {
        var current = row
        for (prop in props) {
            if (current == null) {
                return null
            }
            current = (current as ImmutableSpi).__get(prop.id)
        }
        return current
    }

    override fun hashCode(): Int = hash

    override fun equals(obj: Any?): Boolean {
        if (this === obj) {
            return true
        }
        if (obj !is TransientValueGetter) {
            return false
        }
        return hash == obj.hash && props == obj.props
    }

    override fun toString(): String =
        props.joinToString(".") { it.name }

    override val valueProp: ImmutableProp
        get() = props[props.size - 1]

    override val columnName: String?
        get() = null

    override val isForeignKey: Boolean
        get() = false

    override val isNullable: Boolean
        get() = props.any { it.isNullable }

    override fun renderTo(builder: AbstractSqlBuilder<*>) {
        throw IllegalStateException(
            "TransientValueGetter cannot be rendered"
        )
    }
}
