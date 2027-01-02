package org.babyfish.jimmer.sql.meta

import org.babyfish.jimmer.compat.PlatformClass
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.LogicalDeletedInfo

interface GeneratorContext {

    fun getIdGenerator(type: ImmutableType): IdGenerator?

    fun getLogicalDeletedValueGenerator(info: LogicalDeletedInfo?): LogicalDeletedValueGenerator<*>?

    @Throws(Exception::class)
    fun getUserIdGenerator(ref: String): UserIdGenerator<*>

    @Throws(Exception::class)
    fun getUserIdGenerator(userIdGeneratorType: PlatformClass<*>): UserIdGenerator<*>

    @Throws(Exception::class)
    fun getLogicalDeletedValueGenerator(ref: String): LogicalDeletedValueGenerator<*>

    @Throws(Exception::class)
    fun getLogicalDeletedValueGenerator(logicalDeletedValueGeneratorType: PlatformClass<*>): LogicalDeletedValueGenerator<*>
}
