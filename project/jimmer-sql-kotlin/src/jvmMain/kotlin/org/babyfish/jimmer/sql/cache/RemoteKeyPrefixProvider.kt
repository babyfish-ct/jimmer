package org.babyfish.jimmer.sql.cache

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType

interface RemoteKeyPrefixProvider {

    fun typeKeyPrefix(type: ImmutableType): String =
        type.javaClass.simpleName + '-'

    fun propKeyPrefix(prop: ImmutableProp): String =
        prop.declaringType.javaClass.simpleName + '.' + prop.name + '-'

    companion object {

        @JvmField
        val DEFAULT: RemoteKeyPrefixProvider = object : RemoteKeyPrefixProvider {}
    }
}
