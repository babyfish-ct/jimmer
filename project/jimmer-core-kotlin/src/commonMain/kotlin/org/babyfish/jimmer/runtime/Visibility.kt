package org.babyfish.jimmer.runtime

/**
 * Cheaper than `java.util.BitSet`
 */
expect abstract class Visibility {

    abstract fun visible(propId: Int): Boolean

    abstract fun show(propId: Int, visible: Boolean)

    abstract fun longCount(): Int

    companion object {
        fun of(propCount: Int): Visibility
    }
}
