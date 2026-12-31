package org.babyfish.jimmer.sql.exception

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.TypedProp
import org.babyfish.jimmer.sql.ast.impl.TupleImplementor
import org.babyfish.jimmer.sql.runtime.ExportedSavePath
import org.babyfish.jimmer.sql.runtime.MutationPath

abstract class SaveException : RuntimeException {

    private var _exportedPath: ExportedSavePath? = null
    private var _path: MutationPath? = null

    open val exportedPath: ExportedSavePath
        get() = _exportedPath ?: error("No exported path is available")

    open val path: MutationPath
        get() {
            var current = _path
            if (current == null) {
                current = MutationPath.of(exportedPath)
                _path = current
            }
            return current
        }

    constructor(path: MutationPath, message: String?) : super(
        if (message == null || message.isEmpty()) {
            "Save error caused by the path: \"$path\""
        } else {
            "Save error caused by the path: \"$path\": $message"
        }
    ) {
        _path = path
        _exportedPath = path.export()
    }

    constructor(path: ExportedSavePath, message: String?) : super(message) {
        _exportedPath = path
    }

    abstract val saveErrorCode: SaveErrorCode

    open class ReadonlyMiddleTable : SaveException {
        constructor(path: MutationPath, message: String?) : super(path, message)
        constructor(path: ExportedSavePath, message: String?) : super(path, message)
        override val saveErrorCode: SaveErrorCode get() = SaveErrorCode.READONLY_MIDDLE_TABLE
    }

    open class NullTarget : SaveException {
        constructor(path: MutationPath, message: String?) : super(path, message)
        constructor(path: ExportedSavePath, message: String?) : super(path, message)
        override val saveErrorCode: SaveErrorCode get() = SaveErrorCode.NULL_TARGET
    }

    open class CannotDissociateTarget : SaveException {
        constructor(path: MutationPath, message: String?) : super(path, message)
        constructor(path: ExportedSavePath, message: String?) : super(path, message)
        override val saveErrorCode: SaveErrorCode get() = SaveErrorCode.CANNOT_DISSOCIATE_TARGETS
    }

    open class NoIdGenerator : SaveException {
        constructor(path: MutationPath, message: String?) : super(path, message)
        constructor(path: ExportedSavePath, message: String?) : super(path, message)
        override val saveErrorCode: SaveErrorCode get() = SaveErrorCode.NO_ID_GENERATOR
    }

    open class IllegalIdGenerator : SaveException {
        constructor(path: MutationPath, message: String?) : super(path, message)
        constructor(path: ExportedSavePath, message: String?) : super(path, message)
        override val saveErrorCode: SaveErrorCode get() = SaveErrorCode.ILLEGAL_ID_GENERATOR
    }

    open class IllegalGeneratedId : SaveException {
        constructor(path: MutationPath, message: String?) : super(path, message)
        constructor(path: ExportedSavePath, message: String?) : super(path, message)
        override val saveErrorCode: SaveErrorCode get() = SaveErrorCode.ILLEGAL_GENERATED_ID
    }

    open class IllegalInterceptorBehavior : SaveException {
        constructor(path: MutationPath, message: String?) : super(path, message)
        constructor(path: ExportedSavePath, message: String?) : super(path, message)
        override val saveErrorCode: SaveErrorCode get() = SaveErrorCode.ILLEGAL_INTERCEPTOR_BEHAVIOR
    }

    open class NoKeyProp : SaveException {
        constructor(path: MutationPath, message: String?) : super(path, message)
        constructor(path: ExportedSavePath, message: String?) : super(path, message)
        override val saveErrorCode: SaveErrorCode get() = SaveErrorCode.NO_KEY_PROP
    }

    open class NoVersion : SaveException {
        constructor(path: MutationPath, message: String?) : super(path, message)
        constructor(path: ExportedSavePath, message: String?) : super(path, message)
        override val saveErrorCode: SaveErrorCode get() = SaveErrorCode.NO_VERSION
    }

    open class OptimisticLockError : SaveException {
        constructor(path: MutationPath, message: String?) : super(path, message)
        constructor(path: ExportedSavePath, message: String?) : super(path, message)
        override val saveErrorCode: SaveErrorCode get() = SaveErrorCode.OPTIMISTIC_LOCK_ERROR
    }

    open class NeitherIdNorKey : SaveException {
        constructor(path: MutationPath, message: String?) : super(path, message)
        constructor(path: ExportedSavePath, message: String?) : super(path, message)
        override val saveErrorCode: SaveErrorCode get() = SaveErrorCode.NEITHER_ID_NOR_KEY
    }

    open class ReversedRemoteAssociation : SaveException {
        constructor(path: MutationPath, message: String?) : super(path, message)
        constructor(path: ExportedSavePath, message: String?) : super(path, message)
        override val saveErrorCode: SaveErrorCode get() = SaveErrorCode.REVERSED_REMOTE_ASSOCIATION
    }

    open class LongRemoteAssociation : SaveException {
        constructor(path: MutationPath, message: String?) : super(path, message)
        constructor(path: ExportedSavePath, message: String?) : super(path, message)
        override val saveErrorCode: SaveErrorCode get() = SaveErrorCode.LONG_REMOTE_ASSOCIATION
    }

