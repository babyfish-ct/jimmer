package org.babyfish.jimmer.json.converter

import org.babyfish.jimmer.impl.util.ClassCache
import org.babyfish.jimmer.lang.Generics
import java.lang.reflect.Constructor
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Type

open class ConverterMetadata internal constructor(
    open val sourceType: Type,
    open val targetType: Type,
    private val converter: Converter<*, *>
) {

    private var listMetadata: ListConverterMetadata? = null

    @Suppress("UNCHECKED_CAST")
    open fun <S, T> getConverter(): Converter<S, T> = converter as Converter<S, T>

    open fun toListMetadata(): ConverterMetadata {
        var metadata = listMetadata
        if (metadata == null) {
            metadata = ListConverterMetadata(this)
            listMetadata = metadata
        }
        return metadata
    }

    private class ListConverterMetadata(converterMetadata: ConverterMetadata) : ConverterMetadata(
        Generics.makeParameterizedType(List::class.java, converterMetadata.sourceType),
        Generics.makeParameterizedType(List::class.java, converterMetadata.targetType),
        ListConverter(converterMetadata.getConverter<Any?, Any?>())
    ) {

        override fun toListMetadata(): ConverterMetadata =
            throw IllegalStateException("The current metadata is already list metadata")
    }

    private class ListConverter(
        private val converter: Converter<Any?, Any?>
    ) : Converter<List<*>, List<*>> {

        override fun output(value: List<*>): List<*> {
            val convertedList = ArrayList<Any?>(value.size)
            for (e in value) {
                convertedList.add(converter.output(e))
            }
            return convertedList
        }

        override fun input(jsonValue: List<*>): List<*> {
            val convertedList = ArrayList<Any?>(jsonValue.size)
            for (e in jsonValue) {
                convertedList.add(converter.input(e))
            }
            return convertedList
        }
    }

    companion object {

        private val CACHE: ClassCache<ConverterMetadata> =
            ClassCache { converterClass -> create(converterClass) }

        @JvmStatic
        fun of(converterClass: Class<out Converter<*, *>>): ConverterMetadata =
            CACHE.get(converterClass)

        private fun create(converterClass: Class<*>): ConverterMetadata {
            if (converterClass.typeParameters.isNotEmpty()) {
                throw IllegalArgumentException(
                    "Illegal converter class \"" +
                        converterClass.name +
                        "\", it should not have type parameters"
                )
            }
            val types = Generics.getTypeArguments(converterClass, Converter::class.java)
            val sourceType: Type? = types[0]
            val targetType: Type? = types[1]
            if (sourceType == null || targetType == null) {
                throw IllegalArgumentException(
                    "Illegal converter class \"" +
                        converterClass.name +
                        "\", it does not specify type arguments for \"" +
                        Converter::class.java.name +
                        "\""
                )
            }
            val constructor = try {
                converterClass.getConstructor()
            } catch (ex: NoSuchMethodException) {
                throw IllegalArgumentException(
                    "Illegal converter class \"" +
                        converterClass.name +
                        "\", it does not support default constructor"
                )
            }
            val converter = try {
                constructor.newInstance() as Converter<*, *>
            } catch (ex: InstantiationException) {
                throw IllegalArgumentException(
                    "Illegal converter class \"" +
                        converterClass.name +
                        "\", cannot create instance for it",
                    ex
                )
            } catch (ex: IllegalAccessException) {
                throw IllegalArgumentException(
                    "Illegal converter class \"" +
                        converterClass.name +
                        "\", cannot create instance for it",
                    ex
                )
            } catch (ex: InvocationTargetException) {
                throw IllegalArgumentException(
                    "Illegal converter class \"" +
                        converterClass.name +
                        "\", cannot create instance for it",
                    ex.targetException
                )
            }
            return ConverterMetadata(sourceType, targetType, converter)
        }
    }
}
