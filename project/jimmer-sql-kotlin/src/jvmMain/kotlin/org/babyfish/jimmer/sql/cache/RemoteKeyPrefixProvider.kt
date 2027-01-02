package org.babyfish.jimmer.sql.cache

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.immutableTypeJavaClassName

actual interface RemoteKeyPrefixProvider {

    actual open fun typeKeyPrefix(type: ImmutableType): String =
        immutableTypeJavaClassName(type) + '-'

    actual open fun propKeyPrefix(prop: ImmutableProp): String =
        immutableTypeJavaClassName(prop.declaringType) + '.' + prop.name + '-'

    actual companion object {

        @JvmField
        actual val DEFAULT: RemoteKeyPrefixProvider = object : RemoteKeyPrefixProvider {}
    }
}
