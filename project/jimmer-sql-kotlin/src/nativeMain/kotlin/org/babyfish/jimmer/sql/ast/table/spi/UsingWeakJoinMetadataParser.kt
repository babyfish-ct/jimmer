package org.babyfish.jimmer.sql.ast.table.spi

import kotlin.reflect.KClass

@Retention(AnnotationRetention.RUNTIME)
@Target(AnnotationTarget.CLASS)
annotation class UsingWeakJoinMetadataParser(
    val value: KClass<out WeakJoinMetadataParser>
)
