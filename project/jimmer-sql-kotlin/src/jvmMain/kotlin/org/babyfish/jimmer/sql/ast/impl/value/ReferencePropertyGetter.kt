package org.babyfish.jimmer.sql.ast.impl.value

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.sql.ast.impl.render.AbstractSqlBuilder
import java.util.ArrayList

class ReferencePropertyGetter(
    alias: String?,
    prop: ImmutableProp,
    valueGetter: ValueGetter
) : AbstractPropertyGetter(alias, prop, valueGetter), GetterMetadata {

    private val targetIdProp: ImmutableProp = prop.targetType!!.idProp!!

    override fun get(value: Any?): Any? {
        val spi = value as ImmutableSpi
        val reference = spi.__get(prop.id) as ImmutableSpi?
        if (reference == null) {
            return null
        }
        return valueGetter.get(reference.__get(targetIdProp.id))
    }

    override fun metadata(): GetterMetadata = this

    override fun toStringPrefix(): String =
        prop.name + "." + targetIdProp.name

    override val valueProp: ImmutableProp
        get() = targetIdProp

    override val sqlType: Class<*>
        get() = targetIdProp.returnClass

    override val columnName: String?
        get() = valueGetter.metadata().columnName

    override val isForeignKey: Boolean
        get() = true

    override val isNullable: Boolean
        get() = valueGetter.metadata().isNullable

    override val isJson: Boolean
        get() = false

    override val hasDefaultValue: Boolean
        get() = false

    override val defaultValue: Any?
        get() = null

    override val sqlTypeName: String?
        get() = valueGetter.metadata().sqlTypeName

    override fun renderTo(builder: AbstractSqlBuilder<*>) {
        valueGetter.metadata().renderTo(builder)
    }

    companion object {

        @JvmStatic
        fun getters(
            alias: String?,
            prop: ImmutableProp,
            valueGetters: List<ValueGetter>
        ): List<PropertyGetter> {
            val propertyGetters = ArrayList<PropertyGetter>(valueGetters.size)
            for (valueGetter in valueGetters) {
                propertyGetters.add(ReferencePropertyGetter(alias, prop, valueGetter))
            }
            return propertyGetters
        }
    }
}
