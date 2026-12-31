package org.babyfish.jimmer.lang

/**
 * Annotates chain style method,
 * indicates that the current method
 * modifies the current object and
 * returns itself, like many methods
 * of [StringBuilder]
 *
 * @see NewChain
 */
@MustBeDocumented
@Retention(AnnotationRetention.SOURCE)
@Target(AnnotationTarget.FUNCTION)
annotation class OldChain
