package org.babyfish.jimmer.sql.cache

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType

expect interface RemoteKeyPrefixProvider {

    open fun typeKeyPrefix(type: ImmutableType): String

    open fun propKeyPrefix(prop: ImmutableProp): String

    companion object {
        val DEFAULT: RemoteKeyPrefixProvider
    }
}
