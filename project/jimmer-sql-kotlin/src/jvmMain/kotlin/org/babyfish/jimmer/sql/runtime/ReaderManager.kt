package org.babyfish.jimmer.sql.runtime

import org.babyfish.jimmer.Dto
import org.babyfish.jimmer.DraftConsumerUncheckedException
import org.babyfish.jimmer.impl.util.CollectionUtils
import org.babyfish.jimmer.impl.util.PropCache
import org.babyfish.jimmer.impl.util.TypeCache
import org.babyfish.jimmer.meta.EmbeddedLevel
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.TargetLevel
import org.babyfish.jimmer.runtime.DraftSpi
import org.babyfish.jimmer.sql.Serialized
import org.babyfish.jimmer.sql.association.Association
import org.babyfish.jimmer.sql.association.meta.AssociationType
import org.babyfish.jimmer.sql.dialect.Dialect
import org.babyfish.jimmer.sql.exception.ExecutionException
import org.babyfish.jimmer.sql.fetcher.DtoMetadata
import org.babyfish.jimmer.sql.meta.FormulaTemplate
import org.babyfish.jimmer.sql.meta.SqlTemplate
import java.lang.reflect.ParameterizedType
import java.lang.reflect.Type
import java.math.BigDecimal
import java.math.BigInteger
import java.nio.ByteBuffer
import java.sql.Blob
import java.sql.ResultSet
import java.sql.SQLException
import java.sql.Timestamp
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZonedDateTime
import java.util.UUID

@Suppress("UNCHECKED_CAST")
private fun <T> arrayClassOf(elementType: Class<T>): Class<Array<T>> =
    java.lang.reflect.Array.newInstance(elementType, 0).javaClass as Class<Array<T>>

private val BOXED_BYTE_ARRAY_CLASS: Class<Array<Byte>> = arrayClassOf(Byte::class.javaObjectType)
private val BOXED_SHORT_ARRAY_CLASS: Class<Array<Short>> = arrayClassOf(Short::class.javaObjectType)
private val BOXED_INT_ARRAY_CLASS: Class<Array<Int>> = arrayClassOf(Int::class.javaObjectType)
private val BOXED_LONG_ARRAY_CLASS: Class<Array<Long>> = arrayClassOf(Long::class.javaObjectType)
private val BOXED_FLOAT_ARRAY_CLASS: Class<Array<Float>> = arrayClassOf(Float::class.javaObjectType)
private val BOXED_DOUBLE_ARRAY_CLASS: Class<Array<Double>> = arrayClassOf(Double::class.javaObjectType)
private val BOXED_STRING_ARRAY_CLASS: Class<Array<String>> = arrayClassOf(String::class.java)
private val BOXED_UUID_ARRAY_CLASS: Class<Array<UUID>> = arrayClassOf(UUID::class.java)

open class ReaderManager(private val sqlClient: JSqlClientImplementor) {

    private val typeReaderCache: TypeCache<Reader<*>?> =
        TypeCache({ createTypeReader(it) }, true)

    private val propReaderCache: PropCache<Reader<*>?> =
        PropCache({ createPropReader(it) }, true)

    private val viewReaderCache: ClassValue<Reader<*>> = object : ClassValue<Reader<*>>() {
        override fun computeValue(type: Class<*>): Reader<*> = createViewReader(type)
    }

    open fun reader(type: Class<*>): Reader<*>? {
        val immutableType = ImmutableType.tryGet(type)
        return if (immutableType != null) reader(immutableType) else scalarReader(type)
    }

    open fun viewReader(metadata: DtoMetadata<*, *>): Reader<*> {
        return viewReaderCache.get(metadata.getDtoType())
    }

    open fun reader(type: ImmutableType): Reader<*>? {
        return typeReaderCache.get(type)
    }

    open fun reader(prop: ImmutableProp): Reader<*>? {
        return propReaderCache.get(prop)
    }

    @Suppress("UNCHECKED_CAST")
    private fun createViewReader(viewType: Class<*>): Reader<*> {
        return Readers.createFetcherReader(
            sqlClient,
            DtoMetadata.of<Any, Dto<Any>>(viewType as Class<Dto<Any>>).getFetcher()
        )
    }

