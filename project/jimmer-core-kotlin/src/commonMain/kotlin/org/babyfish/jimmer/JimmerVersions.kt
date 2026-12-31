package org.babyfish.jimmer

fun JimmerVersion.asString(): String = "$major.$minor.$patch"

fun currentVersion(): String = JimmerVersion.asString()

fun generationVersion(): String = platformGenerationVersion()

fun isCurrentVersion(version: String): Boolean = version == currentVersion()

fun compareVersion(a: String, b: String): Int {
    val arr1 = a.split('.')
    val arr2 = b.split('.')
    val cmp1 = arr1[0].toInt() - arr2[0].toInt()
    if (cmp1 != 0) {
        return cmp1
    }
    val cmp2 = arr1[1].toInt() - arr2[1].toInt()
    if (cmp2 != 0) {
        return cmp2
    }
    return arr1[2].toInt() - arr2[2].toInt()
}

internal expect fun platformGenerationVersion(): String
