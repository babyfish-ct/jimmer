package org.babyfish.jimmer.json.converter

open class LongToStringConverter : Converter<Long, String> {

    override fun output(value: Long): String = java.lang.Long.toString(value)

    open fun output(value: Long?): String = java.lang.Long.toString(value!!)

    override fun input(jsonValue: String): Long = java.lang.Long.parseLong(jsonValue)
}