    private fun createPropReader(prop: ImmutableProp): Reader<*>? {
        if (prop.isColumnDefinition) {
            if (prop.isEmbedded(EmbeddedLevel.SCALAR)) {
                return FixedEmbeddedReader(prop.targetType!!, this)
            }
            if (prop.isReference(TargetLevel.ENTITY)) {
                return ReferenceReader(prop, this)
            }
            return scalarReader(prop)
        } else if (prop.declaringType.isEmbeddable) {
            return scalarReader(prop)
        }

        val idViewBaseProp = prop.idViewBaseProp
        if (idViewBaseProp != null && idViewBaseProp.isColumnDefinition) {
            return ReferenceIdViewReader(prop, this)
        }

        val template = prop.sqlTemplate
        if (template is FormulaTemplate) {
            return scalarReader(prop)
        }
        return null
    }

    private fun createTypeReader(immutableType: ImmutableType): Reader<*>? {
        if (immutableType.isEmbeddable) {
            return FixedEmbeddedReader(immutableType, this)
        }
        if (immutableType is AssociationType) {
            return AssociationReader(immutableType, this)
        }
        if (!immutableType.isEntity) {
            return null
        }
        val nonIdReaderMap = LinkedHashMap<ImmutableProp, Reader<*>>()
        var idReader: Reader<*>? = null
        for (prop in immutableType.selectableProps.values) {
            if (prop.isId) {
                idReader = reader(prop)
            } else {
                val idViewProp = prop.idViewProp
                if (idViewProp != null) {
                    nonIdReaderMap[idViewProp] = reader(idViewProp)!!
                } else {
                    nonIdReaderMap[prop] = reader(prop)!!
                }
            }
        }
        return ObjectReader(
            immutableType,
            idReader!!,
            nonIdReaderMap,
            ObjectReader.discriminatorReader(sqlClient, immutableType),
            null,
            null,
            null
        )
    }

    private fun scalarReader(prop: ImmutableProp): Reader<*> {
        val immutableType = prop.targetType
        if (immutableType != null && immutableType.isEmbeddable) {
            return FixedEmbeddedReader(immutableType, this)
        }
        val scalarProvider = sqlClient.getScalarProvider<Any, Any>(prop)
        if (scalarProvider != null) {
            return scalarProviderReader(scalarProvider)
        }
        if (sqlClient.dialect.isArraySupported()) {
            val returnClass = prop.returnClass
            if (prop.getAnnotation(Serialized::class.java) == null &&
                (returnClass == List::class.java || returnClass == Collection::class.java)
            ) {
                val genericType = prop.genericType
                if (genericType is ParameterizedType) {
                    val argumentType = genericType.actualTypeArguments[0]
                    if (argumentType is Class<*>) {
                        val reader = SIMPLE_LIST_READER_MAP[argumentType]
                        if (reader != null) {
                            return reader
                        }
                    }
                }
            }
        }
        return scalarReader(prop.returnClass)
    }

    private fun scalarReader(type: Class<*>): Reader<*> {
        val scalarProvider = sqlClient.getScalarProvider<Any, Any>(type as Class<Any>)
        if (scalarProvider != null) {
            return scalarProviderReader(scalarProvider)
        }
        val immutableType = ImmutableType.tryGet(type)
        if (immutableType != null && immutableType.isEmbeddable) {
            return FixedEmbeddedReader(immutableType, this)
        }
        val reader = baseReader(type)
            ?: throw IllegalArgumentException(
                "No scalar provider for customized scalar type \"" +
                    type.name +
                    "\""
            )
        return reader
    }

    @Suppress("UNCHECKED_CAST")
    private fun scalarProviderReader(scalarProvider: ScalarProvider<*, *>): Reader<*> {
        val reader: Reader<*>
        if (scalarProvider.isJsonScalar()) {
            reader = scalarProvider.reader() ?: JsonReader(sqlClient.dialect)
        } else {
            val sqlType = scalarProvider.sqlType
            reader = baseReader(sqlType)
                ?: unknownSqlTypeReader(sqlType, scalarProvider, sqlClient.dialect)
        }
        return CustomizedScalarReader(
            scalarProvider as ScalarProvider<Any?, Any?>,
            reader as Reader<Any?>
        )
    }

    private fun baseReader(type: Class<*>): Reader<*>? {
        if (type.isArray) {
            return if (type == ByteArray::class.java || sqlClient.dialect.isArraySupported()) {
                BASE_READER_MAP[type]
            } else {
                null
            }
        }
        return BASE_READER_MAP[type]
    }

    private abstract class SingleColumnReader<T> : Reader<T> {
        override fun skip(ctx: Reader.Context) {
            ctx.col()
        }
    }

    private class ByteArrayReader : SingleColumnReader<ByteArray?>() {

