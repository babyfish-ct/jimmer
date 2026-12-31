package org.babyfish.jimmer.error

import kotlin.test.Test
import kotlin.test.assertNotNull

@ErrorField(name = "name", type = String::class, list = true, nullable = true, doc = "documented")
private class ErrorFieldSample

@ErrorFields(
    value = [
        ErrorField(name = "id", type = Long::class),
        ErrorField(name = "props", type = String::class, list = true)
    ]
)
private class ErrorFieldsSample

class ErrorFieldAnnotationTest {

    @Test
    fun testAnnotationShape() {
        assertNotNull(ErrorFieldSample::class)
        assertNotNull(ErrorFieldsSample::class)
        assertNotNull(ErrorField::class)
        assertNotNull(ErrorFields::class)
    }
}
