package org.babyfish.jimmer.sql.meta.impl

import org.babyfish.jimmer.impl.util.GenericValidator
import org.babyfish.jimmer.meta.ImmutableType
import org.babyfish.jimmer.meta.ModelException
import org.babyfish.jimmer.meta.impl.Utils
import org.babyfish.jimmer.sql.GeneratedValue
import org.babyfish.jimmer.sql.GenerationType
import org.babyfish.jimmer.sql.meta.GeneratorContext
import org.babyfish.jimmer.sql.meta.IdGenerator
import org.babyfish.jimmer.sql.meta.MetadataStrategy
import org.babyfish.jimmer.sql.meta.UserIdGenerator
import java.lang.reflect.InvocationTargetException

object IdGenerators {

    @JvmStatic
    fun of(
        type: ImmutableType,
        metadataStrategy: MetadataStrategy,
        generatorContext: GeneratorContext
    ): IdGenerator? {
        val idProp = type.idProp!!

        val generatedValue = idProp.getAnnotation(GeneratedValue::class.java) ?: return null

        val generatorType = generatedValue.generatorType.java
        val generatorRef = generatedValue.generatorRef

        var strategy = generatedValue.strategy
        var strategyFromGeneratorType = GenerationType.AUTO
        var strategyFromSequenceName = GenerationType.AUTO

        if (generatorType != UserIdGenerator.None::class.java && generatorRef.isNotEmpty()) {
            throw ModelException(
                "Illegal property \"$idProp\", the " +
                    "`generatorType` and `generatorRef` cannot be specified at same time"
            )
        }
        if (generatorType != UserIdGenerator.None::class.java || generatorRef.isNotEmpty()) {
            strategyFromGeneratorType = GenerationType.USER
        }

        if (generatedValue.sequenceName.isNotEmpty()) {
            strategyFromSequenceName = GenerationType.SEQUENCE
        }

        if (strategy == GenerationType.USER && strategyFromGeneratorType != GenerationType.USER) {
            throw ModelException(
                "Illegal property \"" +
                    idProp +
                    "\", its generator strategy is explicitly specified to \"USER\"," +
                    "but its generator type does not implement " +
                    UserIdGenerator::class.java.name
            )
        }
        if (strategy != GenerationType.AUTO &&
            strategyFromGeneratorType != GenerationType.AUTO &&
            strategy != strategyFromGeneratorType) {
            throw ModelException(
                "Illegal property \"" +
                    idProp +
                    "\", it's decorated by the annotation @" +
                    GeneratedValue::class.java.name +
                    " but that annotation has conflict attributes 'strategy' and 'generatorType'"
            )
        }
        if (strategy != GenerationType.AUTO &&
            strategyFromSequenceName != GenerationType.AUTO &&
            strategy != strategyFromSequenceName) {
            throw ModelException(
                "Illegal property \"" +
                    idProp +
                    "\", it's decorated by the annotation @" +
                    GeneratedValue::class.java.name +
                    " but that annotation has conflict attributes 'strategy' and 'sequenceName'"
            )
        }
        if (strategyFromGeneratorType != GenerationType.AUTO &&
            strategyFromSequenceName != GenerationType.AUTO) {
            throw ModelException(
                "Illegal property \"" +
                    idProp +
                    "\", it's decorated by the annotation @" +
                    GeneratedValue::class.java.name +
                    " but that annotation has conflict attributes 'generatorType' and 'sequenceName'"
            )
        }

        if (strategy == GenerationType.AUTO) {
            strategy = strategyFromGeneratorType
        }
        if (strategy == GenerationType.AUTO) {
            strategy = strategyFromSequenceName
        }
        if (strategy == GenerationType.AUTO) {
            throw ModelException(
                "Illegal property \"" +
                    idProp +
                    "\", it's decorated by the annotation @" +
                    GeneratedValue::class.java.name +
                    " but that annotation does not have any attributes"
            )
        }

        if (strategy == GenerationType.IDENTITY || strategy == GenerationType.SEQUENCE) {
            val returnType = idProp.elementClass
            if (!returnType.isPrimitive && !Number::class.java.isAssignableFrom(returnType)) {
                throw ModelException(
                    "Illegal property \"" +
                        idProp +
                        "\", it's id generation strategy is \"" +
                        strategy +
                        "\", but that the type of id is not numeric"
                )
            }
        } else if (generatorType != UserIdGenerator.None::class.java) {
            GenericValidator(
                idProp,
                GeneratedValue::class.java,
                generatorType,
                UserIdGenerator::class.java
            )
                .expect(0, idProp.genericType)
                .validate()
        }

        var idGenerator: IdGenerator? = null
        if (strategy == GenerationType.USER) {
            var error: String? = null
            var errorCause: Throwable? = null
            if (generatorRef.isNotEmpty()) {
                try {
                    idGenerator = generatorContext.getUserIdGenerator(generatorRef)
                } catch (ex: Exception) {
                    error = "cannot get id generator named \"$generatorRef\" from IOC framework"
                    errorCause = if (ex is InvocationTargetException) ex.targetException else ex
                }
                GenericValidator(
                    idProp,
                    GeneratedValue::class.java,
                    idGenerator!!.javaClass,
                    UserIdGenerator::class.java
                )
                    .expect(0, idProp.genericType)
                    .validate()
            } else {
                try {
                    idGenerator = generatorContext.getUserIdGenerator(generatorType)
                } catch (ex: Exception) {
                    error = "cannot create the instance of \"${generatorType.name}\""
                    errorCause = if (ex is InvocationTargetException) ex.targetException else ex
                }
            }
            if (error != null) {
                throw ModelException(
                    "Illegal property \"$idProp\" with the annotation @GeneratedValue, $error",
                    errorCause
                )
            }
        } else if (strategy == GenerationType.IDENTITY) {
            idGenerator = IdentityIdGenerator
        } else if (strategy == GenerationType.SEQUENCE) {
            val sequenceName = generatedValue.sequenceName
            idGenerator = SequenceIdGenerator(
                if (sequenceName.isEmpty()) {
                    metadataStrategy.namingStrategy.sequenceName(idProp.declaringType)
                } else {
                    Utils.resolveMetaString(sequenceName, metadataStrategy.metaStringResolver)
                }
            )
        }
        return idGenerator
    }
}
