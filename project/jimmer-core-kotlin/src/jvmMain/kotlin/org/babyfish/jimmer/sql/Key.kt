package org.babyfish.jimmer.sql

/**
 * In ORM, there are two concepts: Surrogate id and Natural id.
 *
 * - [Id] is used to specify surrogate id
 * - This annotation is used to specify natural id
 *
 * **Notes**
 * 1. Multiple properties based on column(s) of an entity
 *    can be decorated by this annotation
 * 2. One-to-one/Many-to-one association property
 *    based on foreign key can be a part of key. For example:
 * ```java
 * @Entity
 * public interface TreeNode {
 *     @Id
 *     long id();
 *
 *     @Key
 *     @ManyToOne
 *     @Nullable
 *     TreeNode parent();
 *
 *     @Key
 *     String name();
 * }
 * ```
 *    Like the file system of OS, file name is not globally unique,
 *    but unique under one parent directory.
 */
@MustBeDocumented
@Retention(AnnotationRetention.RUNTIME)
@Target(AnnotationTarget.PROPERTY, AnnotationTarget.FUNCTION, AnnotationTarget.PROPERTY_GETTER)
@JvmRepeatable(Keys::class)
annotation class Key(
    /**
     * In general, this configuration is not needed, unless
     * you need to configure multiple Natural Key constraints
     * for an entity. A good choice is the unique constraint
     * name in the database.
     */
    val group: String = ""
)
