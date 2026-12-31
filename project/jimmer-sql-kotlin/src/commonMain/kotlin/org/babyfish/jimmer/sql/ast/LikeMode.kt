package org.babyfish.jimmer.sql.ast

enum class LikeMode(
    private var startExact: Boolean,
    private var endExact: Boolean
) {

    EXACT(true, true),
    START(true, false),
    END(false, true),
    ANYWHERE(false, false);

    fun isStartExact(): Boolean = startExact

    fun isEndExact(): Boolean = endExact
}
