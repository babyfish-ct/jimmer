package org.babyfish.jimmer.kt.common.model

import org.babyfish.jimmer.Immutable

@Immutable
interface CommonScalarModel {
    val id: Long
    val score: Double
    val enabled: Boolean
    val title: String?
    val nullableInt: Int?
}