        @Throws(SQLException::class)
        override fun read(rs: ResultSet, ctx: Reader.Context): ByteArray? =
            rs.getBytes(ctx.col())
    }

    private class BoxedByteArrayReader : SingleColumnReader<Array<Byte>?>() {

        @Throws(SQLException::class)
        override fun read(rs: ResultSet, ctx: Reader.Context): Array<Byte>? =
            ctx.getDialect().getArray(rs, ctx.col(), BOXED_BYTE_ARRAY_CLASS)
    }

    private class ByteListReader : SingleColumnReader<List<Byte>?>() {

        @Throws(SQLException::class)
        override fun read(rs: ResultSet, ctx: Reader.Context): List<Byte>? =
            CollectionUtils.toListOrNull(ctx.getDialect().getArray(rs, ctx.col(), BOXED_BYTE_ARRAY_CLASS))
    }

    private class ShortArrayReader : SingleColumnReader<ShortArray?>() {

        @Throws(SQLException::class)
        override fun read(rs: ResultSet, ctx: Reader.Context): ShortArray? =
            toPrimitive(ctx.getDialect().getArray(rs, ctx.col(), BOXED_SHORT_ARRAY_CLASS))
    }

    private class BoxedShortArrayReader : SingleColumnReader<Array<Short>?>() {

        @Throws(SQLException::class)
        override fun read(rs: ResultSet, ctx: Reader.Context): Array<Short>? =
            ctx.getDialect().getArray(rs, ctx.col(), BOXED_SHORT_ARRAY_CLASS)
    }

    private class ShortListReader : SingleColumnReader<List<Short>?>() {

        @Throws(SQLException::class)
        override fun read(rs: ResultSet, ctx: Reader.Context): List<Short>? =
            CollectionUtils.toListOrNull(ctx.getDialect().getArray(rs, ctx.col(), BOXED_SHORT_ARRAY_CLASS))
    }

    private class IntArrayReader : SingleColumnReader<IntArray?>() {

        @Throws(SQLException::class)
        override fun read(rs: ResultSet, ctx: Reader.Context): IntArray? =
            toPrimitive(ctx.getDialect().getArray(rs, ctx.col(), BOXED_INT_ARRAY_CLASS))
    }

    private class BoxedIntArrayReader : SingleColumnReader<Array<Int>?>() {

        @Throws(SQLException::class)
        override fun read(rs: ResultSet, ctx: Reader.Context): Array<Int>? =
            ctx.getDialect().getArray(rs, ctx.col(), BOXED_INT_ARRAY_CLASS)
    }

    private class IntListReader : SingleColumnReader<List<Int>?>() {

        @Throws(SQLException::class)
        override fun read(rs: ResultSet, ctx: Reader.Context): List<Int>? =
            CollectionUtils.toListOrNull(ctx.getDialect().getArray(rs, ctx.col(), BOXED_INT_ARRAY_CLASS))
    }

    private class LongArrayReader : SingleColumnReader<LongArray?>() {

        @Throws(SQLException::class)
        override fun read(rs: ResultSet, ctx: Reader.Context): LongArray? =
            toPrimitive(ctx.getDialect().getArray(rs, ctx.col(), BOXED_LONG_ARRAY_CLASS))
    }

    private class BoxedLongArrayReader : SingleColumnReader<Array<Long>?>() {

        @Throws(SQLException::class)
        override fun read(rs: ResultSet, ctx: Reader.Context): Array<Long>? =
            ctx.getDialect().getArray(rs, ctx.col(), BOXED_LONG_ARRAY_CLASS)
    }

    private class LongListReader : SingleColumnReader<List<Long>?>() {

        @Throws(SQLException::class)
        override fun read(rs: ResultSet, ctx: Reader.Context): List<Long>? =
            CollectionUtils.toListOrNull(ctx.getDialect().getArray(rs, ctx.col(), BOXED_LONG_ARRAY_CLASS))
    }

    private class FloatArrayReader : SingleColumnReader<FloatArray?>() {

        @Throws(SQLException::class)
        override fun read(rs: ResultSet, ctx: Reader.Context): FloatArray? =
            toPrimitive(ctx.getDialect().getArray(rs, ctx.col(), BOXED_FLOAT_ARRAY_CLASS))
    }

    private class BoxedFloatArrayReader : SingleColumnReader<Array<Float>?>() {

        @Throws(SQLException::class)
        override fun read(rs: ResultSet, ctx: Reader.Context): Array<Float>? =
            ctx.getDialect().getArray(rs, ctx.col(), BOXED_FLOAT_ARRAY_CLASS)
    }

