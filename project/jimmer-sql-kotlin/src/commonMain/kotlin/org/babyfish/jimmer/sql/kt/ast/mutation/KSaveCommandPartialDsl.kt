package org.babyfish.jimmer.sql.kt.ast.mutation

import org.babyfish.jimmer.sql.ast.mutation.VersionMode

/**
 * Common contract for save command configuration. JVM exposes the complete DSL;
 * native currently exposes the version-mode configuration contract.
 */
expect interface KSaveCommandPartialDsl {

    fun setVersionMode(mode: VersionMode)
}
