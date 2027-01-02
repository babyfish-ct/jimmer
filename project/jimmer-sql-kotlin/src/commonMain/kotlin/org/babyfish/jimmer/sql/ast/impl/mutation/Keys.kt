package org.babyfish.jimmer.sql.ast.impl.mutation

import kotlin.jvm.JvmStatic

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.TargetLevel
import org.babyfish.jimmer.meta.immutableObjectGetDiscriminator
import org.babyfish.jimmer.meta.immutablePropIsDiscriminator
import org.babyfish.jimmer.meta.immutablePropIsLogicalDeleted
import org.babyfish.jimmer.meta.immutablePropIsReference
import org.babyfish.jimmer.meta.immutablePropIsDiscriminator
import org.babyfish.jimmer.meta.immutableTypeIdProp
import org.babyfish.jimmer.meta.immutableTypeLogicalDeletedInfo
import org.babyfish.jimmer.meta.logicalDeletedInfoAllocateInitializedValue
import org.babyfish.jimmer.sql.ast.impl.tupleValueOf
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
            if (o != null && immutablePropIsReference(keyProp, TargetLevel.PERSISTENT)) {
                o = (o as ImmutableSpi).__get(immutableTypeIdProp(keyProp.targetType!!).id)
            }
            return o
        }
        val arr = arrayOfNulls<Any?>(keyProps.size)
        var index = 0
        for (keyProp in keyProps) {
            var o = valueOf(spi, keyProp)
            if (o != null && immutablePropIsReference(keyProp, TargetLevel.PERSISTENT)) {
                o = (o as ImmutableSpi).__get(immutableTypeIdProp(keyProp.targetType!!).id)
            }
            arr[index++] = o
        }
        return tupleValueOf(arr)
    }

    @JvmStatic
    fun valueOf(spi: ImmutableSpi, prop: ImmutableProp): Any? {
        if (immutablePropIsLogicalDeleted(prop) && !spi.__isLoaded(prop.id)) {
            val info = immutableTypeLogicalDeletedInfo(spi.__type())
                ?: throw IllegalStateException("Logical deleted info is missing")
            return logicalDeletedInfoAllocateInitializedValue(info)
        }
        if (immutablePropIsDiscriminator(prop) && !spi.__isLoaded(prop.id)) {
            val value = immutableObjectGetDiscriminator(spi)
            if (value != null) {
                return value
            }
        }
        return spi.__get(prop.id)
    }
}
