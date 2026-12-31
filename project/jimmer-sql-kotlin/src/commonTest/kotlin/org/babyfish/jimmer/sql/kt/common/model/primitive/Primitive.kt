package org.babyfish.jimmer.sql.kt.common.model.primitive

import org.babyfish.jimmer.sql.Entity
import org.babyfish.jimmer.sql.Id
import org.babyfish.jimmer.sql.Table

@Entity
@Table(name = "COMMON_PRIMITIVE")
interface Primitive {

    @Id
    val id: Long

    val booleanValue: Boolean
    val booleanRef: Boolean?

    val charValue: Char
    val charRef: Char?

    val byteValue: Byte
    val byteRef: Byte?

    val shortValue: Short
    val shortRef: Short?

    val intValue: Int
    val intRef: Int?

    val longValue: Long
    val longRef: Long?

    val floatValue: Float
    val floatRef: Float?

    val doubleValue: Double
    val doubleRef: Double?
}
