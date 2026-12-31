package org.babyfish.jimmer

interface Dto<I> {
    fun toImmutable(): I
}
