package org.babyfish.jimmer.meta

import org.babyfish.jimmer.meta.impl.KeyMatcherImpl

actual object KeyMatcherFactory {
    actual fun of(type: ImmutableType, map: Map<String, Set<ImmutableProp>>): KeyMatcher =
        KeyMatcherImpl(type, map)
}
