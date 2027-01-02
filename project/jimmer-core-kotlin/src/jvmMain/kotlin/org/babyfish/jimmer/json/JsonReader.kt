package org.babyfish.jimmer.json

import java.io.InputStream
import java.io.Reader

interface JsonReader<T> {

    @Throws(Exception::class)
    fun read(json: String): T

    @Throws(Exception::class)
    fun read(json: ByteArray): T

    @Throws(Exception::class)
    fun read(reader: Reader): T

    @Throws(Exception::class)
    fun read(inputStream: InputStream): T
}
