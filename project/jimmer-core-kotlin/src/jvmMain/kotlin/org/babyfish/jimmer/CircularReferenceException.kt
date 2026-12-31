package org.babyfish.jimmer

/**
 * Jimmer prohibits bidirectional associations between different objects;
 * any code that attempts to do so will result in this exception.
 *
 * Please view the documentation to know more:
 * https://babyfish-ct.github.io/jimmer-doc/docs/object/immutable/reason/#incorrect-demo
 */
open class CircularReferenceException : RuntimeException()
