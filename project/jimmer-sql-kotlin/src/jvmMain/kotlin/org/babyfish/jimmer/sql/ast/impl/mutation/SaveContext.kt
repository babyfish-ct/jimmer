package org.babyfish.jimmer.sql.ast.impl.mutation

import org.babyfish.jimmer.ImmutableObjects
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.TargetLevel
import org.babyfish.jimmer.runtime.DraftSpi
import org.babyfish.jimmer.sql.OneToMany
import org.babyfish.jimmer.sql.ast.Predicate
import org.babyfish.jimmer.sql.ast.mutation.AffectedTable
import org.babyfish.jimmer.sql.ast.mutation.AssociatedSaveMode
import org.babyfish.jimmer.sql.ast.mutation.SaveMode
import org.babyfish.jimmer.sql.ast.mutation.UnloadedVersionBehavior
import org.babyfish.jimmer.sql.exception.SaveException
import org.babyfish.jimmer.sql.fetcher.Fetcher
import org.babyfish.jimmer.sql.meta.IdGenerator
import org.babyfish.jimmer.sql.meta.UserIdGenerator
import org.babyfish.jimmer.sql.meta.impl.IdentityIdGenerator
import org.babyfish.jimmer.sql.meta.impl.SequenceIdGenerator
import org.babyfish.jimmer.sql.runtime.ExceptionTranslator
import org.babyfish.jimmer.sql.runtime.ExecutionPurpose
import org.babyfish.jimmer.sql.runtime.Executor
import org.babyfish.jimmer.sql.runtime.ExecutorContext
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor
import org.babyfish.jimmer.sql.runtime.MutationPath
import java.sql.Connection
import java.sql.ResultSet
import java.util.Collections
import java.util.IdentityHashMap

class SaveContext : MutationContext {

    @JvmField
    val options: SaveOptions

    @JvmField
    val con: Connection

    @JvmField
    val fetcher: Fetcher<*>?

    @JvmField
    val trigger: MutationTrigger?

    @JvmField
    val affectedRowCountMap: MutableMap<AffectedTable, Int>

    @JvmField
    val backReferenceProp: ImmutableProp?

    @JvmField
    val backReferenceFrozen: Boolean

    // Targets were references before Saver injected the inverse association's FK.
    @JvmField
    val backReferenceOnly: Boolean

    private val saveResultCoverage: SaveResultCoverage

    private val rejectedDrafts: MutableSet<DraftSpi>

    private val unavailableAssociationTargets: MutableSet<DraftSpi>

    private val preselectedAcceptedDrafts: MutableSet<DraftSpi>

    @JvmField
    var updateWhereEnabled: Boolean = false

    @JvmField
    var updateWherePredicate: Predicate? = null

    constructor(
        options: SaveOptions,
        con: Connection,
        type: ImmutableType,
        fetcher: Fetcher<*>?
    ) : this(
        options,
        con,
        type,
        fetcher,
        if (options.triggers != null) MutationTrigger() else null,
        LinkedHashMap()
    )

    constructor(
        options: SaveOptions,
        con: Connection,
        type: ImmutableType,
        fetcher: Fetcher<*>?,
        trigger: MutationTrigger?,
        affectedRowCountMap: MutableMap<AffectedTable, Int>
    ) : super(MutationPath.root(type)) {
        this.options = options
        this.con = con
        this.fetcher = fetcher
        this.trigger = trigger
        this.backReferenceProp = null
        this.backReferenceFrozen = false
        this.backReferenceOnly = false
        this.affectedRowCountMap = affectedRowCountMap
        this.saveResultCoverage = SaveResultCoverage()
        this.rejectedDrafts = Collections.newSetFromMap(IdentityHashMap<DraftSpi, Boolean>())
        this.unavailableAssociationTargets = Collections.newSetFromMap(IdentityHashMap<DraftSpi, Boolean>())
        this.preselectedAcceptedDrafts = Collections.newSetFromMap(IdentityHashMap<DraftSpi, Boolean>())
    }

