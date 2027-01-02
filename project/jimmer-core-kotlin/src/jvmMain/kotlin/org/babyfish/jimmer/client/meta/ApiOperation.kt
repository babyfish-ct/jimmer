package org.babyfish.jimmer.client.meta

import java.util.Collections

interface ApiOperation {

    val name: String

    val groups: List<String>?

    val parameters: List<ApiParameter>

    val returnType: TypeRef?

    val exceptionTypes: List<TypeRef>

    val doc: Doc?

    companion object {
        @JvmField
        val AUTO_OPERATION_ANNOTATIONS: List<String> = Collections.unmodifiableList(
            listOf(
                "org.springframework.web.bind.annotation.RequestMapping",
                "org.springframework.web.bind.annotation.GetMapping",
                "org.springframework.web.bind.annotation.PostMapping",
                "org.springframework.web.bind.annotation.PutMapping",
                "org.springframework.web.bind.annotation.DeleteMapping",
                "org.springframework.web.bind.annotation.PatchMapping"
            )
        )
    }
}
