package org.babyfish.jimmer.meta

import org.babyfish.jimmer.compareVersion
import org.babyfish.jimmer.generationVersion

object GeneratorVersionChecker {

    @JvmStatic
    fun checkGeneratorVersion(jimmerVersion: String, typeName: String?, generatorName: String) {
        if (compareVersion(jimmerVersion, generationVersion()) < 0) {
            throw IllegalStateException(
                "The version of the " + generatorName + " for handling type \"" +
                    typeName +
                    "\" is \"" +
                    jimmerVersion +
                    "\", it cannot be less than \"" +
                    generationVersion() +
                    "\" which is the last code generation version of jimmer"
            )
        }
    }
}
