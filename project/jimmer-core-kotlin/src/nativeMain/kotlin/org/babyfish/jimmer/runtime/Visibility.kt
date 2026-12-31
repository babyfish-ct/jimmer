package org.babyfish.jimmer.runtime

actual abstract class Visibility {
    actual abstract fun visible(propId: Int): Boolean
    actual abstract fun show(propId: Int, visible: Boolean)
    actual abstract fun longCount(): Int

    override fun hashCode(): Int {
        var result = 1
        for (i in 0 until longCount() * 64) {
            if (visible(i)) result = 31 * result + i
        }
        return result
    }

    actual companion object {
        actual fun of(propCount: Int): Visibility {
            val chunks = (propCount + 63) / 64
            return object : Visibility() {
                private val longs = LongArray(chunks) { -1L }
                override fun visible(propId: Int): Boolean {
                    val index = propId ushr 6
                    if (index !in longs.indices) return true
                    val bit = propId and 63
                    return ((longs[index] ushr bit) and 1L) != 0L
                }
                override fun show(propId: Int, visible: Boolean) {
                    val index = propId ushr 6
                    if (index >= longs.size) return
                    val bit = propId and 63
                    longs[index] = if (visible) longs[index] or (1L shl bit) else longs[index] and (1L shl bit).inv()
                }
                override fun longCount(): Int = chunks
            }
        }
    }
}
