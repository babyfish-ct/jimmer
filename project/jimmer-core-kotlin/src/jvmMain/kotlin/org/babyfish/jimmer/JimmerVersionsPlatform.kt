package org.babyfish.jimmer

import java.io.InputStreamReader
import java.util.regex.Pattern

private const val RESOURCE = "/META-INF/jimmer/code_generation"

private val PATTERN = Pattern.compile("""\d+\.\d+\.\d+""")

internal actual fun platformGenerationVersion(): String =
    (
        JimmerVersion::class.java.getResourceAsStream(RESOURCE)
            ?: error("There is no resource file \"$RESOURCE\"")
        ).use { out ->
        InputStreamReader(out).use { reader ->
            reader.readText().trim().also {
                if (!PATTERN.matcher(it).matches()) {
                    throw IllegalArgumentException(
                        "Illegal version text \"$it\" from the resource \"$RESOURCE\""
                    )
                }
            }
        }
    }