    open class FailedRemoteValidation : SaveException {
        constructor(path: MutationPath, message: String?) : super(path, message)
        constructor(path: ExportedSavePath, message: String?) : super(path, message)
        override val saveErrorCode: SaveErrorCode get() = SaveErrorCode.FAILED_REMOTE_VALIDATION
    }

    open class UnstructuredAssociation : SaveException {
        constructor(path: MutationPath, message: String?) : super(path, message)
        constructor(path: ExportedSavePath, message: String?) : super(path, message)
        override val saveErrorCode: SaveErrorCode get() = SaveErrorCode.UNSTRUCTURED_ASSOCIATION
    }

    open class TargetIsNotTransferable : SaveException {
        constructor(path: MutationPath, message: String?) : super(path, message)
        constructor(path: ExportedSavePath, message: String?) : super(path, message)
        override val saveErrorCode: SaveErrorCode get() = SaveErrorCode.TARGET_IS_NOT_TRANSFERABLE
    }

    open class IncompleteProperty : SaveException {
        constructor(path: MutationPath, message: String?) : super(path, message)
        constructor(path: ExportedSavePath, message: String?) : super(path, message)
        override val saveErrorCode: SaveErrorCode get() = SaveErrorCode.INCOMPLETE_PROPERTY
    }

    open class InconsistentMappedId : SaveException {
        private var _prop: ImmutableProp? = null
        open val prop: ImmutableProp get() = _prop!!

        constructor(path: MutationPath, message: String?, prop: ImmutableProp) : super(path, message) {
            _prop = prop
        }

        constructor(path: ExportedSavePath, message: String?, prop: ImmutableProp) : super(path, message) {
            _prop = prop
        }

        override val saveErrorCode: SaveErrorCode get() = SaveErrorCode.INCONSISTENT_MAPPED_ID
    }

    open class NotUnique : SaveException {
        private var _valueMap: Map<String, Any?>? = null
        private var _props: List<ImmutableProp>? = null

        open val valueMap: Map<String, Any?> get() = _valueMap!!
        open val props: List<ImmutableProp> get() = _props!!

        constructor(
            path: MutationPath,
            message: String?,
            props: Set<ImmutableProp>,
            value: Any?
        ) : super(path, message) {
            val data = notUniqueData(props, value)
            _valueMap = data.first
            _props = data.second
        }

        constructor(
            path: ExportedSavePath,
            message: String?,
            props: Set<ImmutableProp>,
            value: Any?
        ) : super(path, message) {
            val data = notUniqueData(props, value)
            _valueMap = data.first
            _props = data.second
        }

        override val saveErrorCode: SaveErrorCode get() = SaveErrorCode.NOT_UNIQUE

        @Suppress("UNCHECKED_CAST")
        fun <T> getValue(prop: TypedProp.Single<*, T>): T =
            getValue(prop.unwrap()) as T

        fun getValue(prop: ImmutableProp): Any? {
            val value = valueMap[prop.name]
            if (value == null && !valueMap.containsKey(prop.name)) {
                throw IllegalArgumentException(
                    "No value of \"${prop.name}\", it must be one of ${valueMap.keys}"
                )
            }
            return value
        }

        fun isMatched(vararg props: TypedProp.Single<*, *>): Boolean =
            isMatched(*props.map { it.unwrap() }.toTypedArray())

        fun isMatched(vararg props: ImmutableProp): Boolean {
            val propNames = linkedSetOf<String>()
            for (prop in props) {
                propNames += prop.name
            }
            return propNames == valueMap.keys
        }
    }

    open class IllegalTargetId : SaveException {
        private var _prop: ImmutableProp? = null
        private var _targetIds: Collection<*>? = null

        open val prop: ImmutableProp? get() = _prop
        open val targetIds: Collection<*> get() = _targetIds!!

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

        override val saveErrorCode: SaveErrorCode get() = SaveErrorCode.ILLEGAL_TARGET_ID
    }

    open class UnloadedFrozenBackReference : SaveException {
        private var _backReferenceProp: ImmutableProp? = null
        open val backReferenceProp: ImmutableProp get() = _backReferenceProp!!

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

        override val saveErrorCode: SaveErrorCode get() = SaveErrorCode.UNLOADED_FROZEN_BACK_REFERENCE
    }
}

private fun notUniqueData(
    props: Set<ImmutableProp>,
    value: Any?
): Pair<Map<String, Any?>, List<ImmutableProp>> {
    if (props.size == 1) {
        val prop = props.first()
        return mapOf(prop.name to value) to listOf(prop)
    }
    if (value !is TupleImplementor) {
        throw IllegalArgumentException(
            "When the size of \"props\" is greater than 1, the value must be an tuple"
        )
    }
    if (props.size != value.size()) {
        throw IllegalArgumentException(
            "When property count is ${props.size}, but the value count is ${value.size()}"
        )
    }
    val map = linkedMapOf<String, Any?>()
    val list = mutableListOf<ImmutableProp>()
    var index = 0
    for (prop in props) {
        map[prop.name] = value.get(index++)
        list += prop
    }
    return map to list
}