    private class FloatListReader : SingleColumnReader<List<Float>?>() {

        @Throws(SQLException::class)
        override fun read(rs: ResultSet, ctx: Reader.Context): List<Float>? =
            CollectionUtils.toListOrNull(ctx.getDialect().getArray(rs, ctx.col(), BOXED_FLOAT_ARRAY_CLASS))
    }

    private class DoubleArrayReader : SingleColumnReader<DoubleArray?>() {

        @Throws(SQLException::class)
        override fun read(rs: ResultSet, ctx: Reader.Context): DoubleArray? =
            toPrimitive(ctx.getDialect().getArray(rs, ctx.col(), BOXED_DOUBLE_ARRAY_CLASS))
    }

    private class BoxedDoubleArrayReader : SingleColumnReader<Array<Double>?>() {

        @Throws(SQLException::class)
        override fun read(rs: ResultSet, ctx: Reader.Context): Array<Double>? =
            ctx.getDialect().getArray(rs, ctx.col(), BOXED_DOUBLE_ARRAY_CLASS)
    }

    private class DoubleListReader : SingleColumnReader<List<Double>?>() {

        @Throws(SQLException::class)
        override fun read(rs: ResultSet, ctx: Reader.Context): List<Double>? =
            CollectionUtils.toListOrNull(ctx.getDialect().getArray(rs, ctx.col(), BOXED_DOUBLE_ARRAY_CLASS))
    }

    private class StringArrayReader : SingleColumnReader<Array<String>?>() {

        @Throws(SQLException::class)
        override fun read(rs: ResultSet, ctx: Reader.Context): Array<String>? =
            ctx.getDialect().getArray(rs, ctx.col(), BOXED_STRING_ARRAY_CLASS)
    }

    private class StringListReader : SingleColumnReader<List<String>?>() {

        @Throws(SQLException::class)
        override fun read(rs: ResultSet, ctx: Reader.Context): List<String>? =
            CollectionUtils.toListOrNull(ctx.getDialect().getArray(rs, ctx.col(), BOXED_STRING_ARRAY_CLASS))
    }

    private class UUIDArrayReader : SingleColumnReader<Array<UUID>?>() {

        @Throws(SQLException::class)
        override fun read(rs: ResultSet, ctx: Reader.Context): Array<UUID>? =
            ctx.getDialect().getArray(rs, ctx.col(), BOXED_UUID_ARRAY_CLASS)
    }

    private class UUIDListReader : SingleColumnReader<List<UUID>?>() {

        @Throws(SQLException::class)
        override fun read(rs: ResultSet, ctx: Reader.Context): List<UUID>? =
            CollectionUtils.toListOrNull(ctx.getDialect().getArray(rs, ctx.col(), BOXED_UUID_ARRAY_CLASS))
    }

    private class BooleanReader : SingleColumnReader<Boolean?>() {

        @Throws(SQLException::class)
        override fun read(rs: ResultSet, ctx: Reader.Context): Boolean? {
            val value = rs.getBoolean(ctx.col())
            if (!value && rs.wasNull()) {
                return null
            }
            return value
        }
    }

    private class CharReader : SingleColumnReader<Char?>() {

        @Throws(SQLException::class)
        override fun read(rs: ResultSet, ctx: Reader.Context): Char? {
            val str = rs.getString(ctx.col())
            return if (str != null) str[0] else null
        }
    }

    private class ByteReader : SingleColumnReader<Byte?>() {

        @Throws(SQLException::class)
        override fun read(rs: ResultSet, ctx: Reader.Context): Byte? {
            val value = rs.getByte(ctx.col())
            if (value.toInt() == 0 && rs.wasNull()) {
                return null
            }
            return value
        }
    }

    private class ShortReader : SingleColumnReader<Short?>() {

        @Throws(SQLException::class)
        override fun read(rs: ResultSet, ctx: Reader.Context): Short? {
            val value = rs.getShort(ctx.col())
            if (value.toInt() == 0 && rs.wasNull()) {
                return null
            }
            return value
        }
    }

    private class IntReader : SingleColumnReader<Int?>() {

        @Throws(SQLException::class)
        override fun read(rs: ResultSet, ctx: Reader.Context): Int? {
            val value = rs.getInt(ctx.col())
            if (value == 0 && rs.wasNull()) {
                return null
            }
            return value
        }
    }

    private class LongReader : SingleColumnReader<Long?>() {

