package org.babyfish.jimmer.meta.impl

import kotlin.reflect.KClass
import org.babyfish.jimmer.*
import org.babyfish.jimmer.impl.util.ClassCache
import org.babyfish.jimmer.lang.Generics
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.spi.TableDelegate
import org.babyfish.jimmer.runtime.DraftContext
import org.babyfish.jimmer.sql.Embeddable
import org.babyfish.jimmer.sql.Entity
import org.babyfish.jimmer.sql.MappedSuperclass
import java.lang.reflect.Field
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method
import java.util.function.BiFunction

@JvmSuppressWildcards
class Metadata private constructor() {

    companion object {

        private val CACHE: ClassCache<ImmutableTypeImpl?> = ClassCache { create(it) }

        @JvmStatic
        fun get(javaClass: Class<*>): ImmutableType {
            val immutableType = CACHE.get(javaClass)
            if (immutableType == null) {
                throw IllegalArgumentException(
                    "Cannot get immutable type for \"${javaClass.name}\""
                )
            }
            return immutableType
        }

        @JvmStatic
        fun tryGet(javaClass: Class<*>): ImmutableType? = CACHE.get(javaClass)

        private fun create(javaClass: Class<*>): ImmutableTypeImpl? {
            var cls = javaClass
            if (TableDelegate::class.java.isAssignableFrom(cls)) {
                if (cls.typeParameters.isNotEmpty()) {
                    return null
                }
                val type = Generics.getTypeArguments(cls, TableDelegate::class.java)[0]
                if (type !is Class<*>) {
                    return null
                }
                cls = type
            }
            val immutableJavaClass = getImmutableJavaClass(cls) ?: return null
            val draftClass = try {
                Class.forName(
                    immutableJavaClass.name + "Draft",
                    true,
                    immutableJavaClass.classLoader
                )
            } catch (ex: ClassNotFoundException) {
                throw IllegalArgumentException(
                    "Cannot find draft type for \"${immutableJavaClass.name}\". " +
                        "Jimmer requires to use `jimmer-apt`(Java) or `jimmer-ksp`(Kotlin) to " +
                        "generate some code according the user-defined entity interfaces," +
                        "please view \"https://babyfish-ct.github.io/jimmer-doc/docs/quick-view/get-started/generate-code\""
                )
            }
            val producerClass = draftClass.declaredClasses
                .firstOrNull { it.simpleName == "Producer" || it.simpleName == "\$" }
                ?: throw IllegalArgumentException(
                    "Cannot find producer type for \"${draftClass.name}\""
                )

            if (producerClass.simpleName == "\$") { // kotlin-ksp
                var owner: Any? = null
                try {
                    val ownerField = producerClass.getField("INSTANCE")
                    owner = ownerField.get(null)
                } catch (ex: NoSuchFieldException) {
                    owner = null
                } catch (ex: IllegalAccessException) {
                    owner = null
                }
                var method: Method? = null
                if (owner != null) {
                    try {
                        method = owner.javaClass.getMethod("getType")
                    } catch (ex: NoSuchMethodException) {
                    }
                }
                if (owner == null || method == null) {
                    throw IllegalArgumentException(
                        "Cannot find immutable type from illegal producer type \"${producerClass.name}\""
                    )
                }
                val owner0 = owner!!
                val method0 = method!!
                try {
                    return method0.invoke(owner0) as ImmutableTypeImpl?
                } catch (ex: IllegalAccessException) {
                    throw AssertionError("Internal bug: Cannot access $method0", ex)
                } catch (ex: InvocationTargetException) {
                    throw AssertionError("Internal bug: Cannot get value from $method0", ex)
                }
            } else { // java-apt
                val typeField: Field? = try {
                    producerClass.getField("TYPE")
                } catch (ex: NoSuchFieldException) {
                    null
                }
                if (typeField == null || typeField.type != ImmutableType::class.java) {
                    throw IllegalArgumentException(
                        "Cannot find immutable type from illegal producer type \"${producerClass.name}\""
                    )
                }
                try {
                    return typeField.get(null) as ImmutableTypeImpl?
                } catch (e: IllegalAccessException) {
                    throw AssertionError("Internal bug: Cannot access $typeField")
                }
            }
        }

        @JvmStatic
        fun newTypeBuilder(
            javaClass: Class<*>,
            superTypes: Collection<ImmutableType>,
            draftFactory: BiFunction<DraftContext, Any?, Draft>?
        ): ImmutableType.Builder = ImmutableTypeImpl.BuilderImpl(javaClass, superTypes, draftFactory)

        @JvmStatic
        fun newTypeBuilder(
            kotlinClass: KClass<*>,
            superTypes: Collection<ImmutableType>,
            draftFactory: BiFunction<DraftContext, Any?, Draft>?
        ): ImmutableType.Builder = ImmutableTypeImpl.BuilderImpl(kotlinClass, superTypes, draftFactory)

        @JvmStatic
        fun register(type: ImmutableTypeImpl) {
            val superType = type.primarySuperType as ImmutableTypeImpl?
            if (superType != null && superType.isEntity) {
                val rootType = type.inheritanceRoot
                if (rootType != null) {
                    (rootType as ImmutableTypeImpl).registerDerivedType(superType, type)
                }
            }
        }

        private fun getImmutableJavaClass(javaClass: Class<*>): Class<*>? {
            if (isJimmerDto(javaClass)) {
                return null
            }
            if (hasImmutableAnnotation(javaClass)) {
                return javaClass
            }
            var existingJavaClass: Class<*>? = null
            val superClass = javaClass.superclass
            if (superClass != null && superClass != Any::class.java) {
                existingJavaClass = getImmutableJavaClass(superClass)
            }
            for (interfaceClass in javaClass.interfaces) {
                val immutableJavaClass = getImmutableJavaClass(interfaceClass)
                if (immutableJavaClass != null) {
                    val mergedClass = mergeImmutableJavaClass(existingJavaClass, immutableJavaClass)
                        ?: throw IllegalArgumentException(
                            "\"" +
                                javaClass.name +
                                "\" has conflict super types: \"" +
                                existingJavaClass!!.name +
                                "\" and \"" +
                                immutableJavaClass.name +
                                "\""
                        )
                    existingJavaClass = mergedClass
                }
            }
            return existingJavaClass
        }

        private fun isJimmerDto(javaClass: Class<*>): Boolean =
            View::class.java.isAssignableFrom(javaClass) ||
                Input::class.java.isAssignableFrom(javaClass) ||
                Specification::class.java.isAssignableFrom(javaClass)

        private fun hasImmutableAnnotation(javaClass: Class<*>): Boolean =
            javaClass.annotations.any {
                it.annotationType() == Immutable::class.java ||
                    it.annotationType() == Entity::class.java ||
                    it.annotationType() == MappedSuperclass::class.java ||
                    it.annotationType() == Embeddable::class.java
            }

        private fun mergeImmutableJavaClass(
            existing: Class<*>?,
            current: Class<*>
        ): Class<*>? {
            if (existing == null) {
                return current
            }
            if (existing.isAssignableFrom(current)) {
                return current
            }
            if (current.isAssignableFrom(existing)) {
                return existing
            }
            return null
        }
    }
}
