package org.babyfish.jimmer.sql.exception

import org.babyfish.jimmer.ClientException
import org.babyfish.jimmer.client.ApiIgnore
import org.babyfish.jimmer.error.CodeBasedRuntimeException
import org.babyfish.jimmer.json.JsonIgnore
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.TypedProp
import org.babyfish.jimmer.sql.ast.impl.TupleImplementor
import org.babyfish.jimmer.sql.ast.tuple.Tuple2
import org.babyfish.jimmer.sql.runtime.ExportedSavePath
import org.babyfish.jimmer.sql.runtime.MutationPath
import java.util.ArrayList
import java.util.Collections
import java.util.LinkedHashMap
import java.util.LinkedHashSet

/**
 * The exception for save command
 */
@ClientException(
    family = "SAVE_COMMAND",
    subTypes = [
        SaveException.ReadonlyMiddleTable::class,
        SaveException.NullTarget::class,
        SaveException.CannotDissociateTarget::class,
        SaveException.NoIdGenerator::class,
        SaveException.IllegalIdGenerator::class,
        SaveException.IllegalGeneratedId::class,
        SaveException.IllegalInterceptorBehavior::class,
        SaveException.NoKeyProp::class,
        SaveException.NoVersion::class,
        SaveException.OptimisticLockError::class,
        SaveException.NeitherIdNorKey::class,
        SaveException.ReversedRemoteAssociation::class,
        SaveException.LongRemoteAssociation::class,
        SaveException.FailedRemoteValidation::class,
        SaveException.UnstructuredAssociation::class,
        SaveException.TargetIsNotTransferable::class,
        SaveException.IncompleteProperty::class,
        SaveException.InconsistentMappedId::class,
        SaveException.NotUnique::class,
        SaveException.IllegalTargetId::class,
        SaveException.UnloadedFrozenBackReference::class
    ]
)
abstract class SaveException : CodeBasedRuntimeException {

    private var _exportedPath: ExportedSavePath? = null

    /**
     * The path where this exception occurs.
     */
    open val exportedPath: ExportedSavePath
        get() = _exportedPath!!

    private var _path: MutationPath? = null

    constructor(path: MutationPath, message: String?) : super(
        if (message == null || message.isEmpty()) {
            "Save error caused by the path: \"" + path + "\""
        } else {
            "Save error caused by the path: \"" + path + "\": " + message
        },
        null
    ) {
        _path = path
        _exportedPath = path.export()
    }

    constructor(path: ExportedSavePath, message: String?) : super(message, null) {
        _exportedPath = path
    }

    @get:JsonIgnore
    abstract val saveErrorCode: SaveErrorCode

    @get:ApiIgnore
    open val path: MutationPath
        get() {
            var sp = _path
            if (sp == null) {
                sp = MutationPath.of(exportedPath)
                _path = sp
            }
            return sp
        }

    override val fields: Map<String, Any?>
        get() = Collections.singletonMap<String, Any?>("path", exportedPath)

    /**
     * The association middle table is readonly
     */
    @ClientException(code = "READONLY_MIDDLE_TABLE")
    open class ReadonlyMiddleTable : SaveException {

        constructor(path: MutationPath, message: String?) : super(path, message)

        constructor(path: ExportedSavePath, message: String?) : super(path, message)

        @get:JsonIgnore
        override val saveErrorCode: SaveErrorCode
            get() = SaveErrorCode.READONLY_MIDDLE_TABLE
    }

    /**
     * The associated object cannot be null
     */
    @ClientException(code = "NULL_TARGET")
    open class NullTarget : SaveException {

        constructor(path: MutationPath, message: String?) : super(path, message)

        constructor(path: ExportedSavePath, message: String?) : super(path, message)

        @get:JsonIgnore
        override val saveErrorCode: SaveErrorCode
            get() = SaveErrorCode.NULL_TARGET
    }

    /**
     * Some child objects need to be dissociated by in order to save the current object,
     * however, no dissociation behavior if configured on the many-to-one/one-to-one
     * association from child object to parent object, by either annotation or runtime
     * overriding.
     */
    @ClientException(code = "CANNOT_DISSOCIATE_TARGETS")
    open class CannotDissociateTarget : SaveException {

