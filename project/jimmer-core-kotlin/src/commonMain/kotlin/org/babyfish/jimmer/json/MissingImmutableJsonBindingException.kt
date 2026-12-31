package org.babyfish.jimmer.json

open class MissingImmutableJsonBindingException : RuntimeException(
    "The JSON mapper has no binding for Jimmer immutable objects. " +
        "For Jackson, register ImmutableModuleV2 or ImmutableModuleV3 with the ObjectMapper."
)
