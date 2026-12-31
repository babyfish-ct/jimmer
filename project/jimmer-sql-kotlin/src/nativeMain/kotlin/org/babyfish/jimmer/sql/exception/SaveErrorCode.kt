package org.babyfish.jimmer.sql.exception

import org.babyfish.jimmer.error.ErrorFamily
import org.babyfish.jimmer.error.ErrorField
import org.babyfish.jimmer.error.ErrorFields
import org.babyfish.jimmer.sql.runtime.ExportedSavePath

@ErrorFamily
@ErrorField(name = "exportedPath", type = ExportedSavePath::class)
enum class SaveErrorCode {

    READONLY_MIDDLE_TABLE,
    NULL_TARGET,
    CANNOT_DISSOCIATE_TARGETS,
    NO_ID_GENERATOR,
    ILLEGAL_ID_GENERATOR,
    ILLEGAL_GENERATED_ID,
    ILLEGAL_INTERCEPTOR_BEHAVIOR,
    EMPTY_OBJECT,
    NO_KEY_PROPS,
    NO_KEY_PROP,
    NO_NON_ID_PROPS,
    NO_VERSION,
    OPTIMISTIC_LOCK_ERROR,
    ALREADY_EXISTS,
    NEITHER_ID_NOR_KEY,
    REVERSED_REMOTE_ASSOCIATION,
    LONG_REMOTE_ASSOCIATION,
    FAILED_REMOTE_VALIDATION,
    UNSTRUCTURED_ASSOCIATION,
    TARGET_IS_NOT_TRANSFERABLE,
    INCOMPLETE_PROPERTY,

    @ErrorField(name = "prop", type = String::class)
    INCONSISTENT_MAPPED_ID,

    @ErrorFields(
        value = [
            ErrorField(name = "props", type = String::class, list = true),
            ErrorField(name = "values", type = Any::class, list = true)
        ]
    )
    NOT_UNIQUE,

    @ErrorFields(
        value = [
            ErrorField(name = "prop", type = String::class),
            ErrorField(name = "targetId", type = Any::class)
        ]
    )
    ILLEGAL_TARGET_ID,

    @ErrorField(name = "backReferenceProp", type = String::class)
    UNLOADED_FROZEN_BACK_REFERENCE;

    companion object {
        @Deprecated("Will be removed in `1.0.0`")
        val ILLEGAL_VERSION: SaveErrorCode = OPTIMISTIC_LOCK_ERROR
    }
}
