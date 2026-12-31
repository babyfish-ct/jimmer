package org.babyfish.jimmer.json.converter

open class LongToStringConverter : Converter<Long, String> {

    override fun output(value: Long): String = value.toString()

    open fun output(value: Long?): String = value!!.toString()

    override fun input(jsonValue: String): Long = jsonValue.toLong()
}
