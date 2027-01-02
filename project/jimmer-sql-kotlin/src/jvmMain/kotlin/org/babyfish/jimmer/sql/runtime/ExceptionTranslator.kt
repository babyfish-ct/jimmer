package org.babyfish.jimmer.sql.runtime

/**
 * Exception translator for database exception,
 * no matter it is low-level JDBC exception,
 * such as [java.sql.SQLException];
 * or a relatively advanced Jimmer exception,
 * such as @[org.babyfish.jimmer.sql.exception.SaveException.NotUnique]
 *
 * Example:
 * ```java
 * new ExceptionTranslator<SaveException.NotUnique>() {
 *     @Override
 *     public @Nullable Exception translate(
 *             @NotNull SaveException.NotUnique exception,
 *             @Nullable Args args
 *     ) {
 *         if (exception.isMatched(BookProps.NAME, BookProps.EDITION)) {
 *             return new IllegalArgumentException(
 *                 "The book whose name is \"" +
 *                 exception.getValue(BookProps.NAME) +
 *                 "\" and edition is \"" +
 *                 exception.getValue(BookProps.EDITION) +
 *                 "\" already exists"
 *             );
 *         }
 *         return null;
 *     }
 * }
 * ```
 *
 * After being translated, exceptions can
 * continue to be translated until there is no
 * matching translator. To avoid potential infinite
 * recursion problems, the same translator will
 * not be used twice.
 *
 * If the final translated exception is
 * [RuntimeException], it will be thrown directly;
 * otherwise, it will be wrapped and thrown as
 * [org.babyfish.jimmer.sql.exception.ExecutionException]
 *
 * There are 3 ways to setup exception translators.
 *
 * 1. Add it to save command, like this
 * ```java
 * sqlClient.getEntities()
 *      .saveCommand(...entity...)
 *      .addExceptionTranslator(
 *          new ExceptionTranslator<SaveException.NotUnique>() {
 *              ...
 *          }
 *      )
 * ```
 * This configuration has a higher priority. If the
 * same exception type is configured twice by this method and
 * the global configuration, the configuration of this method
 * takes precedence.
 *
 * 2. Global configuration without spring-starter, like this
 * ```java
 * JSqlClient sqlClient = JSqlClient
 *      .newBuilder()
 *      .addExceptionTranslator(
 *          new ExceptionTranslator<SaveException.NotUnique>() {
 *              ...
 *          }
 *      )
 * ```
 *
 * 3. Global configuration by jimmer-spring-starter,
 * by `@Component` of spring framework, such as
 * ```java
 * @Component // Let spring know your translator
 * public NotUniqueExceptionTranslator
 *     implements ExceptionTranslator<SaveException.NotUnique> {
 *     ...
 * }
 * ```
 *
 * @param E The translated exception type.
 *          Note, this generic type must be specified by any class
 *          implements this interface, otherwise, exception will be raised
 */
actual fun interface ExceptionTranslator<E : Exception> {

    /**
     * Translate the exception.
     *
     * If the exception is not known how to be translated,
     * return null or the original argument.
     *
     * Note: Here the return type is declared as [Exception],
     * not [RuntimeException], that means you
     * can return any exception, no matter checked exception or
     * runtime exception.
     * However Jimmer's API cannot be allowed to throw unknown
     * checked exception so that the returned checked exception
     * will be wrapped by [org.babyfish.jimmer.sql.exception.ExecutionException] automatically.
     * If you think that wrapper is unacceptable,
     * please return runtime exception.
     */
    actual fun translate(exception: E, args: Args?): Exception?

    actual interface Args {
        actual fun sqlClient(): JSqlClientImplementor
        actual fun sql(): String
        actual fun purpose(): ExecutionPurpose
        actual fun ctx(): ExecutorContext?
    }

    actual companion object {

        @JvmStatic
        actual fun of(translators: Collection<@JvmSuppressWildcards ExceptionTranslator<*>>?): ExceptionTranslator<Exception>? =
            RuntimeExceptionTranslator.of(translators)
    }
}
