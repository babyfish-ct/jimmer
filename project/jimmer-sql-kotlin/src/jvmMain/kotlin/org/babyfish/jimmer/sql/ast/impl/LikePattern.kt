package org.babyfish.jimmer.sql.ast.impl

import org.babyfish.jimmer.sql.ast.LikeMode

class LikePattern private constructor() {

    companion object {

        @JvmStatic
        fun of(pattern: String, mode: LikeMode): String {
            var p = pattern
            if (!mode.isStartExact() && !p.startsWith("%")) {
                p = '%' + p
            }
            if (!mode.isEndExact()) {
                // An existing trailing '%' can be escaped. Appending another wildcard
                // also preserves the meaning of an unescaped '%' without assuming an escape character.
                p += '%'
            }
            return p
        }
    }
}
