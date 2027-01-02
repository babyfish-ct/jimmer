@file:OptIn(kotlin.uuid.ExperimentalUuidApi::class)

package org.babyfish.jimmer.compat

actual typealias PlatformUuid = kotlin.uuid.Uuid

actual fun randomUuid(): PlatformUuid = kotlin.uuid.Uuid.random()
