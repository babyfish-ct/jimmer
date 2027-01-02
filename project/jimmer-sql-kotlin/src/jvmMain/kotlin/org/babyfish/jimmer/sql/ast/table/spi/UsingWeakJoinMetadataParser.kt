package org.babyfish.jimmer.sql.ast.table.spi

import java.lang.annotation.Inherited
import kotlin.reflect.KClass

@Retention(AnnotationRetention.RUNTIME)
@Target(AnnotationTarget.CLASS)
@Inherited
annotation class UsingWeakJoinMetadataParser(
    val value: KClass<out WeakJoinMetadataParser>
)