        constructor(path: MutationPath, message: String?) : super(path, message)

        constructor(path: ExportedSavePath, message: String?) : super(path, message)

        @get:JsonIgnore
        override val saveErrorCode: SaveErrorCode
            get() = SaveErrorCode.CANNOT_DISSOCIATE_TARGETS
    }

    @ClientException(code = "NO_ID_GENERATOR")
    open class NoIdGenerator : SaveException {

        constructor(path: MutationPath, message: String?) : super(path, message)

        constructor(path: ExportedSavePath, message: String?) : super(path, message)

        @get:JsonIgnore
        override val saveErrorCode: SaveErrorCode
            get() = SaveErrorCode.NO_ID_GENERATOR
    }

    @ClientException(code = "ILLEGAL_ID_GENERATOR")
    open class IllegalIdGenerator : SaveException {

        constructor(path: MutationPath, message: String?) : super(path, message)

        constructor(path: ExportedSavePath, message: String?) : super(path, message)

        @get:JsonIgnore
        override val saveErrorCode: SaveErrorCode
            get() = SaveErrorCode.ILLEGAL_ID_GENERATOR
    }

    @ClientException(code = "ILLEGAL_GENERATED_ID")
    open class IllegalGeneratedId : SaveException {

        constructor(path: MutationPath, message: String?) : super(path, message)

        constructor(path: ExportedSavePath, message: String?) : super(path, message)

        @get:JsonIgnore
        override val saveErrorCode: SaveErrorCode
            get() = SaveErrorCode.ILLEGAL_GENERATED_ID
    }

    @ClientException(code = "ILLEGAL_INTERCEPTOR_BEHAVIOR")
    open class IllegalInterceptorBehavior : SaveException {

        constructor(path: MutationPath, message: String?) : super(path, message)

        constructor(path: ExportedSavePath, message: String?) : super(path, message)

        @get:JsonIgnore
        override val saveErrorCode: SaveErrorCode
            get() = SaveErrorCode.ILLEGAL_INTERCEPTOR_BEHAVIOR
    }

    @ClientException(code = "NO_KEY_PROP")
    open class NoKeyProp : SaveException {

        constructor(path: MutationPath, message: String?) : super(path, message)

        constructor(path: ExportedSavePath, message: String?) : super(path, message)

        @get:JsonIgnore
        override val saveErrorCode: SaveErrorCode
            get() = SaveErrorCode.NO_KEY_PROP
    }

    @ClientException(code = "NO_VERSION")
    open class NoVersion : SaveException {

        constructor(path: MutationPath, message: String?) : super(path, message)

        constructor(path: ExportedSavePath, message: String?) : super(path, message)

        @get:JsonIgnore
        override val saveErrorCode: SaveErrorCode
            get() = SaveErrorCode.NO_VERSION
    }

    @ClientException(code = "OPTIMISTIC_LOCK_ERROR")
    open class OptimisticLockError : SaveException {

        constructor(path: MutationPath, message: String?) : super(path, message)

        constructor(path: ExportedSavePath, message: String?) : super(path, message)

        @get:JsonIgnore
        override val saveErrorCode: SaveErrorCode
            get() = SaveErrorCode.OPTIMISTIC_LOCK_ERROR
    }

    @ClientException(code = "NEITHER_ID_NOR_KEY")
    open class NeitherIdNorKey : SaveException {

        constructor(path: MutationPath, message: String?) : super(path, message)

        constructor(path: ExportedSavePath, message: String?) : super(path, message)

        @get:JsonIgnore
        override val saveErrorCode: SaveErrorCode
            get() = SaveErrorCode.NEITHER_ID_NOR_KEY
    }

    @ClientException(code = "REVERSED_REMOTE_ASSOCIATION")
    open class ReversedRemoteAssociation : SaveException {

        constructor(path: MutationPath, message: String?) : super(path, message)

        constructor(path: ExportedSavePath, message: String?) : super(path, message)

        @get:JsonIgnore
        override val saveErrorCode: SaveErrorCode
            get() = SaveErrorCode.REVERSED_REMOTE_ASSOCIATION
    }

    @ClientException(code = "LONG_REMOTE_ASSOCIATION")
    open class LongRemoteAssociation : SaveException {