        @Throws(SQLException::class)
        override fun read(rs: ResultSet, ctx: Reader.Context): Long? {
            val value = rs.getLong(ctx.col())
            if (value == 0L && rs.wasNull()) {
                return null
            }
            return value
        }
    }

    private class FloatReader : SingleColumnReader<Float?>() {

        @Throws(SQLException::class)
        override fun read(rs: ResultSet, ctx: Reader.Context): Float? {
            val value = rs.getFloat(ctx.col())
            if (value == 0f && rs.wasNull()) {
                return null
            }
            return value
        }
    }

    private class DoubleReader : SingleColumnReader<Double?>() {

        @Throws(SQLException::class)
        override fun read(rs: ResultSet, ctx: Reader.Context): Double? {
            val value = rs.getDouble(ctx.col())
            if (value == 0.0 && rs.wasNull()) {
                return null
            }
            return value
        }
    }

    private class BigIntegerReader : SingleColumnReader<BigInteger?>() {

        @Throws(SQLException::class)
        override fun read(rs: ResultSet, ctx: Reader.Context): BigInteger? {
            val decimal = rs.getBigDecimal(ctx.col())
            return decimal?.toBigInteger()
        }
    }

    private class BigDecimalReader : SingleColumnReader<BigDecimal?>() {

        @Throws(SQLException::class)
        override fun read(rs: ResultSet, ctx: Reader.Context): BigDecimal? =
            rs.getBigDecimal(ctx.col())
    }

    private class StringReader : SingleColumnReader<String?>() {

        @Throws(SQLException::class)
        override fun read(rs: ResultSet, ctx: Reader.Context): String? =
            rs.getString(ctx.col())
    }

    private class UUIDReader : SingleColumnReader<UUID?>() {

        @Throws(SQLException::class)
        override fun read(rs: ResultSet, ctx: Reader.Context): UUID? {
            val obj = rs.getObject(ctx.col())
            if (obj == null) {
                return null
            }
            if (obj is ByteArray) {
                val byteBuffer = ByteBuffer.wrap(obj)
                val high = byteBuffer.getLong()
                val low = byteBuffer.getLong()
                return UUID(high, low)
            }
            return UUID.fromString(obj.toString())
        }
    }

    private class BlobReader : SingleColumnReader<Blob?>() {

        @Throws(SQLException::class)
        override fun read(rs: ResultSet, ctx: Reader.Context): Blob? =
            rs.getBlob(ctx.col())
    }

    private class SqlDateReader : SingleColumnReader<java.sql.Date?>() {

        @Throws(SQLException::class)
        override fun read(rs: ResultSet, ctx: Reader.Context): java.sql.Date? =
            rs.getDate(ctx.col())
    }

    private class SqlTimeReader : SingleColumnReader<java.sql.Time?>() {

        @Throws(SQLException::class)
        override fun read(rs: ResultSet, ctx: Reader.Context): java.sql.Time? =
            rs.getTime(ctx.col())
    }

    private class SqlTimestampReader : SingleColumnReader<java.sql.Timestamp?>() {

        @Throws(SQLException::class)
        override fun read(rs: ResultSet, ctx: Reader.Context): java.sql.Timestamp? =
            ctx.getDialect().getTimestamp(rs, ctx.col())
    }

    private class DateReader : SingleColumnReader<java.util.Date?>() {

        @Throws(SQLException::class)
        override fun read(rs: ResultSet, ctx: Reader.Context): java.util.Date? {
            val timestamp = ctx.getDialect().getTimestamp(rs, ctx.col())
            return if (timestamp != null) {
                java.util.Date.from(timestamp.toInstant())
            } else {
                null
            }
        }
    }

    private class LocalDateReader : SingleColumnReader<LocalDate?>() {

        @Throws(SQLException::class)
        override fun read(rs: ResultSet, ctx: Reader.Context): LocalDate? {
            val timestamp = ctx.getDialect().getTimestamp(rs, ctx.col())
            return if (timestamp != null) {
                LocalDateTime.ofInstant(timestamp.toInstant(), ctx.getZoneId()).toLocalDate()
            } else {
                null
            }
        }
    }

    private class LocalTimeReader : SingleColumnReader<LocalTime?>() {

        @Throws(SQLException::class)
        override fun read(rs: ResultSet, ctx: Reader.Context): LocalTime? {
            val timestamp = ctx.getDialect().getTimestamp(rs, ctx.col())
            return if (timestamp != null) {
                LocalDateTime.ofInstant(timestamp.toInstant(), ctx.getZoneId()).toLocalTime()
            } else {
                null
            }
        }
    }

