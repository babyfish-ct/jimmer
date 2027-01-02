package org.babyfish.jimmer.sql

import kotlin.jvm.JvmField
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.LogicalDeletedInfo
import org.babyfish.jimmer.compat.PlatformClass
import org.babyfish.jimmer.compat.platformClassOf
import org.babyfish.jimmer.sql.di.DefaultLogicalDeletedValueGeneratorProvider
import org.babyfish.jimmer.sql.di.DefaultUserIdGeneratorProvider
import org.babyfish.jimmer.sql.di.LogicalDeletedValueGeneratorProvider
import org.babyfish.jimmer.sql.di.UserIdGeneratorProvider
import org.babyfish.jimmer.sql.meta.GeneratorContext
import org.babyfish.jimmer.sql.meta.IdGenerator
import org.babyfish.jimmer.sql.meta.LogicalDeletedValueGenerator
import org.babyfish.jimmer.sql.meta.MetadataStrategy
import org.babyfish.jimmer.sql.meta.UserIdGenerator

class GeneratorManager(
    @JvmField
    val idGeneratorMap: Map<PlatformClass<*>?, IdGenerator?>,
    userIdGeneratorProvider: UserIdGeneratorProvider?,
    logicalDeletedValueGeneratorProvider: LogicalDeletedValueGeneratorProvider?,
    @JvmField
    val metadataStrategy: MetadataStrategy
) : GeneratorContext {

    private val userIdGeneratorProvider: UserIdGeneratorProvider =
        userIdGeneratorProvider ?: DefaultUserIdGeneratorProvider()

    private val logicalDeletedValueGeneratorProvider: LogicalDeletedValueGeneratorProvider =
        logicalDeletedValueGeneratorProvider ?: DefaultLogicalDeletedValueGeneratorProvider()

    private var sqlClient: SqlClient? = null

    fun initialize(sqlClient: SqlClient) {
        this.sqlClient = sqlClient
    }

    override fun getIdGenerator(type: ImmutableType): IdGenerator? =
        idGeneratorMap[platformClassOf(type.kotlinClass)] ?: idGeneratorMap[null]

    override fun getLogicalDeletedValueGenerator(info: LogicalDeletedInfo?): LogicalDeletedValueGenerator<*>? =
        null

    override fun getUserIdGenerator(ref: String): UserIdGenerator<*> =
        userIdGeneratorProvider.get(ref, requireClient())

    override fun getUserIdGenerator(userIdGeneratorType: PlatformClass<*>): UserIdGenerator<*> {
        @Suppress("UNCHECKED_CAST")
        return userIdGeneratorProvider.get(
            userIdGeneratorType as PlatformClass<UserIdGenerator<*>>,
            requireClient()
        )
    }

    override fun getLogicalDeletedValueGenerator(ref: String): LogicalDeletedValueGenerator<*> =
        logicalDeletedValueGeneratorProvider.get(ref, requireClient())

    override fun getLogicalDeletedValueGenerator(
        logicalDeletedValueGeneratorType: PlatformClass<*>
    ): LogicalDeletedValueGenerator<*> {
        @Suppress("UNCHECKED_CAST")
        return logicalDeletedValueGeneratorProvider.get(
            logicalDeletedValueGeneratorType as PlatformClass<LogicalDeletedValueGenerator<*>>,
            requireClient()
        )
    }

    private fun requireClient(): SqlClient =
        sqlClient ?: throw IllegalStateException("GeneratorManager is not initialized")
}
