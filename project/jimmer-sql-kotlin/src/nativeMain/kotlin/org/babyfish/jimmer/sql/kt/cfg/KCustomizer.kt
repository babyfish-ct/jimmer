package org.babyfish.jimmer.sql.kt.cfg

import org.babyfish.jimmer.sql.runtime.Customizer

fun interface KCustomizer {
    fun customize(dsl: KSqlClientDsl)
}

fun KCustomizer.toJavaCustomizer(): Customizer =
    Customizer { builder -> customize(KSqlClientDsl(builder)) }
