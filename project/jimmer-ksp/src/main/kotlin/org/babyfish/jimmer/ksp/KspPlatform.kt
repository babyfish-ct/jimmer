package org.babyfish.jimmer.ksp

import com.google.devtools.ksp.processing.JvmPlatformInfo
import com.google.devtools.ksp.processing.NativePlatformInfo
import com.google.devtools.ksp.processing.PlatformInfo

internal object KspPlatform {

    /**
     * True for JVM (including the JVM target of a Kotlin Multiplatform project)
     * and for legacy KSP harnesses that do not report platform information.
     */
    fun isJvmTarget(platforms: List<PlatformInfo>): Boolean =
        platforms.isEmpty() || platforms.all {
            it is JvmPlatformInfo || it.platformName.equals("JVM", ignoreCase = true)
        }

    fun isNativeTarget(platforms: List<PlatformInfo>): Boolean =
        platforms.any { it is NativePlatformInfo || it.platformName.equals("Native", ignoreCase = true) }
}
