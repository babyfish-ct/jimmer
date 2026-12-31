package org.babyfish.jimmer.evaluation

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.runtime.ImmutableSpi

interface Path {

    val parent: Path?

    val source: ImmutableSpi

    val prop: ImmutableProp

    val index: Int

    val isLoaded: Boolean

    val value: Any?
}
