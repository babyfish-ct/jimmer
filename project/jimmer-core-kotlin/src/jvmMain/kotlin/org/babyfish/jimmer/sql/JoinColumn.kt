package org.babyfish.jimmer.sql

/**
 * Optional annotation to specify the column name for foreign key properties,
 * that means many-to-one or one-to-one property which is neither reversed
 * (with `mappedBy`) nor based on middle table.
 *
 * If the column name inferred according to the Java/Kotlin property name based
 * on Rule `word1Word2...WordN -> WORD1_WORD2_..._WORDN_ID` is different from the
 * column name in the database, or the foreign key is fake (not a real foreign key
 * constraint in the database, but a concept only in the minds of developers),
 * this annotation must be used.
 *
 * Note: This annotation can only be used to map foreign key.
 * For scalar column, [Column] is useful.
 */
@Retention(AnnotationRetention.RUNTIME)
@Target(AnnotationTarget.PROPERTY, AnnotationTarget.FUNCTION, AnnotationTarget.PROPERTY_GETTER)
@JvmRepeatable(JoinColumns::class)
annotation class JoinColumn(
    /**
     * A column name of foreign key
     */
    val name: String = "",

    /**
     * A column name of the primary key of the parent table referenced by the foreign key
     *
     * Currently, Jimmer's foreign keys do not support referencing non-primary key columns
     * of the target table. Therefore, this configuration should not be used unless the
     * foreign key consists of multiple columns.
     */
    val referencedColumnName: String = "",

    /**
     * - If true (default), the foreign key is real, that means it is a real foreign key
     *   constraint in the database
     * - Otherwise, the foreign key is fake, which is not a real foreign key
     *   constraint in database but a concept only in the minds of developers
     */
    val foreignKeyType: ForeignKeyType = ForeignKeyType.AUTO
)
