package org.babyfish.jimmer.sql

import org.babyfish.jimmer.impl.util.ClassCache
import org.babyfish.jimmer.impl.util.PropCache
import org.babyfish.jimmer.json.JsonCodec
import org.babyfish.jimmer.json.JsonReader
import org.babyfish.jimmer.json.JsonWriter
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.ModelException
import org.babyfish.jimmer.sql.dialect.Dialect
import org.babyfish.jimmer.sql.meta.ScalarTypeStrategy
import org.babyfish.jimmer.sql.runtime.AbstractScalarProvider
import org.babyfish.jimmer.sql.runtime.DbLiteral
import org.babyfish.jimmer.sql.runtime.PropScalarProviderFactory
import org.babyfish.jimmer.sql.runtime.ScalarProvider
import java.lang.reflect.Array as ReflectArray
import java.lang.reflect.Field
import java.lang.reflect.Type
import java.util.Arrays
import java.util.UUID
import java.util.function.Function

class ScalarProviderManager(
    customizedTypeScalarProviderMap: Map<Class<*>, ScalarProvider<*, *>>,
    customizedPropScalarProviderMap: Map<ImmutableProp, ScalarProvider<*, *>>,
    private val propScalarProviderFactory: PropScalarProviderFactory?,
    private val serializedJsonCodec: JsonCodec,
    serializedTypeJsonCodecMap: Map<Class<*>, JsonCodec>,
    serializedPropJsonCodecMap: Map<ImmutableProp, JsonCodec>,
    private val defaultJsonProviderCreator: Function<ImmutableProp?, ScalarProvider<*, *>?>?,
    private val defaultEnumStrategy: EnumType.Strategy,
    private val dialect: Dialect
) : ScalarTypeStrategy {

    private val typeScalarProviderCache: ClassCache<ScalarProvider<*, *>?> =
        ClassCache { createProvider(it) }

    private val propScalarProviderCache: PropCache<ScalarProvider<*, *>?> =
        PropCache({ createProvider(it) }, true)

    private val customizedTypeScalarProviderMap: Map<Class<*>, ScalarProvider<*, *>> =
        HashMap(customizedTypeScalarProviderMap)

    private val customizedPropScalarProviderMap: Map<ImmutableProp, ScalarProvider<*, *>> =
        HashMap(customizedPropScalarProviderMap)

    private val serializedTypeJsonCodecMap: Map<Class<*>, JsonCodec> =
        HashMap(serializedTypeJsonCodecMap)

    private val serializedPropJsonCodecMap: Map<ImmutableProp, JsonCodec> =
        HashMap(serializedPropJsonCodecMap)

    override fun getOverriddenSqlType(prop: ImmutableProp): Class<*>? {
        val provider = getProvider(prop)
        return if (provider == null) null else ScalarProviderUtils.getSqlType(provider, dialect)
    }

    fun getProvider(prop: ImmutableProp): ScalarProvider<*, *>? =
        propScalarProviderCache.get(prop.toOriginal())

    fun getProvider(type: Class<*>): ScalarProvider<*, *>? =
        typeScalarProviderCache.get(type)

    private fun createProvider(prop: ImmutableProp): ScalarProvider<*, *>? {
        var provider = customizedPropScalarProvider(prop)
        if (provider != null) {
            return provider
        }
        if (propScalarProviderFactory != null) {
            provider = propScalarProviderFactory.createScalarProvider(prop)
            if (provider != null) {
                return provider
            }
        }

        if (prop.returnClass == UUID::class.java) {
            val column = prop.getAnnotation(Column::class.java)
            if (column != null && column.sqlType.isNotEmpty()) {
                when (column.sqlType.lowercase()) {
                    "char", "nchar", "varchar", "nvarchar", "varchar2", "nvarchar2", "text" ->
                        return ScalarProvider.uuidByString()
                    "binary", "varbinary", "bytea", "byte[]" ->
                        return ScalarProvider.uuidByByteArray()
                }
            }
        }

        val serialized = prop.getAnnotation(Serialized::class.java)
        if (serialized == null) {
            provider = typeScalarProviderCache.get(prop.returnClass)
            if (provider != null) {
                return provider
            }
            return createEnumArrayProvider(prop)
        }
        if (defaultJsonProviderCreator != null) {
            return defaultJsonProviderCreator.apply(prop)
        }
        return createJsonProvider(prop.returnClass, prop.genericType, serializedJsonCodec(prop))
    }

    fun serializedJsonCodec(prop: ImmutableProp): JsonCodec {
        var serializedPropJsonCodec = serializedPropJsonCodec(prop)
        if (serializedPropJsonCodec == null) {
            serializedPropJsonCodec = serializedTypeJsonCodec(prop.returnClass)
        }
        return serializedPropJsonCodec ?: serializedJsonCodec
    }

    @Suppress("UNCHECKED_CAST")
    private fun createProvider(type: Class<*>): ScalarProvider<*, *>? {
        if (DbLiteral::class.java.isAssignableFrom(type)) {
            return null
        }
        val provider = customizedTypeScalarProviderMap[type]
        if (provider != null) {
            return provider
        }

        val enumType = type.getAnnotation(EnumType::class.java)
        val serialized = type.getAnnotation(Serialized::class.java)
        if (enumType != null && serialized != null) {
            throw ModelException(
                "Illegal type \"" +
                    type +
                    "\", it cannot be decorated by both @" +
                    EnumType::class.java.name +
                    " and @" +
                    Serialized::class.java.name
            )
        }
        if (enumType != null && !type.isEnum) {
            throw ModelException(
                "Illegal type \"" +
                    type +
                    "\", it cannot be decorated by @EnumType because it is not enum"
            )
        }
        if (enumType != null && enumType.value == EnumType.Strategy.ORDINAL) {
            return newEnumByIntProvider<Nothing>(type)
        }
        if (enumType != null && enumType.value == EnumType.Strategy.NAME) {
            return newEnumByStringProvider<Nothing>(type)
        }
        if (type.isEnum) {
            if (defaultEnumStrategy == EnumType.Strategy.ORDINAL) {
                return newEnumByIntProvider<Nothing>(type)
            }
            return newEnumByStringProvider<Nothing>(type)
        }

        if (serialized != null) {
            val serializedTypeJsonCodec = serializedTypeJsonCodec(type)
            val jsonCodec = serializedTypeJsonCodec ?: serializedJsonCodec
            return createJsonProvider(type, type, jsonCodec)
        }

        return null
    }

    @Suppress("UNCHECKED_CAST")
    private fun createEnumArrayProvider(prop: ImmutableProp): ScalarProvider<*, *>? {
        if (!dialect.isArraySupported()) {
            return null
        }
        val returnClass = prop.returnClass
        val elementType: Class<*> = when {
            returnClass.isArray -> returnClass.componentType!!
            returnClass == List::class.java || returnClass == Collection::class.java -> prop.elementClass
            else -> return null
        }
        if (!elementType.isEnum) {
            return null
        }
        val elementProvider = typeScalarProviderCache.get(elementType)
        if (elementProvider == null ||
            elementProvider.isJsonScalar() ||
            elementProvider.sqlType.isPrimitive
        ) {
            return null
        }
        return EnumArrayProvider<Any?>(
            returnClass as Class<Any?>,
            elementType,
            elementProvider as ScalarProvider<Any?, Any?>
        )
    }

    @Suppress("UNCHECKED_CAST")
    private fun <E : Enum<E>> newEnumByStringProvider(enumType: Class<*>): ScalarProvider<*, *> {
        val enumClass = enumType as Class<E>
        return ScalarProvider.enumProviderByString(enumClass) { it ->
            for (enumValue in enumClass.enumConstants.orEmpty()) {
                val enumField: Field = try {
                    enumClass.getField(enumValue.name)
                } catch (ex: NoSuchFieldException) {
                    throw AssertionError("Internal bug", ex)
                }
                val enumItem = enumField.getAnnotation(EnumItem::class.java) ?: break
                if (enumItem.ordinal != -892374651) {
                    throw ModelException(
                        "Illegal enum type \"" +
                            enumClass.name +
                            "\", it is mapped by name, not ordinal, " +
                            "but ordinal of the @EnumItem of \"" +
                            enumField.name +
                            "\" is configured"
                    )
                }
                if (enumItem.name.isNotEmpty()) {
                    it.map(enumValue, enumItem.name)
                }
            }
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun <E : Enum<E>> newEnumByIntProvider(enumType: Class<*>): ScalarProvider<*, *> {
        val enumClass = enumType as Class<E>
        return ScalarProvider.enumProviderByInt(enumClass) { it ->
            for (enumValue in enumClass.enumConstants.orEmpty()) {
                val enumField: Field = try {
                    enumClass.getField(enumValue.name)
                } catch (ex: NoSuchFieldException) {
                    throw AssertionError("Internal bug", ex)
                }
                val enumItem = enumField.getAnnotation(EnumItem::class.java) ?: break
                if (enumItem.name.isNotEmpty()) {
                    throw ModelException(
                        "Illegal enum type \"" +
                            enumClass.name +
                            "\", it is mapped by ordinal, not name, " +
                            "but name of the @EnumItem of \"" +
                            enumField.name +
                            "\" is configured"
                    )
                }
                if (enumItem.ordinal != -892374651) {
                    it.map(enumValue, enumItem.ordinal)
                }
            }
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun createJsonProvider(
        type: Class<*>,
        declaredType: Type,
        jsonCodec: JsonCodec
    ): ScalarProvider<*, String> =
        object : AbstractScalarProvider<Any, String>(
            type as Class<Any>,
            String::class.java
        ) {
            private val reader: JsonReader<Any> = jsonCodec.readerFor(declaredType)
            private val writer: JsonWriter<Any> = jsonCodec.writerFor(declaredType)

            @Throws(Exception::class)
            override fun toScalar(sqlValue: String): Any = reader.read(sqlValue)

            @Throws(Exception::class)
            override fun toSql(scalarValue: Any): String = writer.writeAsString(scalarValue)

            override fun isJsonScalar(): Boolean = true

            override fun toString(): String = "JsonScalarProvider"
        }

    @Suppress("UNCHECKED_CAST")
    private class EnumArrayProvider<S>(
        scalarType: Class<Any?>,
        private val elementType: Class<*>,
        private val elementProvider: ScalarProvider<Any?, S>
    ) : AbstractScalarProvider<Any?, Array<Any?>>(
        scalarType,
        ReflectArray.newInstance(elementProvider.sqlType, 0).javaClass as Class<Array<Any?>>
    ) {

        @Throws(Exception::class)
        override fun toScalar(sqlValue: Array<Any?>): Any? {
            val arr = ReflectArray.newInstance(elementType, sqlValue.size) as Array<Any?>
            for (i in sqlValue.indices) {
                val sqlElement = sqlValue[i]
                arr[i] = if (sqlElement != null) elementProvider.toScalar(sqlElement as S) else null
            }
            return if (scalarType == List::class.java || scalarType == Collection::class.java) {
                Arrays.asList(*arr)
            } else {
                arr
            }
        }

        @Throws(Exception::class)
        override fun toSql(scalarValue: Any?): Array<Any?> {
            val arr: Array<Any?> = if (scalarValue is Collection<*>) {
                scalarValue.toTypedArray()
            } else {
                scalarValue as Array<Any?>
            }
            val sqlValue = ReflectArray.newInstance(sqlType.componentType!!, arr.size) as Array<Any?>
            for (i in arr.indices) {
                val element = arr[i]
                sqlValue[i] = if (element != null) elementProvider.toSql(element) else null
            }
            return sqlValue
        }

        override fun toString(): String = "EnumArrayProvider($elementProvider)"
    }

    private fun customizedPropScalarProvider(prop: ImmutableProp): ScalarProvider<*, *>? {
        var provider = customizedPropScalarProviderMap[prop]
        if (provider != null) {
            return provider
        }
        for (superType in prop.declaringType.superTypes) {
            val superProp = superType.props[prop.name] ?: continue
            val superProvider = customizedPropScalarProvider(superProp) ?: continue
            if (provider != null) {
                throw ModelException(
                    "Cannot get the customized property scalar property of \"" +
                        prop +
                        "\", because there are conflict configurations in super properties"
                )
            }
            provider = superProvider
        }
        return provider
    }

    private fun serializedTypeJsonCodec(type: Class<*>): JsonCodec? {
        var jsonCodec = serializedTypeJsonCodecMap[type]
        if (jsonCodec != null) {
            return jsonCodec
        }
        val superType: Class<*>? = if (type.isInterface) Any::class.java else type.superclass
        if (superType != null) {
            jsonCodec = serializedTypeJsonCodec(superType)
        }
        for (superItfType in type.interfaces) {
            val superJsonCodec = serializedTypeJsonCodec(superItfType) ?: continue
            if (jsonCodec != null && jsonCodec !== superJsonCodec) {
                throw ModelException(
                    "Cannot get the serialized json codec of \"" +
                        type.name +
                        "\", because there are conflict configurations in super types"
                )
            }
            jsonCodec = superJsonCodec
        }
        return jsonCodec
    }

    private fun serializedPropJsonCodec(prop: ImmutableProp): JsonCodec? {
        var jsonCodec = serializedPropJsonCodecMap[prop]
        if (jsonCodec != null) {
            return jsonCodec
        }
        for (superType in prop.declaringType.superTypes) {
            val superProp = superType.props[prop.name] ?: continue
            val superJsonCodec = serializedPropJsonCodec(superProp) ?: continue
            if (jsonCodec != null && jsonCodec !== superJsonCodec) {
                throw ModelException(
                    "Cannot get the serialized json codec of \"" +
                        prop +
                        "\", because there are conflict configurations in super properties"
                )
            }
            jsonCodec = superJsonCodec
        }
        return jsonCodec
    }
}
