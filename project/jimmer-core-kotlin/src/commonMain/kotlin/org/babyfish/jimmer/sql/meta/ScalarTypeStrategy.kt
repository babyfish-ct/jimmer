package org.babyfish.jimmer.sql.meta

import org.babyfish.jimmer.compat.PlatformClass
import org.babyfish.jimmer.meta.ImmutableProp

interface ScalarTypeStrategy {

    fun getOverriddenSqlType(prop: ImmutableProp): PlatformClass<*>?
}
