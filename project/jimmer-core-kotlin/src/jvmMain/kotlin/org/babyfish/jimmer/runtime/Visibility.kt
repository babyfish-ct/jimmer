package org.babyfish.jimmer.runtime

import java.io.ObjectStreamException
import java.io.Serializable
import java.util.Arrays

/**
 * Cheaper than `java.util.BitSet`
 */
actual abstract class Visibility : Serializable {

    actual abstract fun visible(propId: Int): Boolean

    actual abstract fun show(propId: Int, visible: Boolean)

    actual abstract fun longCount(): Int

    override fun toString(): String {
        val lc = longCount()
        var propId = 0
        var addComma = false
        val builder = StringBuilder()
        builder.append("Visibility{hiddenPropIds=[")
        for (i in 0 until lc) {
            if (!visible(++propId)) {
                if (addComma) {
                    builder.append(',')
                } else {
                    addComma = true
                }
                builder.append(propId)
            }
        }
        builder.append("]}")
        return builder.toString()
    }

    @Throws(ObjectStreamException::class)
    protected open fun writeReplace(): Any = SerializerReplacement(this)

    private class Simple : Visibility() {

        var hidden: Long = 0

        override fun longCount(): Int = 1

        final override fun visible(propId: Int): Boolean {
            val mask = 1L shl propId
            return (hidden and mask) == 0L
        }

        final override fun show(propId: Int, visible: Boolean) {
            val mask = 1L shl propId
            if (visible) {
                hidden = hidden and mask.inv()
            } else {
                hidden = hidden or mask
            }
        }

        override fun hashCode(): Int = hidden.hashCode()

        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is Simple) return false
            return hidden == other.hidden
        }
    }

    private abstract class Composite : Visibility() {

        abstract fun hidden(index: Int): Long

        abstract fun hidden(index: Int, value: Long)

        final override fun visible(propId: Int): Boolean {
            val arrIndex = propId / 64
            val mask = 1L shl (propId - arrIndex * 64)
            return (hidden(arrIndex) and mask) == 0L
        }

        final override fun show(propId: Int, visible: Boolean) {
            val arrIndex = propId / 64
            val mask = 1L shl (propId - arrIndex * 64)
            if (visible) {
                hidden(arrIndex, hidden(arrIndex) and mask.inv())
            } else {
                hidden(arrIndex, hidden(arrIndex) or mask)
            }
        }
    }

    private class Composite2 : Composite() {

        private var hidden0: Long = 0

        private var hidden1: Long = 0

        override fun longCount(): Int = 2

        override fun hidden(index: Int): Long = when (index) {
            0 -> hidden0
            1 -> hidden1
            else -> throw AssertionError("Internal bug")
        }

        override fun hidden(index: Int, value: Long) {
            when (index) {
                0 -> hidden0 = value
                1 -> hidden1 = value
                else -> throw AssertionError("Internal bug")
            }
        }

        override fun hashCode(): Int = Arrays.hashCode(longArrayOf(hidden0, hidden1))

        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is Composite2) return false
            return hidden0 == other.hidden0 && hidden1 == other.hidden1
        }
    }

    private class Composite3 : Composite() {

        private var hidden0: Long = 0

        private var hidden1: Long = 0

        private var hidden2: Long = 0

        override fun longCount(): Int = 3

        override fun hidden(index: Int): Long = when (index) {
            0 -> hidden0
            1 -> hidden1
            2 -> hidden2
            else -> throw AssertionError("Internal bug")
        }

        override fun hidden(index: Int, value: Long) {
            when (index) {
                0 -> hidden0 = value
                1 -> hidden1 = value
                2 -> hidden2 = value
                else -> throw AssertionError("Internal bug")
            }
        }

        override fun hashCode(): Int = Arrays.hashCode(longArrayOf(hidden0, hidden1, hidden2))

        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is Composite3) return false
            return hidden0 == other.hidden0 &&
                hidden1 == other.hidden1 &&
                hidden2 == other.hidden2
        }
    }

    private class Composite4 : Composite() {

        private var hidden0: Long = 0

        private var hidden1: Long = 0

        private var hidden2: Long = 0

        private var hidden3: Long = 0

        override fun longCount(): Int = 4

        override fun hidden(index: Int): Long = when (index) {
            0 -> hidden0
            1 -> hidden1
            2 -> hidden2
            3 -> hidden3
            else -> throw AssertionError("Internal bug")
        }

        override fun hidden(index: Int, value: Long) {
            when (index) {
                0 -> hidden0 = value
                1 -> hidden1 = value
                2 -> hidden2 = value
                3 -> hidden3 = value
                else -> throw AssertionError("Internal bug")
            }
        }

        override fun hashCode(): Int =
            Arrays.hashCode(longArrayOf(hidden0, hidden1, hidden2, hidden3))

        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is Composite4) return false
            return hidden0 == other.hidden0 &&
                hidden1 == other.hidden1 &&
                hidden2 == other.hidden2 &&
                hidden3 == other.hidden3
        }
    }

    private class CompositeAny(longCount: Int) : Composite() {

        private val hiddenArr = LongArray(longCount)

        override fun longCount(): Int = hiddenArr.size

        override fun hidden(index: Int): Long = hiddenArr[index]

        override fun hidden(index: Int, value: Long) {
            hiddenArr[index] = value
        }

        override fun hashCode(): Int = Arrays.hashCode(hiddenArr)

        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is CompositeAny) return false
            return Arrays.equals(hiddenArr, other.hiddenArr)
        }
    }

    private class SerializerReplacement : Serializable {

        private var longCount: Int = 0

        private var longArr: LongArray? = null

        constructor()

        constructor(visibility: Visibility) {
            longCount = visibility.longCount()
            if (longCount == 1) {
                longArr = longArrayOf((visibility as Simple).hidden)
            } else {
                val composite = visibility as Composite
                val arr = LongArray(composite.longCount())
                for (i in arr.size - 1 downTo 0) {
                    arr[i] = composite.hidden(i)
                }
                longArr = arr
            }
        }

        @Throws(ObjectStreamException::class)
        fun readResolve(): Any {
            val visibility = Visibility.of(longCount * 64)
            val arr = longArr!!
            if (visibility is Simple) {
                visibility.hidden = arr[0]
            } else {
                val composite = visibility as Composite
                for (i in longCount - 1 downTo 0) {
                    composite.hidden(i, arr[i])
                }
            }
            return visibility
        }
    }

    actual companion object {

        @JvmStatic
        actual fun of(propCount: Int): Visibility {
            val longCount = (propCount + 63) / 64
            return when (longCount) {
                0, 1 -> Simple()
                2 -> Composite2()
                3 -> Composite3()
                4 -> Composite4()
                else -> {
                    if (propCount < 0) {
                        throw IllegalArgumentException("`propCount` cannot be negative number")
                    }
                    CompositeAny(longCount)
                }
            }
        }
    }
}
