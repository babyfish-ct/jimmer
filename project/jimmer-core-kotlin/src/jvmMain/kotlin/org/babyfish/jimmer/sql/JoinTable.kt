package org.babyfish.jimmer.sql

import org.babyfish.jimmer.sql.meta.LogicalDeletedValueGenerator
import kotlin.reflect.KClass

/**
 * This annotation should typically be used with [ManyToMany],
 * but it can also be used with [ManyToOne] or [OneToOne].
 *
 * The annotation cannot be used by the reversed (with `mappedBy`) property.
 *
 * The middle table should only have two columns:
 * - one pointing to the foreign key of the entity in which the current property resides
 * - and the other pointing to the foreign key of the entity returned by the current property
 *
 * The two foreign keys are combined to serve as the primary key.
 *
 * - For many-to-many associations,
 *   if you want to add more business fields to the middle table,
 *   this annotation is no longer applicable, please use [ManyToManyView]
 * - For many-to-one associations, unique constraint should be added to the
 *   foreign key pointing to the entity in which the current property resides.
 * - For one-to-one associations, unique constraint should be added to each foreign key.
 */
@Retention(AnnotationRetention.RUNTIME)
@Target(AnnotationTarget.PROPERTY, AnnotationTarget.FUNCTION, AnnotationTarget.PROPERTY_GETTER)
annotation class JoinTable(
    /**
     * Middle table name.
     *
     * If it is not specified, it will be determined by Jimmer.
     * For example, if the current entity is `Book` and the target entity is `Author`,
     * the default middle table name is `BOOK_AUTHOR_MAPPING`.
     */
    val name: String = "",

    val schema: String = "",

    /**
     * The column name of the foreign key of the entity in which the current property resides
     *
     * This argument cannot be specified together with [joinColumns].
     *
     * It is better than [joinColumns] when foreign key
     * is real database constraint and has only one column
     */
    val joinColumnName: String = "",

    /**
     * The column names of the foreign key of the entity returned by the current property
     *
     * This argument cannot be specified together with [inverseJoinColumns].
     *
     * It is better than [inverseJoinColumns] when foreign key
     * is real database constraint and has only one column
     */
    val inverseJoinColumnName: String = "",

    /**
     * The column name of the foreign key of the entity in which the current property resides
     *
     * This argument cannot be specified together with [joinColumnName].
     *
     * This argument must be configured when foreign key
     * is not real database constraint or has more than 1 columns
     */
    val joinColumns: Array<JoinColumn> = [],

    /**
     * The column names of the foreign key of the entity returned by the current property
     *
     * This argument cannot be specified together with [inverseJoinColumnName].
     *
     * This argument must be configured when foreign key
     * is not real database constraint or has more than 1 column
     */
    val inverseJoinColumns: Array<JoinColumn> = [],

    val readonly: Boolean = false,

    val preventDeletionBySource: Boolean = false,

    val preventDeletionByTarget: Boolean = false,

    /**
     * Should the middle table row be cascade deleted when the source object is deleted.
     *
     * This argument cannot be true when `preventDeletionBySource` is true.
     *
     * This argument is used to config the database-level cascade deletion for foreign key in middle table.
     * For foreign key in entity table, please view [DissociateAction.LAX].
     *
     * @return Should the middle table row be cascade deleted when the source object is deleted.
     */
    val cascadeDeletedBySource: Boolean = false,

    /**
     * Should the middle table row be cascade deleted when the target object is deleted.
     *
     * This argument cannot be true when `preventDeletionByTarget` is true.
     *
     * This argument is used to config the database-level cascade deletion for foreign key in middle table.
     * For foreign key in entity table, please view [DissociateAction.LAX].
     *
     * @return Should the middle table row be cascade deleted when the target object is deleted.
     */
    val cascadeDeletedByTarget: Boolean = false,

    /**
     * In general, if entities on either side support logical deletion,
     * middle tables should also support logical deletion.
     * Otherwise, error will be raised.
     *
     * When entity on either side is logically deleted,
     * the rows of middle tables should be logically deleted too.
     *
     * However, if you don't want intermediate table records to support soft deletion,
     * turn this switch on. When an object at either side is logically deleted,
     * the corresponding middle table records will be physically deleted.
     */
    val deletedWhenEndpointIsLogicallyDeleted: Boolean = false,

    val filter: JoinTableFilter = JoinTableFilter(
        columnName = "<illegal-column-name>",
        values = []
    ),

    val logicalDeletedFilter: LogicalDeletedFilter = LogicalDeletedFilter(
        columnName = "<illegal-column-name>"
    )
) {
    @Retention(AnnotationRetention.BINARY)
    @Target()
    @java.lang.annotation.Target()
    annotation class JoinTableFilter(
        val columnName: String,
        val type: KClass<*> = String::class,
        val values: Array<String>
    )

    @Retention(AnnotationRetention.BINARY)
    @Target()
    @java.lang.annotation.Target()
    annotation class LogicalDeletedFilter(
        val columnName: String,
        val type: KClass<*> = Boolean::class,
        val nullable: Boolean = false,
        val value: String = "",
        val generatorType: KClass<out LogicalDeletedValueGenerator<*>> = LogicalDeletedValueGenerator.None::class,
        val generatorRef: String = "",
        val initializedValue: String = ""
    )
}
