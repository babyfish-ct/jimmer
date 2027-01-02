package org.babyfish.jimmer.sql.ast.impl.value

import org.babyfish.jimmer.ImmutableObjects
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.runtime.ImmutableSpi
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import java.util.ArrayList
import java.util.function.Supplier

class ScalarPropertyGetter private constructor(
    private val sqlClient: JSqlClientImplementor,
    alias: String?,
    prop: ImmutableProp,
    valueGetter: ValueGetter
) : AbstractPropertyGetter(alias, prop, valueGetter) {

    override fun get(value: Any?): Any? {
        val spi = value as ImmutableSpi
        val propId = prop.id
        if (prop.isDiscriminator && !spi.__isLoaded(propId)) {
            val discriminatorValue = ImmutableObjects.getDiscriminator(spi)
            if (discriminatorValue != null) {
                return valueGetter.get(discriminatorValue)
            }
        }
        if (spi.__isLoaded(propId)) {
            return valueGetter.get(spi.__get(propId))
        }
        val valueRef = sqlClient.getDefaultValueRef(prop)
        if (valueRef != null) {
            val v = valueRef.value
            val evaluatedValue: Any? = if (v is Supplier<*>) v.get() else v
            return valueGetter.get(evaluatedValue)
        }
        return spi.__get(propId)
    }

    override fun toStringPrefix(): String = prop.name

    companion object {

        @JvmStatic
        fun getters(
            sqlClient: JSqlClientImplementor,
            alias: String?,
            prop: ImmutableProp,
            valueGetters: List<ValueGetter>
        ): List<PropertyGetter> {
            val propertyGetters = ArrayList<PropertyGetter>(valueGetters.size)
            for (valueGetter in valueGetters) {
                propertyGetters.add(ScalarPropertyGetter(sqlClient, alias, prop, valueGetter))
            }
            return propertyGetters
        }
    }
}
