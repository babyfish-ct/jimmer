package org.babyfish.jimmer.sql

import org.babyfish.jimmer.sql.meta.LogicalDeletedValueGenerator
import kotlin.reflect.KClass

/**
 * Marks the property that determines whether an entity is logically deleted.
 *
 * Save commands preserve explicitly loaded values that represent a live entity.
 * For example, with enum values `NEW`, `RUNNING`, and `DELETED`,
 * `@LogicalDeleted("DELETED")` permits saving either `NEW` or `RUNNING`.
 * An unloaded property is initialized only for insertion; it is not reset during an update,
 * including the update branch of an upsert. [Default] can specify the initial live value.
 *
 * Save commands reject loaded values that represent deletion, including values supplied by
 * draft callbacks. Use a delete command to apply logical deletion and its association rules.
 *
 * When matching by a business key, non-null enum and integer flags participate in the
 * match with their exact live value. An unloaded flag uses its initial value for matching.
 * Use the entity ID to change such a flag on an existing row.
 */
@Retention(AnnotationRetention.RUNTIME)
@Target(AnnotationTarget.PROPERTY, AnnotationTarget.FUNCTION, AnnotationTarget.PROPERTY_GETTER)
annotation class LogicalDeleted(
    /**
     * @return A value indicating that the current entity is logical deleted, it can be
     * - true
     * - false
     * - integer, such as 0, 1, 2, 3
     * - Constant name of the enum returned by the current decorated property
     * - null
     * - now
     *
     * For long and uuid, `generatorType` or `generatorRef` must be specified
     */
    val value: String = "",

    val generatorType: KClass<out LogicalDeletedValueGenerator<*>> = LogicalDeletedValueGenerator.None::class,

    val generatorRef: String = ""
)
