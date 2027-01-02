package org.babyfish.jimmer.sql

/**
 * Optional annotation to specify the column name for scalar properties.
 *
 * If the column name inferred according to the Java/Kotlin property name based
 * on Rule `word1Word2...WordN -> WORD1_WORD2_..._WORDN` is different from the
 * column name in the database, this annotation must be used.
 *
 * Note: This annotation can not be used to map foreign key.
 * For foreign key, [JoinColumn] is useful.
 */
@Retention(AnnotationRetention.RUNTIME)
@Target(AnnotationTarget.PROPERTY, AnnotationTarget.FUNCTION, AnnotationTarget.PROPERTY_GETTER)
annotation class Column(
    val name: String = "",

    /**
     * Optional configuration for non-array column.
     *
     * In most cases, there is no need to
     * specify this attribute unless one of
     * the following conditions applies:
     *
     * - The current property type is [java.util.UUID]
     *   and you want Jimmer to automatically guess its
     *   `ScalarProvider`. That is, automatically decide
     *   whether to use `ScalarProvider.uuidByString` or
     *   `ScalarProvider.uuidByByteArray` without explicitly
     *   specifying a `ScalarProvider`.
     * - The `IN` condition can easily make SQL
     *   length unstable, thereby reducing SQL cache performance.
     *   To address this, some databases support equality checks
     *   for arrays (i.e., the `= any(?)` syntax).
     *   In Jimmer, this capability is indicated by having
     *   `Dialect.isAnyEqualityOfArraySupported()` return
     *   `true`.
     *
     *   If the current database supports this capability,
     *   `IN (?, ?, ...?)` will automatically be replaced with
     *   `= any(?)`. In this case, the SQL parameter will be an array,
     *   and JDBC's [java.sql.Connection.createArrayOf] will be invoked.
     *   Clearly, specifying SQL type makes Jimmer work better.
     */
    val sqlType: String = "",

    /**
     * For array column
     */
    val sqlElementType: String = ""
)
