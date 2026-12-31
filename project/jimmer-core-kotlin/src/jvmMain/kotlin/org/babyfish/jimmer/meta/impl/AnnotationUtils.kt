package org.babyfish.jimmer.meta.impl

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ModelException
import java.util.LinkedList

@Suppress("UNCHECKED_CAST")
internal fun Annotation.annotationType(): Class<out Annotation> =
    (this as java.lang.annotation.Annotation).annotationType() as Class<out Annotation>

@Suppress("UNCHECKED_CAST")
internal fun <T> unsafeNull(): T = null as T

internal object AnnotationUtils {

    fun <A : Annotation> getAnnotation(prop: ImmutableProp, annotationType: Class<A>): A? {
        val ctx = AnnotationSearchContext(prop, annotationType)
        for (annotation in prop.annotations) {
            collectAnnotationType(annotation, ctx)
        }
        return ctx.getAnnotation()
    }

    @Suppress("UNCHECKED_CAST")
    private fun <A : Annotation> collectAnnotationType(
        annotation: Annotation,
        ctx: AnnotationSearchContext<A>
    ) {
        val curAnnotationType = annotation.annotationType()
        if (curAnnotationType == ctx.annotationType) {
            ctx.set(annotation as A)
            return
        }
        if (!ctx.push(curAnnotationType)) {
            return
        }
        for (deeperAnnotation in curAnnotationType.annotations) {
            collectAnnotationType(deeperAnnotation, ctx)
        }
        ctx.pop()
    }

    private class AnnotationSearchContext<A : Annotation>(
        private val prop: ImmutableProp,
        val annotationType: Class<A>
    ) {

        private val pathStack = LinkedList<Class<out Annotation>>()

        private var path: ArrayList<Class<out Annotation>>? = null

        private var annotation: A? = null

        fun push(annotationType: Class<out Annotation>): Boolean {
            if (pathStack.contains(annotationType)) {
                return false
            }
            pathStack.push(annotationType)
            return true
        }

        fun pop() {
            pathStack.pop()
        }

        fun getAnnotation(): A? = annotation

        fun set(annotation: A) {
            val existing = this.annotation
            if (existing != null && existing != annotation) {
                throw ModelException(
                    "Illegal property \"$prop\", conflict annotation \"@${annotation.annotationType().name}\", one " +
                        declaredPath(path!!) +
                        " and the other one " +
                        declaredPath(pathStack)
                )
            }
            if (this.annotation == null) {
                path = ArrayList(pathStack)
                this.annotation = annotation
            }
        }

        private fun declaredPath(path: List<Class<out Annotation>>): String {
            if (path.isEmpty()) {
                return "is declared directly"
            }
            return "is declared as nest annotation: $path"
        }
    }
}
