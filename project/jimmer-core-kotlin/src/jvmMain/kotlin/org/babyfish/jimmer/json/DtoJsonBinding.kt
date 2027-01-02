package org.babyfish.jimmer.json

import org.babyfish.jimmer.Dto
import org.babyfish.jimmer.Specification
import org.objectweb.asm.AnnotationVisitor
import org.objectweb.asm.ClassReader
import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.Opcodes
import java.io.IOException
import java.lang.reflect.Type
import java.util.ArrayList
import java.util.Collections
import java.util.LinkedHashMap
import java.util.Optional
import java.util.function.Function
import java.util.function.Predicate
import kotlin.reflect.KClass

/** The JSON projection and construction rules generated with a Jimmer DTO. */
abstract class DtoJsonBinding protected constructor(
    private val type: Class<*>,
    val discriminator: String?,
    val defaultSubtype: Class<*>?,
    val polymorphicRoot: Class<*>?
) {

    @Retention(AnnotationRetention.RUNTIME)
    @Target(AnnotationTarget.CLASS)
    annotation class Generated(
        val value: KClass<out DtoJsonBinding>
    )

    private val propertyList = ArrayList<Property>()
    private val propertyView: List<Property> = Collections.unmodifiableList(propertyList)
    private val subtypeMap = LinkedHashMap<String, Class<*>>()
    private val discriminatorValues = LinkedHashMap<Class<*>, String>()

    protected fun property(
        name: String,
        getter: String,
        readFromJson: Boolean,
        writeToJson: Boolean,
        read: Function<Any?, Any?>?,
        loaded: Predicate<Any?>?
    ) {
        try {
            val method = type.getMethod(getter)
            propertyList.add(
                Property(
                    name,
                    getter,
                    method.genericReturnType,
                    method.getAnnotation(JsonFormat::class.java),
                    readFromJson,
                    writeToJson,
                    read,
                    loaded
                )
            )
        } catch (ex: NoSuchMethodException) {
            throw IllegalStateException("Invalid generated getter ${type.name}.$getter", ex)
        }
    }

    protected fun subtype(discriminatorValue: String, subtype: Class<*>) {
        subtypeMap[discriminatorValue] = subtype
        discriminatorValues[subtype] = discriminatorValue
    }

    val properties: List<Property> get() = propertyView

    val subtypes: Map<String, Class<*>> get() = Collections.unmodifiableMap(subtypeMap)

    fun getSubtype(value: String?): Class<*>? = subtypeMap[value]

    fun getDiscriminatorValue(subtype: Class<*>?): String? = discriminatorValues[subtype]

    /** Values have already been decoded according to each property's declared type. */
    open fun create(values: Map<String, @JvmSuppressWildcards Any?>): Any {
        throw IllegalArgumentException("Cannot construct abstract DTO ${type.name}")
    }

    class Property internal constructor(
        val name: String,
        val getterName: String,
        val type: Type,
        val format: JsonFormat?,
        private val readFromJsonValue: Boolean,
        private val writeToJsonValue: Boolean,
        private val read: Function<Any?, Any?>?,
        private val loaded: Predicate<Any?>?
    ) {

        fun readFromJson(): Boolean = readFromJsonValue

        fun writeToJson(): Boolean = writeToJsonValue

        fun isLoaded(dto: Any?): Boolean = loaded == null || loaded.test(dto)

        fun get(dto: Any?): Any? = read!!.apply(dto)
    }

    companion object {

        private val BINDINGS = object : ClassValue<Optional<DtoJsonBinding>>() {
            override fun computeValue(type: Class<*>): Optional<DtoJsonBinding> {
                val generated = type.getDeclaredAnnotation(Generated::class.java)
                if (generated == null) {
                    if ((Dto::class.java.isAssignableFrom(type) || Specification::class.java.isAssignableFrom(type)) &&
                        hasLegacyGeneratorMarker(type)
                    ) {
                        throw IllegalStateException(
                            "Generated DTO ${type.name} has no JSON binding. " +
                                "Rebuild its model module with the current Jimmer APT or KSP processor."
                        )
                    }
                    return Optional.empty()
                }
                try {
                    return Optional.of(generated.value.java.getConstructor().newInstance())
                } catch (ex: ReflectiveOperationException) {
                    throw IllegalStateException("Cannot load JSON binding for ${type.name}", ex)
                }
            }
        }

        // Older generators used CLASS retention. A class-file check distinguishes their
        // output from hand-written View and Specification types, even for nested branches.
        private fun hasLegacyGeneratorMarker(type: Class<*>): Boolean {
            val resource = "/" + type.name.replace('.', '/') + ".class"
            return try {
                val stream = type.getResourceAsStream(resource)
                if (stream == null) {
                    false
                } else {
                    stream.use { input ->
                        val marker = object : ClassVisitor(Opcodes.ASM9) {
                            var found: Boolean = false

                            override fun visitAnnotation(descriptor: String, visible: Boolean): AnnotationVisitor? {
                                if (descriptor == "Lorg/babyfish/jimmer/internal/GeneratedBy;") {
                                    found = true
                                }
                                return null
                            }
                        }
                        ClassReader(input).accept(
                            marker,
                            ClassReader.SKIP_CODE or ClassReader.SKIP_DEBUG or ClassReader.SKIP_FRAMES
                        )
                        marker.found
                    }
                }
            } catch (ex: IOException) {
                // A class loader may not expose readable class files for application classes.
                false
            } catch (ex: IllegalArgumentException) {
                // A class loader may not expose readable class files for application classes.
                false
            }
        }

        @JvmStatic
        fun find(type: Class<*>): DtoJsonBinding? = BINDINGS.get(type).orElse(null)
    }
}
