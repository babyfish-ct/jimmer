package org.babyfish.jimmer.sql.kt.ast.mutation

import org.babyfish.jimmer.sql.ast.mutation.VersionMode

actual interface KSaveCommandPartialDsl {
    actual fun setVersionMode(mode: VersionMode)
}
