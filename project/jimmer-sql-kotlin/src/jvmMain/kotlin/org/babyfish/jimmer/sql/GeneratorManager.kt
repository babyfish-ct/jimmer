package org.babyfish.jimmer.sql

import org.babyfish.jimmer.impl.util.PropCache
import org.babyfish.jimmer.impl.util.TypeCache
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.LogicalDeletedInfo
import org.babyfish.jimmer.meta.TargetLevel
import org.babyfish.jimmer.sql.di.DefaultLogicalDeletedValueGeneratorProvider
import org.babyfish.jimmer.sql.di.DefaultUserIdGeneratorProvider
import org.babyfish.jimmer.sql.di.LogicalDeletedValueGeneratorProvider
import org.babyfish.jimmer.sql.di.UserIdGeneratorProvider
import org.babyfish.jimmer.sql.meta.GeneratorContext
import org.babyfish.jimmer.sql.meta.IdGenerator
import org.babyfish.jimmer.sql.meta.LogicalDeletedValueGenerator
import org.babyfish.jimmer.sql.meta.MetadataStrategy
import org.babyfish.jimmer.sql.meta.MiddleTable
import org.babyfish.jimmer.sql.meta.UserIdGenerator
import org.babyfish.jimmer.sql.meta.impl.IdGenerators
import org.babyfish.jimmer.sql.meta.impl.LogicalDeletedValueGenerators

class GeneratorManager(
    private val idGeneratorMap: Map<Class<*>?, IdGenerator?>,
    userIdGeneratorProvider: UserIdGeneratorProvider?,
    logicalDeletedValueGeneratorProvider: LogicalDeletedValueGeneratorProvider?,
    private val metadataStrategy: MetadataStrategy
) : GeneratorContext {

    private val userIdGeneratorProvider: UserIdGeneratorProvider =
        userIdGeneratorProvider ?: DefaultUserIdGeneratorProvider()

    private val logicalDeletedValueGeneratorProvider: LogicalDeletedValueGeneratorProvider =
        logicalDeletedValueGeneratorProvider ?: DefaultLogicalDeletedValueGeneratorProvider()

    private val idGeneratorCache: TypeCache<IdGenerator?> =
        TypeCache(this::createIdGenerator, true)

    private val logicalDeletedTypeCache: TypeCache<LogicalDeletedValueGenerator<*>?> =
        TypeCache(this::createLogicalDeletedValueGenerator, true)

    private val logicalDeletedPropCache: PropCache<LogicalDeletedValueGenerator<*>?> =
        PropCache(this::createLogicalDeletedValueGenerator, true)

    private lateinit var sqlClient: JSqlClient

    fun initialize(sqlClient: JSqlClient) {
        this.sqlClient = sqlClient
    }

    override fun getIdGenerator(type: ImmutableType): IdGenerator? =
        idGeneratorCache.get(type)

    override fun getLogicalDeletedValueGenerator(info: LogicalDeletedInfo?): LogicalDeletedValueGenerator<*>? {
        if (info == null) {
            return null
        }
        val prop = info.prop
        if (!prop.isAssociation(TargetLevel.ENTITY)) {
            return logicalDeletedTypeCache.get(prop.declaringType)
        }
        val mappedBy = prop.mappedBy
        return logicalDeletedPropCache.get(mappedBy ?: prop)
    }

    @Throws(Exception::class)
    override fun getUserIdGenerator(ref: String): UserIdGenerator<*> =
        userIdGeneratorProvider.get(ref, sqlClient)

    @Suppress("UNCHECKED_CAST")
    @Throws(Exception::class)
    override fun getUserIdGenerator(userIdGeneratorType: Class<*>): UserIdGenerator<*> =
        userIdGeneratorProvider.get(userIdGeneratorType as Class<UserIdGenerator<*>>, sqlClient)

    @Throws(Exception::class)
    override fun getLogicalDeletedValueGenerator(ref: String): LogicalDeletedValueGenerator<*> =
        logicalDeletedValueGeneratorProvider.get(ref, sqlClient)

    @Suppress("UNCHECKED_CAST")
    @Throws(Exception::class)
    override fun getLogicalDeletedValueGenerator(
        logicalDeletedValueGeneratorType: Class<*>
    ): LogicalDeletedValueGenerator<*> =
        logicalDeletedValueGeneratorProvider.get(
            logicalDeletedValueGeneratorType as Class<LogicalDeletedValueGenerator<*>>,
            sqlClient
        )

    private fun createIdGenerator(type: ImmutableType): IdGenerator? {
        val idGenerator = idGeneratorMap[type.javaClass] ?: idGeneratorMap[null]
        return idGenerator ?: IdGenerators.of(type, metadataStrategy, this)
    }

    private fun createLogicalDeletedValueGenerator(type: ImmutableType): LogicalDeletedValueGenerator<*>? =
        LogicalDeletedValueGenerators.of(type.logicalDeletedInfo, this)

    private fun createLogicalDeletedValueGenerator(prop: ImmutableProp): LogicalDeletedValueGenerator<*>? {
        val middleTable: MiddleTable = prop.getStorage(metadataStrategy)
            ?: throw NullPointerException()
        return LogicalDeletedValueGenerators.of(middleTable.logicalDeletedInfo, this)
    }
}