    private class LocalDateTimeReader : SingleColumnReader<LocalDateTime?>() {

        @Throws(SQLException::class)
        override fun read(rs: ResultSet, ctx: Reader.Context): LocalDateTime? {
            val timestamp = ctx.getDialect().getTimestamp(rs, ctx.col())
            return if (timestamp != null) {
                LocalDateTime.ofInstant(timestamp.toInstant(), ctx.getZoneId())
            } else {
                null
            }
        }
    }

    private class OffsetDateTimeReader : SingleColumnReader<OffsetDateTime?>() {

        @Throws(SQLException::class)
        override fun read(rs: ResultSet, ctx: Reader.Context): OffsetDateTime? {
            val timestamp = ctx.getDialect().getTimestamp(rs, ctx.col())
            return if (timestamp != null) {
                OffsetDateTime.ofInstant(timestamp.toInstant(), ctx.getZoneId())
            } else {
                null
            }
        }
    }

    private class ZonedDateTimeReader : SingleColumnReader<ZonedDateTime?>() {

        @Throws(SQLException::class)
        override fun read(rs: ResultSet, ctx: Reader.Context): ZonedDateTime? {
            val timestamp = ctx.getDialect().getTimestamp(rs, ctx.col())
            return if (timestamp != null) {
                ZonedDateTime.ofInstant(timestamp.toInstant(), ctx.getZoneId())
            } else {
                null
            }
        }
    }

    private class InstantReader : SingleColumnReader<Instant?>() {

        @Throws(SQLException::class)
        override fun read(rs: ResultSet, ctx: Reader.Context): Instant? {
            val timestamp = rs.getTimestamp(ctx.col())
            return if (timestamp != null) timestamp.toInstant() else null
        }
    }

    private class JsonReader(private val dialect: Dialect) : SingleColumnReader<String?>() {

        @Throws(SQLException::class)
        override fun read(rs: ResultSet, ctx: Reader.Context): String? =
            dialect.baseValueToJson(rs.getObject(ctx.col(), dialect.jsonBaseType))
    }

    private class CustomizedScalarReader<T, S>(
        private val scalarProvider: ScalarProvider<T, S>,
        private val sqlReader: Reader<S>,
    ) : Reader<T?> {

        @Throws(SQLException::class)
        override fun read(rs: ResultSet, ctx: Reader.Context): T? {
            val sqlValue = sqlReader.read(rs, ctx)
            try {
                return if (sqlValue != null) scalarProvider.toScalar(sqlValue) else null
            } catch (ex: Exception) {
                throw ExecutionException(
                    "Cannot convert \"" +
                        sqlValue +
                        "\" to the jvm type \"" +
                        scalarProvider.scalarType +
                        "\" by scalar provider \"" +
                        scalarProvider +
                        "\"",
                    ex
                )
            }
        }

        override fun skip(ctx: Reader.Context) {
            sqlReader.skip(ctx)
        }
    }

    private class ReferenceReader(prop: ImmutableProp, readerManager: ReaderManager) : Reader<Any?> {

        private val targetType: ImmutableType = prop.targetType!!

        private val foreignKeyReader: Reader<*> = readerManager.scalarReader(targetType.idProp)

        @Throws(SQLException::class)
        override fun read(rs: ResultSet, ctx: Reader.Context): Any? {
            val fk = foreignKeyReader.read(rs, ctx)
            if (fk == null) {
                return null
            }
            val spi = targetType.draftFactory.apply(ctx.draftContext(), null) as DraftSpi
            try {
                spi.__set(targetType.idProp.id, fk)
            } catch (ex: Throwable) {
                throw DraftConsumerUncheckedException.rethrow(ex)
            }
            return ctx.resolve(spi)
        }

        override fun skip(ctx: Reader.Context) {
            foreignKeyReader.skip(ctx)
        }
    }

    private class ReferenceIdViewReader(prop: ImmutableProp, readerManager: ReaderManager) : Reader<Any?> {

        private val foreignKeyReader: Reader<*> = readerManager.scalarReader(
            prop.idViewBaseProp!!.targetType!!.idProp
        )

        @Throws(SQLException::class)
        override fun read(rs: ResultSet, ctx: Reader.Context): Any? =
            foreignKeyReader.read(rs, ctx)

        override fun skip(ctx: Reader.Context) {
            foreignKeyReader.skip(ctx)
        }
    }

