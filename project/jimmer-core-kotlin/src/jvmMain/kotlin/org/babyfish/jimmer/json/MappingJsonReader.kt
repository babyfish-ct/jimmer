package org.babyfish.jimmer.json

import java.io.InputStream
import java.io.Reader
import java.util.function.Function

open class MappingJsonReader<S, T>(
    private val jsonReader: JsonReader<S>,
    private val mapper: Function<S, T>
) : JsonReader<T> {

    @Throws(Exception::class)
    override fun read(json: String): T = mapper.apply(jsonReader.read(json))

    @Throws(Exception::class)
    override fun read(json: ByteArray): T = mapper.apply(jsonReader.read(json))

    @Throws(Exception::class)
    override fun read(reader: Reader): T = mapper.apply(jsonReader.read(reader))

    @Throws(Exception::class)
    override fun read(inputStream: InputStream): T = mapper.apply(jsonReader.read(inputStream))
}
