package org.babyfish.jimmer.client

/**
 * Jimmer can automatically generate OpenAPI documentation
 * and TypeScript code for REST services, utilizing Java or
 * Kotlin code documentation comments in this process.
 *
 * For types directly located within a web project, this
 * is a natural process because documentation comments are
 * visible to the compiler.
 *
 * However, real projects are separated into modules,
 * for non-web modules, once compilation is complete,
 * documentation comments are lost. Web module cannot access
 * documentation comments from non-web modules through jar
 * dependencies.
 *
 * For this purpose, you can use this annotation to decorate
 * packages or types, writing documentation comments of some types
 * to the `META-INF/jimmer/doc.properties` file in the
 * target jar file.
 *
 * **Note** that only documentation comments for
 * - Types
 * - Java non-static fields
 * - Java getters
 * - Kotlin properties
 *
 * will be written.
 *
 * This annotation has an [excluded] parameter:
 * - If false *(which is the default value)*,
 *   it indicates a positive configuration,
 *   allowing storage of documentation comments for certain types.
 * - If true, it indicates a negative configuration,
 *   prohibiting storage of documentation comments for certain types.
 *
 * This annotation can decorate both types and packages:
 * - **When decorating types**:
 *   Class-level configuration affects not only the current class but also all inner classes.
 * - **When decorating packages**:
 *   - Java: Create a `package-info.java` file in the package
 *     and add the following code
 *     ```java
 *     @ExportDoc
 *     package yourPackageName;
 *
 *     import org.babyfish.jimmer.client.ExportDoc;
 *     ```
 *   - Kotlin: Create a file in the package*(recommended name is `package.kt`)*,
 *     and add the following code
 *     ```kotlin
 *     @file: ExportDoc // `file:` is important
 *     package yourPackageName
 *
 *     import org.babyfish.jimmer.client.ExportDoc
 *     ```
 *   Note: Package-level configuration affects not only the current package but also deeper packages.
 */
@Retention(AnnotationRetention.SOURCE)
@Target(AnnotationTarget.CLASS, AnnotationTarget.FILE)
@java.lang.annotation.Target(
    java.lang.annotation.ElementType.TYPE,
    java.lang.annotation.ElementType.PACKAGE
)
annotation class ExportDoc(

    /**
     * - false: Positive configuration, allowed
     * - true: Negative configuration, not allowed
     */
    val excluded: Boolean = false
)
