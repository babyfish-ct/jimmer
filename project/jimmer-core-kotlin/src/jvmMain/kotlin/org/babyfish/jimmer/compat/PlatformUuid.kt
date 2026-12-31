package org.babyfish.jimmer.compat

actual typealias PlatformUuid = java.util.UUID

actual fun randomUuid(): PlatformUuid = java.util.UUID.randomUUID()
