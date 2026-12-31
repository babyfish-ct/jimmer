package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.ImmutableObjects
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.TargetLevel
import org.babyfish.jimmer.runtime.ImmutableSpi

object Keys {

    @JvmStatic
    fun matchingKeyOf(spi: ImmutableSpi, keyProps: Collection<ImmutableProp>): Any? =
        keyOf(spi, MutationKeys.matchingKeyProps(spi.__type(), keyProps))

    @JvmStatic
    fun keyOf(spi: ImmutableSpi, keyProps: Collection<ImmutableProp>): Any? {
        if (keyProps.size == 1) {
            val keyProp = keyProps.iterator().next()
            var o = valueOf(spi, keyProp)
            if (o != null && keyProp.isReference(TargetLevel.PERSISTENT)) {
                o = (o as ImmutableSpi).__get(keyProp.targetType.idProp.id)
            }
            return o
        }
        val arr = arrayOfNulls<Any?>(keyProps.size)
        var index = 0
        for (keyProp in keyProps) {
            var o = valueOf(spi, keyProp)
            if (o != null && keyProp.isReference(TargetLevel.PERSISTENT)) {
                o = (o as ImmutableSpi).__get(keyProp.targetType.idProp.id)
            }
            arr[index++] = o
        }
        return Tuples.valueOf(arr)
    }

    @JvmStatic
    fun valueOf(spi: ImmutableSpi, prop: ImmutableProp): Any? {
        if (prop.isLogicalDeleted && !spi.__isLoaded(prop.id)) {
            val info = spi.__type().logicalDeletedInfo
            assert(info != null)
            return info!!.allocateInitializedValue()
        }
        if (prop.isDiscriminator && !spi.__isLoaded(prop.id)) {
            val value = ImmutableObjects.getDiscriminator(spi)
            if (value != null) {
                return value
            }
        }
        return spi.__get(prop.id)
    }
}