    private class AssociationReader(
        associationType: AssociationType,
        readerManager: ReaderManager,
    ) : Reader<Association<*, *>> {

        private val sourceReader: Reader<*> = ReferenceReader(associationType.sourceProp, readerManager)

        private val targetReader: Reader<*> = ReferenceReader(associationType.targetProp, readerManager)

        @Throws(SQLException::class)
        override fun read(rs: ResultSet, ctx: Reader.Context): Association<*, *> {
            val source = sourceReader.read(rs, ctx)
            val target = targetReader.read(rs, ctx)
            return Association(source, target)
        }

        override fun skip(ctx: Reader.Context) {
            sourceReader.skip(ctx)
            targetReader.skip(ctx)
        }
    }

    private class FixedEmbeddedReader(
        private val targetType: ImmutableType,
        readerManager: ReaderManager,
    ) : Reader<Any?> {

        private val props: Array<ImmutableProp>

        private val readers: Array<Reader<*>>

        init {
            val map = LinkedHashMap<ImmutableProp, Reader<*>>()
            for (childProp in targetType.props.values) {
                if (childProp.isEmbedded(EmbeddedLevel.SCALAR)) {
                    map[childProp] = FixedEmbeddedReader(childProp.targetType!!, readerManager)
                } else if (!childProp.isFormula) {
                    assert(childProp.sqlTemplate == null) // SQL formula is not supported by embeddable
                    map[childProp] = readerManager.scalarReader(childProp)
                }
            }
            this.props = map.keys.toTypedArray()
            this.readers = map.values.toTypedArray()
        }

        @Throws(SQLException::class)
        override fun read(rs: ResultSet, ctx: Reader.Context): Any? {
            val spi = targetType.draftFactory.apply(ctx.draftContext(), null) as DraftSpi
            var hasNoNull = false
            var hasRequiredNull = false
            try {
                val size = readers.size
                for (i in 0 until size) {
                    val value = readers[i].read(rs, ctx)
                    if (hasRequiredNull) {
                        continue
                    }
                    val prop = props[i]
                    if (value == null) {
                        if (prop.isNullable) {
                            spi.__set(prop.id, null)
                        } else {
                            hasRequiredNull = true
                        }
                    } else {
                        spi.__set(prop.id, value)
                        hasNoNull = true
                    }
                }
            } catch (ex: Throwable) {
                throw DraftConsumerUncheckedException.rethrow(ex)
            }
            return if (hasNoNull && !hasRequiredNull) ctx.resolve(spi) else null
        }

        override fun skip(ctx: Reader.Context) {
            for (reader in readers) {
                reader.skip(ctx)
            }
        }
    }

