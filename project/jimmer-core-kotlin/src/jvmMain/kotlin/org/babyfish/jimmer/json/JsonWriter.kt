package org.babyfish.jimmer.json

import java.io.OutputStream
import java.io.Writer

interface JsonWriter<T> {

    fun withDefaultPrettyPrinter(): JsonWriter<T>

    @Throws(Exception::class)
    fun writeAsString(obj: T): String

    @Throws(Exception::class)
    fun writeAsBytes(obj: T): ByteArray

    @Throws(Exception::class)
    fun write(writer: Writer, obj: T)

    @Throws(Exception::class)
    fun write(os: OutputStream, obj: T)
}
