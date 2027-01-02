package org.babyfish.jimmer.runtime

import org.babyfish.jimmer.meta.ImmutableType

expect fun produceImmutable(type: ImmutableType, block: (Any?) -> Unit): Any?