        constructor(path: MutationPath, message: String?) : super(path, message)

        constructor(path: ExportedSavePath, message: String?) : super(path, message)

        @get:JsonIgnore
        override val saveErrorCode: SaveErrorCode
            get() = SaveErrorCode.LONG_REMOTE_ASSOCIATION
    }

    @ClientException(code = "FAILED_REMOTE_VALIDATION")
    open class FailedRemoteValidation : SaveException {

        constructor(path: MutationPath, message: String?) : super(path, message)

        constructor(path: ExportedSavePath, message: String?) : super(path, message)

        @get:JsonIgnore
        override val saveErrorCode: SaveErrorCode
            get() = SaveErrorCode.FAILED_REMOTE_VALIDATION
    }

    @ClientException(code = "UNSTRUCTURED_ASSOCIATION")
    open class UnstructuredAssociation : SaveException {

        constructor(path: MutationPath, message: String?) : super(path, message)

        constructor(path: ExportedSavePath, message: String?) : super(path, message)

        @get:JsonIgnore
        override val saveErrorCode: SaveErrorCode
            get() = SaveErrorCode.UNSTRUCTURED_ASSOCIATION
    }

    @ClientException(code = "TARGET_IS_NOT_TRANSFERABLE")
    open class TargetIsNotTransferable : SaveException {

        constructor(path: MutationPath, message: String?) : super(path, message)

        constructor(path: ExportedSavePath, message: String?) : super(path, message)

        override val saveErrorCode: SaveErrorCode
            get() = SaveErrorCode.TARGET_IS_NOT_TRANSFERABLE
    }

    @ClientException(code = "INCOMPLETE_PROPERTY")
    open class IncompleteProperty : SaveException {

        constructor(path: MutationPath, message: String?) : super(path, message)

        constructor(path: ExportedSavePath, message: String?) : super(path, message)

        override val saveErrorCode: SaveErrorCode
            get() = SaveErrorCode.INCOMPLETE_PROPERTY
    }

    @ClientException(code = "INCONSISTENT_MAPPED_ID")
    open class InconsistentMappedId : SaveException {

        private var _prop: ImmutableProp? = null

        @get:ApiIgnore
        open val prop: ImmutableProp
            get() = _prop!!

        constructor(path: MutationPath, message: String?, prop: ImmutableProp) : super(path, message) {
            _prop = prop
        }

        constructor(path: ExportedSavePath, message: String?, prop: ImmutableProp) : super(path, message) {
            _prop = prop
        }

        override val saveErrorCode: SaveErrorCode
            get() = SaveErrorCode.INCONSISTENT_MAPPED_ID
    }

    @ClientException(code = "NOT_UNIQUE")
    open class NotUnique : SaveException {

        private var _valueMap: Map<String, Any?>? = null

        private var _props: List<ImmutableProp>? = null

        @get:ApiIgnore
        open val valueMap: Map<String, Any?>
            get() = _valueMap!!

        @get:ApiIgnore
        open val props: List<ImmutableProp>
            get() = _props!!

        constructor(
            path: MutationPath,
            message: String?,
            props: Set<@JvmSuppressWildcards ImmutableProp>,
            value: Any?
        ) : super(path, message) {
            val pair = notUniqueData(props, value)
            _valueMap = pair._1
            _props = pair._2
        }

        constructor(
            path: ExportedSavePath,
            message: String?,
            props: Set<@JvmSuppressWildcards ImmutableProp>,
            value: Any?
        ) : super(path, message) {
            val pair = notUniqueData(props, value)
            _valueMap = pair._1
            _props = pair._2
        }

        override val saveErrorCode: SaveErrorCode
            get() = SaveErrorCode.NOT_UNIQUE

        @ApiIgnore
        @Suppress("UNCHECKED_CAST")
        fun <T> getValue(prop: TypedProp.Single<*, T>): T =
            getValue(prop.unwrap()) as T