    companion object {

        private val BASE_READER_MAP: Map<Class<*>, Reader<*>>

        private val SIMPLE_LIST_READER_MAP: Map<Class<*>, Reader<*>>

        private fun unknownSqlTypeReader(
            sqlType: Class<*>,
            provider: ScalarProvider<*, *>,
            dialect: Dialect,
        ): Reader<*> {
            var reader = provider.reader()
            if (reader == null) {
                reader = dialect.unknownReader(sqlType)
                if (reader == null) {
                    throw IllegalStateException(
                        "There is no reader for unknown type \"" +
                            sqlType.name +
                            "\" in both \"" +
                            ScalarProvider::class.java.name +
                            "\" and \"" +
                            dialect.javaClass.name +
                            "\""
                    )
                }
            }
            return reader
        }

        init {
            val baseReaderMap = HashMap<Class<*>, Reader<*>>()
            baseReaderMap[Boolean::class.java] = BooleanReader()
            baseReaderMap[Boolean::class.javaObjectType] = BooleanReader()
            baseReaderMap[Char::class.java] = CharReader()
            baseReaderMap[Char::class.javaObjectType] = CharReader()
            baseReaderMap[Byte::class.java] = ByteReader()
            baseReaderMap[Byte::class.javaObjectType] = ByteReader()
            baseReaderMap[ByteArray::class.java] = ByteArrayReader()
            baseReaderMap[BOXED_BYTE_ARRAY_CLASS] = BoxedByteArrayReader()
            baseReaderMap[Short::class.java] = ShortReader()
            baseReaderMap[Short::class.javaObjectType] = ShortReader()
            baseReaderMap[ShortArray::class.java] = ShortArrayReader()
            baseReaderMap[BOXED_SHORT_ARRAY_CLASS] = BoxedShortArrayReader()
            baseReaderMap[Int::class.java] = IntReader()
            baseReaderMap[Int::class.javaObjectType] = IntReader()
            baseReaderMap[IntArray::class.java] = IntArrayReader()
            baseReaderMap[BOXED_INT_ARRAY_CLASS] = BoxedIntArrayReader()
            baseReaderMap[Long::class.java] = LongReader()
            baseReaderMap[Long::class.javaObjectType] = LongReader()
            baseReaderMap[LongArray::class.java] = LongArrayReader()
            baseReaderMap[BOXED_LONG_ARRAY_CLASS] = BoxedLongArrayReader()
            baseReaderMap[Float::class.java] = FloatReader()
            baseReaderMap[Float::class.javaObjectType] = FloatReader()
            baseReaderMap[FloatArray::class.java] = FloatArrayReader()
            baseReaderMap[BOXED_FLOAT_ARRAY_CLASS] = BoxedFloatArrayReader()
            baseReaderMap[Double::class.java] = DoubleReader()
            baseReaderMap[Double::class.javaObjectType] = DoubleReader()
            baseReaderMap[DoubleArray::class.java] = DoubleArrayReader()
            baseReaderMap[BOXED_DOUBLE_ARRAY_CLASS] = BoxedDoubleArrayReader()
            baseReaderMap[BigInteger::class.java] = BigIntegerReader()
            baseReaderMap[BigDecimal::class.java] = BigDecimalReader()
            baseReaderMap[String::class.java] = StringReader()
            baseReaderMap[BOXED_STRING_ARRAY_CLASS] = StringArrayReader()
            baseReaderMap[UUID::class.java] = UUIDReader()
            baseReaderMap[BOXED_UUID_ARRAY_CLASS] = UUIDArrayReader()
            baseReaderMap[Blob::class.java] = BlobReader()
            baseReaderMap[java.sql.Date::class.java] = SqlDateReader()
            baseReaderMap[java.sql.Time::class.java] = SqlTimeReader()
            baseReaderMap[java.sql.Timestamp::class.java] = SqlTimestampReader()
            baseReaderMap[java.util.Date::class.java] = DateReader()
            baseReaderMap[LocalDate::class.java] = LocalDateReader()
            baseReaderMap[LocalTime::class.java] = LocalTimeReader()
            baseReaderMap[LocalDateTime::class.java] = LocalDateTimeReader()
            baseReaderMap[OffsetDateTime::class.java] = OffsetDateTimeReader()
            baseReaderMap[ZonedDateTime::class.java] = ZonedDateTimeReader()
            baseReaderMap[Instant::class.java] = InstantReader()
            BASE_READER_MAP = baseReaderMap

            val simpleListReaderMap = HashMap<Class<*>, Reader<*>>()
            simpleListReaderMap[Byte::class.javaObjectType] = ByteListReader()
            simpleListReaderMap[Short::class.javaObjectType] = ShortListReader()
            simpleListReaderMap[Int::class.javaObjectType] = IntListReader()
            simpleListReaderMap[Long::class.javaObjectType] = LongListReader()
            simpleListReaderMap[Float::class.javaObjectType] = FloatListReader()
            simpleListReaderMap[Double::class.javaObjectType] = DoubleListReader()
            simpleListReaderMap[String::class.java] = StringListReader()
            simpleListReaderMap[UUID::class.java] = UUIDListReader()
            SIMPLE_LIST_READER_MAP = simpleListReaderMap
        }
    }
}

private fun toPrimitive(arr: Array<Short>?): ShortArray? {
    if (arr == null) {
        return null
    }
    val newArr = ShortArray(arr.size)
    for (i in arr.indices.reversed()) {
        newArr[i] = arr[i]
    }
    return newArr
}

private fun toPrimitive(arr: Array<Int>?): IntArray? {
    if (arr == null) {
        return null
    }
    val newArr = IntArray(arr.size)
    for (i in arr.indices.reversed()) {
        newArr[i] = arr[i]
    }
    return newArr
}

private fun toPrimitive(arr: Array<Long>?): LongArray? {
    if (arr == null) {
        return null
    }
    val newArr = LongArray(arr.size)
    for (i in arr.indices.reversed()) {
        newArr[i] = arr[i]
    }
    return newArr
}

private fun toPrimitive(arr: Array<Float>?): FloatArray? {
    if (arr == null) {
        return null
    }
    val newArr = FloatArray(arr.size)
    for (i in arr.indices.reversed()) {
        newArr[i] = arr[i]
    }
    return newArr
}

private fun toPrimitive(arr: Array<Double>?): DoubleArray? {
    if (arr == null) {
        return null
    }
    val newArr = DoubleArray(arr.size)
    for (i in arr.indices.reversed()) {
        newArr[i] = arr[i]
    }
    return newArr
}
