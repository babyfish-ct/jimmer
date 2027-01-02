package org.babyfish.jimmer.ksp

/**
 * Source-set path rules shared by JVM projects (`src/main`, `src/test`) and
 * Kotlin Multiplatform projects (`src/commonMain`, `src/jvmMain`,
 * `src/nativeMain`, `src/commonTest`, ...).
 */
internal object SourceLayout {

    private val SOURCE_SET_REGEX = Regex("(?:^|/)src/([^/]+)/")

    private val SOURCE_DIR_REGEX = Regex("^src/([^/]+)(?:/|$)")

    fun isTestPath(path: String): Boolean {
        val normalized = path.replace('\\', '/')
        val sourceSet = SOURCE_SET_REGEX.find(normalized)?.groupValues?.get(1) ?: return false
        return isTestSourceSet(sourceSet)
    }

    fun isAllowedSourceSetDir(dir: String, isTest: Boolean): Boolean {
        val normalized = dir.replace('\\', '/').trimStart('/')
        val sourceSet = SOURCE_DIR_REGEX.find(normalized)?.groupValues?.get(1) ?: return false
        return if (isTest) isTestSourceSet(sourceSet) else isMainSourceSet(sourceSet)
    }

    private fun isMainSourceSet(name: String): Boolean =
        name == "main" || name.endsWith("Main")

    private fun isTestSourceSet(name: String): Boolean =
        name == "test" || name.endsWith("Test")
}
