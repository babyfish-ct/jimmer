package org.babyfish.jimmer.sql.guard

import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

class CommonSourceGuardrailTest {

    @Test
    fun commonMainMustNotImportJvmOnlyPackages() {
        val roots = listOf(
            File("src/commonMain/kotlin"),
            File("../jimmer-core-kotlin/src/commonMain/kotlin")
        )
        val violations = mutableListOf<String>()
        val forbidden = listOf(
            "import java.",
            "import javax.",
            "import kotlin.jvm.JvmSuppressWildcards",
            "import sun."
        )
        for (root in roots) {
            if (!root.exists()) continue
            root.walkTopDown()
                .filter { it.isFile && it.extension == "kt" }
                .forEach { file ->
                    file.readLines().forEachIndexed { lineNo, line ->
                        val trimmed = line.trim()
                        if (forbidden.any { trimmed.startsWith(it) }) {
                            violations += "${file.path}:${lineNo + 1}: $trimmed"
                        }
                    }
                }
        }
        assertTrue(violations.isEmpty(), "JVM-only imports found in commonMain:\n${violations.joinToString("\n")}")
    }
}
