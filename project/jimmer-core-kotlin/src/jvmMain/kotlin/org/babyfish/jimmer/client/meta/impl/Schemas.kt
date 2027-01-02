package org.babyfish.jimmer.client.meta.impl

import org.babyfish.jimmer.client.meta.Schema
import org.babyfish.jimmer.json.JsonCodec
import org.babyfish.jimmer.json.Node
import java.io.FilterReader
import java.io.IOException
import java.io.Reader
import java.io.Writer

/** The on-disk format of META-INF/jimmer/client is independent of application JSON settings. */
object Schemas {

    /** @deprecated Use [readServicesFrom]. */
    @Deprecated("Use readServicesFrom(Reader).")
    @JvmField
    val IGNORE_DEFINITIONS: Any = Any()

    @JvmStatic
    @Throws(IOException::class)
    fun writeTo(schema: Schema, writer: Writer) {
        writeTo(schema, writer, JsonCodec.jsonCodec())
    }

    @JvmStatic
    @Throws(IOException::class)
    fun writeTo(schema: Schema, writer: Writer, codec: JsonCodec) {
        try {
            codec.writeTree(writer, SchemaWriter.schema(schema))
            writer.flush()
        } catch (ex: IOException) {
            throw ex
        } catch (ex: RuntimeException) {
            throw ex
        } catch (ex: Exception) {
            throw IOException("Cannot write Jimmer client schema", ex)
        }
    }

    @JvmStatic
    @Throws(IOException::class)
    fun readFrom(reader: Reader): Schema {
        return readFrom(reader, null, JsonCodec.jsonCodec())
    }

    @JvmStatic
    @Throws(IOException::class)
    fun readFrom(reader: Reader, groups: Set<String>?): Schema {
        return readFrom(reader, groups, JsonCodec.jsonCodec())
    }

    @JvmStatic
    @Throws(IOException::class)
    fun readFrom(reader: Reader, groups: Set<String>?, codec: JsonCodec): Schema {
        return SchemaReader(groups).schema(readTree(reader, codec), false)
    }

    @JvmStatic
    @Throws(IOException::class)
    fun readServicesFrom(reader: Reader): Schema {
        return readServicesFrom(reader, JsonCodec.jsonCodec())
    }

    @JvmStatic
    @Throws(IOException::class)
    fun readServicesFrom(reader: Reader, codec: JsonCodec): Schema {
        return SchemaReader(null).schema(readTree(reader, codec), true)
    }

    @Throws(IOException::class)
    private fun readTree(reader: Reader, codec: JsonCodec): Node {
        // Some engines close their input after the end of a JSON document.
        val source: Reader = object : FilterReader(reader) {
            override fun close() {}
        }
        try {
            return codec.treeReader().read(source)
        } catch (ex: IOException) {
            throw ex
        } catch (ex: RuntimeException) {
            throw ex
        } catch (ex: Exception) {
            throw IOException("Cannot read Jimmer client schema", ex)
        }
    }
}