        @ApiIgnore
        fun getValue(prop: ImmutableProp): Any? {
            val type = path.type
            if (!prop.declaringType.isAssignableFrom(type)) {
                throw IllegalArgumentException(
                    "The declaring type of \"" +
                        prop +
                        "\" is not assignable from \"" +
                        type +
                        "\""
                )
            }
            val value = valueMap[prop.name]
            if (value == null && !valueMap.containsKey(prop.name)) {
                throw IllegalArgumentException(
                    "Not value of \"" +
                        prop.name +
                        "\", it must be one of " +
                        valueMap.keys
                )
            }
            return value
        }

        @ApiIgnore
        fun isMatched(vararg props: TypedProp.Single<*, *>): Boolean {
            val unwrappedProps = Array(props.size) { props[it].unwrap() }
            return isMatched(*unwrappedProps)
        }

        @ApiIgnore
        fun isMatched(vararg props: ImmutableProp): Boolean {
            val type = path.type
            val propNames = LinkedHashSet<String>((props.size * 4 + 2) / 3)
            for (prop in props) {
                if (!prop.declaringType.isAssignableFrom(type)) {
                    return false
                }
                propNames.add(prop.name)
            }
            return propNames == valueMap.keys
        }

    }

    /**
     * The associated id that does not exists in database
     */
    @ClientException(code = "ILLEGAL_TARGET_ID")
    open class IllegalTargetId : SaveException {

        private var _prop: ImmutableProp? = null

        private var _targetIds: Collection<*>? = null

        @get:ApiIgnore
        open val prop: ImmutableProp?
            get() = _prop

        @get:ApiIgnore
        open val targetIds: Collection<*>
            get() = _targetIds!!

        constructor(
            path: MutationPath,
            message: String?,
            prop: ImmutableProp?,
            targetIds: Collection<*>
        ) : super(path, message) {
            _prop = prop
            _targetIds = targetIds
        }

        constructor(
            path: ExportedSavePath,
            message: String?,
            prop: ImmutableProp?,
            targetIds: Collection<*>
        ) : super(path, message) {
            _prop = prop
            _targetIds = targetIds
        }

        @get:JsonIgnore
        override val saveErrorCode: SaveErrorCode
            get() = SaveErrorCode.ILLEGAL_TARGET_ID
    }

    @ClientException(code = "UNLOADED_FROZEN_BACK_REFERENCE")
    open class UnloadedFrozenBackReference : SaveException {

        private var _backReferenceProp: ImmutableProp? = null

        @get:ApiIgnore
        open val backReferenceProp: ImmutableProp
            get() = _backReferenceProp!!

        constructor(
            path: MutationPath,
            message: String?,
            backReferenceProp: ImmutableProp
        ) : super(path, message) {
            _backReferenceProp = backReferenceProp
        }

        constructor(
            path: ExportedSavePath,
            message: String?,
            backReferenceProp: ImmutableProp
        ) : super(path, message) {
            _backReferenceProp = backReferenceProp
        }

        @get:JsonIgnore
        override val saveErrorCode: SaveErrorCode
            get() = SaveErrorCode.UNLOADED_FROZEN_BACK_REFERENCE
    }
}

private fun notUniqueData(
    props: Set<@JvmSuppressWildcards ImmutableProp>,
    value: Any?
): Tuple2<Map<String, Any?>, List<ImmutableProp>> {
    if (props.size == 1) {
        val prop = props.iterator().next()
        return Tuple2<Map<String, Any?>, List<ImmutableProp>>(
            Collections.singletonMap<String, Any?>(prop.name, value),
            Collections.singletonList(prop)
        )
    }
    if (value !is TupleImplementor) {
        throw IllegalArgumentException(
            "When the size of \"props\" is greater than 1, " +
                "the value must be an tuple"
        )
    }
    val tuple = value
    if (props.size != tuple.size()) {
        throw IllegalArgumentException(
            "When property count is " +
                props.size +
                ", but the value count is " +
                tuple.size()
        )
    }
    val map = LinkedHashMap<String, Any?>((props.size * 4 + 2) / 3)
    val list = ArrayList<ImmutableProp>()
    var index = 0
    for (prop in props) {
        map[prop.name] = tuple.get(index++)
        list.add(prop)
    }
    return Tuple2<Map<String, Any?>, List<ImmutableProp>>(
        Collections.unmodifiableMap(map),
        Collections.unmodifiableList(list)
    )
}
