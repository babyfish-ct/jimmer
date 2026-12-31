package org.babyfish.jimmer.lang

/**
 * Annotates chain style method,
 * indicates that the current method
 * does not modify the current object
 * and returns new object, like
 * many methods of [String]
 *
 * @see OldChain
 */
@MustBeDocumented
@Retention(AnnotationRetention.SOURCE)
@Target(AnnotationTarget.FUNCTION)
annotation class NewChain
