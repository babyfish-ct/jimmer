package org.babyfish.jimmer.kt.common.model

import org.babyfish.jimmer.Immutable
import org.babyfish.jimmer.json.converter.JsonConverter
import org.babyfish.jimmer.json.converter.LongListToStringListConverter
import org.babyfish.jimmer.json.converter.LongToStringConverter

@Immutable
interface CommonLongData {

    @JsonConverter(LongToStringConverter::class)
    val nonNullValue: Long

    @JsonConverter(LongToStringConverter::class)
    val nullableValue: Long?

    @JsonConverter(LongListToStringListConverter::class)
    val values: List<Long>
}
