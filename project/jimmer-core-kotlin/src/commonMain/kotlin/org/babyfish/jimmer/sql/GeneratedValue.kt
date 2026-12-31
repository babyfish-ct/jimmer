package org.babyfish.jimmer.sql

import org.babyfish.jimmer.sql.meta.UserIdGenerator
import kotlin.reflect.KClass

@Retention(AnnotationRetention.RUNTIME)
@Target(AnnotationTarget.PROPERTY, AnnotationTarget.FUNCTION, AnnotationTarget.PROPERTY_GETTER)
annotation class GeneratedValue(
    val strategy: GenerationType = GenerationType.AUTO,

    /**
     * @return A class implements
     * `org.babyfish.jimmer.sql.metadata.UserIdGenerator`.
     *
     * - If this class is managed by IOC framework, the constructors can have any parameters
     * - Otherwise, default constructor must be supported
     *
     * If this argument is specified, [generatorRef] cannot be specified.
     */
    val generatorType: KClass<out UserIdGenerator<*>> = UserIdGenerator.None::class,

    /**
     * @return The name of bean managed by IOC framework (eg, spring).
     *
     * If this argument is specified, [generatorType] cannot be specified.
     */
    val generatorRef: String = "",

    val sequenceName: String = ""
)
