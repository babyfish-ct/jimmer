package org.babyfish.jimmer.ksp.util

import java.io.File

fun guessResourceFile(file: File?, name: String): File? =
    guessResourceDir(file)?.let { File(it, name) }

private fun guessResourceDir(file: File?): File? {
    return tryGetResourceDir(file) ?: guessResourceDir(file?.parentFile ?: return null)
}

private fun tryGetResourceDir(file: File?): File? {
    if (file == null) {
        return null
    }
    val parent = file.parentFile ?: return null
    val jimmerDir = File(File(File(parent, "resources"), "META-INF"), "jimmer")
    return jimmerDir.takeIf(File::isDirectory)
}
