package org.babyfish.jimmer.json.converter

expect open class LongListToStringListConverter() :
    Converter<List<Long>, List<String>> {

    override fun output(value: List<Long>): List<String>

    override fun input(jsonValue: List<String>): List<Long>
}
