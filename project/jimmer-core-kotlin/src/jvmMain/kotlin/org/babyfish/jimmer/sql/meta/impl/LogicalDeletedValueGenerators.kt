package org.babyfish.jimmer.sql.meta.impl

import org.babyfish.jimmer.impl.util.GenericValidator
import org.babyfish.jimmer.meta.LogicalDeletedInfo
import org.babyfish.jimmer.meta.ModelException
import org.babyfish.jimmer.sql.LogicalDeleted
import org.babyfish.jimmer.sql.meta.GeneratorContext
import org.babyfish.jimmer.sql.meta.LogicalDeletedValueGenerator

open class LogicalDeletedValueGenerators {

    companion object {

        @JvmStatic
        fun of(
            logicalDeletedInfo: LogicalDeletedInfo?,
            generatorContext: GeneratorContext
        ): LogicalDeletedValueGenerator<*>? {
            val info = logicalDeletedInfo ?: return null
            val generatorType = info.generatorType
            if (generatorType != null) {
                try {
                    return generatorContext.getLogicalDeletedValueGenerator(generatorType)
                } catch (e: Exception) {
                    throw ModelException(
                        "Cannot instance of \"" +
                            generatorType.name +
                            "\" required by \"" +
                            info.prop +
                            "\""
                    )
                }
            }
            val generatorRef = info.generatorRef
            if (generatorRef != null) {
                var generator: LogicalDeletedValueGenerator<*>
                try {
                    generator = generatorContext.getLogicalDeletedValueGenerator(generatorRef)
                } catch (e: Exception) {
                    throw ModelException(
                        "Cannot instance of \"" +
                            info.generatorType!!.name +
                            "\" required by \"" +
                            info.prop +
                            "\""
                    )
                }
                GenericValidator(
                    info.prop,
                    LogicalDeleted::class.java,
                    generator.javaClass,
                    LogicalDeletedValueGenerator::class.java
                )
                    .expect(0, info.prop.returnClass)
                    .validate()
                return generator
            }
            return object : LogicalDeletedValueGenerator<Any?> {
                override fun generate(): Any? = info.generateValue()
            }
        }
    }
}
