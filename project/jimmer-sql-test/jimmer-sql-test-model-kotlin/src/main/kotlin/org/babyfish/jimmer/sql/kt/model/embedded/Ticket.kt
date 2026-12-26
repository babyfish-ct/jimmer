package org.babyfish.jimmer.sql.kt.model.embedded

import org.babyfish.jimmer.json.converter.JsonConverter
import org.babyfish.jimmer.json.converter.LongToStringConverter
import org.babyfish.jimmer.sql.Embeddable

/**
 * [JsonConverter] is applied through the user-defined annotation [LongAsText]
 */
@Embeddable
interface Ticket {

    @LongAsText
    val number: Long
}

@Target(AnnotationTarget.PROPERTY)
@JsonConverter(LongToStringConverter::class)
annotation class LongAsText