    private constructor(
        parent: SaveContext,
        prop: ImmutableProp?,
        backProp: ImmutableProp?
    ) : super(
        if (prop != null) parent.path.to(prop) else parent.path.backFrom(backProp!!)
    ) {
        val currentProp: ImmutableProp? = if (prop == null) backProp!!.opposite else prop
        val currentBackProp: ImmutableProp? = if (prop == null) backProp else prop.opposite
        var saveMode = SaveMode.UPSERT
        if (currentProp != null) {
            when (parent.options.getAssociatedMode(currentProp)) {
                AssociatedSaveMode.APPEND -> saveMode = SaveMode.INSERT_ONLY
                AssociatedSaveMode.APPEND_IF_ABSENT -> saveMode = SaveMode.INSERT_IF_ABSENT
                AssociatedSaveMode.UPDATE -> saveMode = SaveMode.UPDATE_ONLY
                AssociatedSaveMode.VIOLENTLY_REPLACE ->
                    if (currentProp.isColumnDefinition) {
                        saveMode = SaveMode.NON_IDEMPOTENT_UPSERT
                    } else {
                        saveMode = SaveMode.INSERT_ONLY
                    }
                else -> {}
            }
        }
        var options = parent.options.withMode(saveMode)
        if (currentProp != null) {
            options = options.withAssociatedOptions(currentProp)
        }
        this.options = options
        this.backReferenceOnly = false
        this.con = parent.con
        this.fetcher = null
        this.trigger = parent.trigger
        if (currentProp != null) {
            val mappedBy = currentProp.mappedBy
            if (mappedBy != null && mappedBy.isReference(TargetLevel.ENTITY)) {
                this.backReferenceProp = mappedBy
                this.backReferenceFrozen =
                    (currentProp.associationAnnotation!! as java.lang.annotation.Annotation)
                        .annotationType() == OneToMany::class.java &&
                        !parent.options.isTargetTransferable(currentProp)
            } else {
                this.backReferenceProp = null
                this.backReferenceFrozen = false
            }
        } else {
            this.backReferenceProp = currentBackProp
            this.backReferenceFrozen = false
        }
        this.affectedRowCountMap = parent.affectedRowCountMap
        this.saveResultCoverage = parent.saveResultCoverage
        this.rejectedDrafts = parent.rejectedDrafts
        this.unavailableAssociationTargets = parent.unavailableAssociationTargets
        this.preselectedAcceptedDrafts = parent.preselectedAcceptedDrafts
    }

    private constructor(base: SaveContext, sqlClient: JSqlClientImplementor) :
        this(base, base.options.withSqlClient(sqlClient), base.backReferenceOnly)

    private constructor(
        base: SaveContext,
        options: SaveOptions,
        backReferenceOnly: Boolean
    ) : super(base.path) {
        this.options = options
        this.backReferenceOnly = backReferenceOnly
        this.con = base.con
        this.fetcher = base.fetcher
        this.trigger = base.trigger
        this.affectedRowCountMap = base.affectedRowCountMap
        this.backReferenceProp = base.backReferenceProp
        this.backReferenceFrozen = base.backReferenceFrozen
        this.saveResultCoverage = base.saveResultCoverage
        this.rejectedDrafts = base.rejectedDrafts
        this.unavailableAssociationTargets = base.unavailableAssociationTargets
        this.preselectedAcceptedDrafts = base.preselectedAcceptedDrafts
        this.updateWhereEnabled = base.updateWhereEnabled
        this.updateWherePredicate = base.updateWherePredicate
    }

    fun isIdOnlyReference(draft: DraftSpi): Boolean {
        return draft.__isLoaded(draft.__type().idProp.id) &&
            !options.isForceMatchedUpdate &&
            options.isIdOnlyAsReference(path.prop) &&
            !options.hasAssignment(draft.__type()) &&
            options.getUnloadedVersionBehavior(draft.__type()) == UnloadedVersionBehavior.IGNORE &&
            ImmutableObjects.isIdOnly(draft)
    }

    fun backReferenceOnly(): SaveContext =
        SaveContext(this, options.withMode(SaveMode.UPDATE_ONLY), true)

