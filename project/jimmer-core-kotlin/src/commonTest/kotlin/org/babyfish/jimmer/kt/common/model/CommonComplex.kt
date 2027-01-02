package org.babyfish.jimmer.kt.common.model

import org.babyfish.jimmer.Immutable

@Immutable
interface CommonComplex {
    val real: Double
    val image: Double
}
