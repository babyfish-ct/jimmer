package org.babyfish.jimmer.impl.validation

import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.PropId
import org.babyfish.jimmer.meta.impl.annotationType
import java.lang.reflect.Constructor
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method
import java.util.Collections
import java.util.LinkedHashSet
import java.util.ResourceBundle
import java.util.regex.Pattern
import javax.validation.Constraint
import javax.validation.ConstraintValidator
import javax.validation.ValidationException

open class Validator<T>(
    annotationType: Class<out Annotation>,
    message: String,
    type: Class<*>,
    propId: PropId?
) {

    private val message: String

    private val javaxConstraintValidators: List<ConstraintValidator<*, T>>

    private val jakartaConstraintValidators: List<JakartaConstraintValidatorDelegate<T>>

    init {
        val prop: ImmutableProp? =
            if (propId != null) ImmutableType.get(type).getProp(propId) else null

        @Suppress("UNCHECKED_CAST")
        val annotationClass = annotationType as Class<Annotation>
        val annotation: Annotation? =
            if (prop != null) getAnnotation(prop, annotationClass) else getAnnotation(type, annotationClass)

        var resolvedMessage = message
        if (resolvedMessage.isEmpty()) {
            resolvedMessage = tryGetDefaultMessage(annotation)
        }

        this.message = if (!resolvedMessage.isEmpty()) {
            translateMessage(resolvedMessage)
        } else if (prop != null) {
            "'" +
                type.name +
                '.' +
                prop.name +
                "' does not match the validation rule of @" + annotationType.name
        } else {
            "'" +
                type.name +
                "' does not match the validation rule of @" + annotationType.name
        }

        val javaxConstraint = annotationType.getAnnotation(Constraint::class.java)
        if (javaxConstraint != null) {
            val validators = ArrayList<ConstraintValidator<*, T>>()
            this.javaxConstraintValidators = validators
            this.jakartaConstraintValidators = Collections.emptyList()
            for (validatorType in LinkedHashSet(javaxConstraint.validatedBy.map { it.java })) {
                val constraintValidator: ConstraintValidator<*, T> = try {
                    validatorType.getConstructor().newInstance() as ConstraintValidator<*, T>
                } catch (ex: InstantiationException) {
                    throw IllegalArgumentException(
                        "Cannot create constraint validator instance of \"" +
                            validatorType.name +
                            "\" declared by the annotation \"@" +
                            annotationType.name +
                            "\"",
                        ex
                    )
                } catch (ex: IllegalAccessException) {
                    throw IllegalArgumentException(
                        "Cannot create constraint validator instance of \"" +
                            validatorType.name +
                            "\" declared by the annotation \"@" +
                            annotationType.name +
                            "\"",
                        ex
                    )
                } catch (ex: NoSuchMethodException) {
                    throw IllegalArgumentException(
                        "Cannot create constraint validator instance of \"" +
                            validatorType.name +
                            "\" declared by the annotation \"@" +
                            annotationType.name +
                            "\"",
                        ex
                    )
                } catch (ex: InvocationTargetException) {
                    throw IllegalArgumentException(
                        "Cannot create constraint validator instance of \"" +
                            validatorType.name +
                            "\" declared by the annotation \"@" +
                            annotationType.name +
                            "\"",
                        ex.targetException
                    )
                }
                @Suppress("UNCHECKED_CAST")
                (constraintValidator as ConstraintValidator<Annotation, *>).initialize(annotation)
                validators.add(constraintValidator)
            }
        } else {
            val jakartaConstraintClass = try {
                Class.forName(JAKARTA_CONSTRAINT_FULL_NAME).asSubclass(Annotation::class.java)
            } catch (ex: ClassNotFoundException) {
                throw IllegalStateException(
                    "jakarta.validation API is required at runtime for Jakarta Bean Validation constraints. " +
                        "Add jakarta.validation:jakarta.validation-api (and an implementation such as " +
                        "Hibernate Validator) to the classpath.",
                    ex
                )
            }
            val jakartaConstraintMeta: Annotation? =
                getAnnotation(annotationType, jakartaConstraintClass)
            if (jakartaConstraintMeta == null) {
                throw NullPointerException(
                    "Annotation type \"" + annotationType.name + "\" must be meta-annotated with " +
                        "javax.validation.Constraint or jakarta.validation.Constraint"
                )
            }
            this.javaxConstraintValidators = Collections.emptyList()
            val validators = ArrayList<JakartaConstraintValidatorDelegate<T>>()
            this.jakartaConstraintValidators = validators
            try {
                val validatedByMethod = jakartaConstraintClass.getMethod("validatedBy")
                val validatedBy = validatedByMethod.invoke(jakartaConstraintMeta) as Array<Class<*>>

                for (validatorType in LinkedHashSet(validatedBy.asList())) {
                    val constraintValidator: Any = validatorType.getConstructor().newInstance()
                    val initialize =
                        findInitializeMethod(validatorType, annotation!!.annotationType())
                    initialize.invoke(constraintValidator, annotation)
                    validators.add(JakartaConstraintValidatorDelegate(constraintValidator))
                }
            } catch (ex: InvocationTargetException) {
                val cause = ex.targetException
                if (cause is RuntimeException) {
                    throw cause
                }
            } catch (ex: ReflectiveOperationException) {
                throw IllegalStateException(
                    "jakarta.validation API is required at runtime for Jakarta Bean Validation constraints. " +
                        "Add jakarta.validation:jakarta.validation-api (and an implementation such as " +
                        "Hibernate Validator) to the classpath.",
                    ex
                )
            }
        }
    }

    open fun validate(value: T?) {
        for (constraintValidator in javaxConstraintValidators) {
            if (!constraintValidator.isValid(value, null)) {
                throw ValidationException(message)
            }
        }
        for (delegate in jakartaConstraintValidators) {
            try {
                if (!delegate.isValid(value)) {
                    throwJakartaValidationException(message)
                }
            } catch (ex: InvocationTargetException) {
                val cause = ex.cause
                if (cause is RuntimeException) {
                    throw cause
                }
                throw IllegalStateException(cause)
            } catch (ex: IllegalAccessException) {
                throw IllegalStateException(ex)
            }
        }
    }

    private fun getAnnotation(annotated: Any, annotationClass: Class<*>): Annotation? {
        val method = annotated.javaClass.getMethod("getAnnotation", Class::class.java)
        return try {
            method.invoke(annotated, annotationClass) as Annotation?
        } catch (ex: InvocationTargetException) {
            throw ex.targetException
        }
    }

    private class JakartaConstraintValidatorDelegate<T> @Throws(ReflectiveOperationException::class) constructor(
        private val delegate: Any
    ) {

        private val isValidMethod: Method

        init {
            val ctxClass = Class.forName("jakarta.validation.ConstraintValidatorContext")
            isValidMethod = delegate.javaClass.getMethod("isValid", Any::class.java, ctxClass)
        }

        @Throws(InvocationTargetException::class, IllegalAccessException::class)
        fun isValid(value: T?): Boolean =
            isValidMethod.invoke(delegate, value, null) as Boolean
    }

    companion object {

        const val JAKARTA_CONSTRAINT_FULL_NAME = "jakarta.validation.Constraint"

        const val JAKARTA_VALIDATION_EXCEPTION_CLASS_NAME = "jakarta.validation.ValidationException"

        private val I18N_PATTERN = Pattern.compile("\\{[^}]+}")

        private var BUNDLE: ResourceBundle? = null

        @Throws(NoSuchMethodException::class)
        private fun findInitializeMethod(
            validatorType: Class<*>,
            annotationClass: Class<*>
        ): Method {
            for (method in validatorType.methods) {
                if ("initialize" != method.name || method.parameterCount != 1) {
                    continue
                }
                val param = method.parameterTypes[0]
                if (param.isAssignableFrom(annotationClass)) {
                    return method
                }
            }
            throw NoSuchMethodException(
                "No initialize(" + annotationClass.name + ") on " + validatorType.name
            )
        }

        private fun throwJakartaValidationException(message: String) {
            try {
                val exClass = Class.forName(JAKARTA_VALIDATION_EXCEPTION_CLASS_NAME)
                val ctor: Constructor<*> = exClass.getConstructor(String::class.java)
                throw ctor.newInstance(message) as RuntimeException
            } catch (e: ClassNotFoundException) {
                throw IllegalStateException(
                    "jakarta.validation API is required at runtime for Jakarta Bean Validation constraints.",
                    e
                )
            } catch (e: ReflectiveOperationException) {
                throw AssertionError(e)
            }
        }

        private fun tryGetDefaultMessage(annotation: Annotation?): String {
            val method: Method = try {
                annotation!!.annotationType().getMethod("message")
            } catch (ex: NoSuchMethodException) {
                return ""
            }
            if (method.returnType != String::class.java) {
                return ""
            }
            return try {
                method.invoke(annotation) as String
            } catch (ex: IllegalAccessException) {
                throw AssertionError("Internal bug", ex)
            } catch (ex: InvocationTargetException) {
                throw AssertionError("Internal bug", ex)
            }
        }

        private fun translateMessage(message: String): String {
            val builder = StringBuilder()
            val matcher = I18N_PATTERN.matcher(message)
            var pos = 0
            while (matcher.find()) {
                if (matcher.start() != pos) {
                    builder.append(message.substring(pos, matcher.start()))
                }
                builder.append(
                    bundle().getString(
                        message.substring(matcher.start() + 1, matcher.end() - 1)
                    )
                )
                pos = matcher.end()
            }
            if (pos == 0) {
                return message
            } else if (pos != message.length) {
                builder.append(message.substring(pos))
            }
            return builder.toString()
        }

        private fun bundle(): ResourceBundle {
            val cached = BUNDLE
            if (cached != null) {
                return cached
            }
            val bundle = ResourceBundle.getBundle("ValidationMessages")
            BUNDLE = bundle
            return bundle
        }
    }
}