    fun allocateId(): Any? {
        val idGenerator: IdGenerator? = options
            .sqlClient
            .generatorContext
            .getIdGenerator(path.type)
        if (idGenerator == null) {
            throw SaveException.NoIdGenerator(
                path,
                "Cannot save \"" +
                    path.type + "\" " +
                    "without id because id generator is not specified"
            )
        }
        val sqlClient = options.sqlClient
        if (idGenerator is SequenceIdGenerator) {
            val sql = sqlClient.dialect.getSelectIdFromSequenceSql(idGenerator.sequenceName)
            return sqlClient.executor.execute(
                Executor.Args<Any?>(
                    sqlClient,
                    con,
                    sql,
                    Collections.emptyList<Any?>(),
                    if (sqlClient.sqlFormatter.isPretty) Collections.emptyList<Int>() else null,
                    ExecutionPurpose.MUTATE,
                    options.exceptionTranslator,
                    null
                ) { stmt, _ ->
                    stmt.executeQuery().use { rs ->
                        rs.next()
                        rs.getObject(1)
                    }
                }
            )
        }
        if (idGenerator is UserIdGenerator<*>) {
            return idGenerator.generate(path.type.javaClass)
        }
        if (idGenerator is IdentityIdGenerator) {
            return null
        }
        throw SaveException.IllegalIdGenerator(
            path,
            "Illegal id generator type: \"" +
                idGenerator.javaClass.name +
                "\", id generator must be sub type of \"" +
                SequenceIdGenerator::class.java.name +
                "\", \"" +
                IdentityIdGenerator::class.java.name +
                "\" or \"" +
                UserIdGenerator::class.java.name +
                "\""
        )
    }

    fun prop(prop: ImmutableProp): SaveContext = SaveContext(this, prop, null)

    fun backProp(backProp: ImmutableProp): SaveContext = SaveContext(this, null, backProp)

    fun investigator(sqlClient: JSqlClientImplementor): SaveContext =
        SaveContext(
            this,
            Investigators.toInvestigatorSqlClient(
                sqlClient,
                object : ExceptionTranslator.Args {
                    override fun sqlClient(): JSqlClientImplementor = sqlClient
                    override fun sql(): String = ""
                    override fun purpose(): ExecutionPurpose = ExecutionPurpose.MUTATE
                    override fun ctx(): ExecutorContext? = null
                }
            )
        )

    fun investigator(ctx: Executor.BatchContext): SaveContext =
        SaveContext(
            this,
            Investigators.toInvestigatorSqlClient(ctx.sqlClient(), ctx)
        )

    fun isIdRetrievingRequired(): Boolean {
        val path = this.path
        if (path.parent == null) {
            return false
        }
        val backProp = path.backProp
        return backProp == null || !backProp.isColumnDefinition
    }

    fun addSaveResultCoverage(draft: DraftSpi, props: Collection<ImmutableProp>) {
        saveResultCoverage.add(draft, props)
    }

    fun isSaveResultCovered(draft: DraftSpi, prop: ImmutableProp): Boolean =
        saveResultCoverage.contains(draft, prop)

    fun hasSaveResultCoverage(draft: DraftSpi): Boolean =
        saveResultCoverage.containsAny(draft)

    fun markSaveReturningNotAccepted(draft: DraftSpi) {
        rejectedDrafts.add(draft)
    }

    fun isSaveReturningNotAccepted(draft: DraftSpi): Boolean =
        rejectedDrafts.contains(draft)

    fun markRejected(draft: DraftSpi) {
        rejectedDrafts.add(draft)
    }

    fun isRejected(draft: DraftSpi): Boolean = rejectedDrafts.contains(draft)

    fun markAssociationTargetUnavailable(draft: DraftSpi) {
        unavailableAssociationTargets.add(draft)
    }

    fun isAssociationTargetUnavailable(draft: DraftSpi): Boolean =
        unavailableAssociationTargets.contains(draft)

    fun markPreselectedAccepted(draft: DraftSpi) {
        preselectedAcceptedDrafts.add(draft)
    }

    fun isPreselectedAccepted(draft: DraftSpi): Boolean =
        preselectedAcceptedDrafts.contains(draft)
}
