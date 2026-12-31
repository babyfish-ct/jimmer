package org.babyfish.jimmer.ksp

import com.google.devtools.ksp.processing.Resolver
import com.google.devtools.ksp.processing.SymbolProcessor
import com.google.devtools.ksp.processing.SymbolProcessorEnvironment
import com.google.devtools.ksp.symbol.KSAnnotated
import com.google.devtools.ksp.symbol.KSClassDeclaration
import org.babyfish.jimmer.client.EnableImplicitApi
import org.babyfish.jimmer.dto.compiler.DtoAstException
import org.babyfish.jimmer.dto.compiler.DtoBundleLoader
import org.babyfish.jimmer.dto.compiler.DtoModifier
import org.babyfish.jimmer.dto.compiler.DtoUtils
import org.babyfish.jimmer.ksp.client.ClientProcessor
import org.babyfish.jimmer.ksp.client.ExportDocProcessor
import org.babyfish.jimmer.ksp.dto.DtoException
import org.babyfish.jimmer.ksp.dto.DtoProcessor
import org.babyfish.jimmer.ksp.error.ErrorProcessor
import org.babyfish.jimmer.ksp.immutable.ImmutableProcessor
import org.babyfish.jimmer.ksp.transactional.TxProcessor
import org.babyfish.jimmer.ksp.tuple.TypedTupleProcessor
import java.util.regex.Pattern

class JimmerProcessor(
    private val environment: SymbolProcessorEnvironment
) : SymbolProcessor {

    private val isModuleRequired: Boolean =
        environment.options["jimmer.immutable.isModuleRequired"]?.trim() == "true"

    private val dtoDirs: Collection<String> =
        dtoDir("jimmer.dto.dirs", false) ?: DEFAULT_MAIN_DTO_DIRS

    private val dtoTestDirs: Collection<String> =
        dtoDir("jimmer.dto.testDirs", true) ?: DEFAULT_TEST_DTO_DIRS

    private val dtoBundleEnabled: Boolean =
        DtoBundleLoader.isEnabled(environment.options)

    private val defaultNullableInputModifier: DtoModifier =
        environment.options["jimmer.dto.defaultNullableInputModifier"]?.takeIf { it.isNotEmpty() }?.let {
            when (it) {
                "fixed" -> DtoModifier.FIXED
                "static" -> DtoModifier.STATIC
                "dynamic" -> DtoModifier.DYNAMIC
                "fuzzy" -> DtoModifier.FUZZY
                else -> throw IllegalArgumentException(
                    "The apt options `jimmer.dto.defaultNullableInputModifier` can only be " +
                        "\"fixed\", \"static\", \"dynamic\" or \"fuzzy\""
                )
            }
        } ?: DtoModifier.STATIC

    private val checkedException: Boolean =
        environment.options["jimmer.client.checkedException"]?.trim() == "true"

    private val dtoMutable: Boolean =
        environment.options["jimmer.dto.mutable"]?.trim() == "true"

    private val excludedUserAnnotationPrefixes: List<String> =
        environment.options["jimmer.excludedUserAnnotationPrefixes"]?.trim()?.let {
            SEPARATOR.split(it).toList()
        } ?: emptyList()

    private var serverGenerated = false

    private var explicitClientApi: Boolean? = null

    private var tupleGenerated = false

    private var delayedTupleTypeNames : Collection<String>? = null

    private var clientGenerated = false

    private var delayedClientTypeNames: Collection<String>? = null

    override fun process(resolver: Resolver): List<KSAnnotated> {
        return try {
            val ctx = Context(resolver, environment)
            if (explicitClientApi === null) {
                explicitClientApi = resolver.getAllFiles().any { file ->
                    file.declarations.any {
                        it is KSClassDeclaration &&
                            ctx.include(it) &&
                            it.annotation(EnableImplicitApi::class) !== null
                    }
                }
            }
            val processedDeclarations = mutableListOf<KSClassDeclaration>()
            if (!serverGenerated) {
                processedDeclarations += ImmutableProcessor(ctx, isModuleRequired, excludedUserAnnotationPrefixes).process()
                val errorGenerated = ErrorProcessor(ctx, checkedException).process()
                val dtoGenerated = if (ctx.isJvmTarget || ctx.isNativeTarget) {
                    DtoProcessor(
                        ctx,
                        dtoMutable,
                        if (resolver.getAllFiles().toList().isNotEmpty() && isTest(ctx.resolver.getAllFiles().first().filePath)) {
                            dtoTestDirs
                        } else {
                            dtoDirs
                        },
                        dtoBundleEnabled,
                        defaultNullableInputModifier
                    ).process()
                } else {
                    false
                }
                if (ctx.isJvmTarget) {
                    TxProcessor(ctx).process()
                    ExportDocProcessor(ctx).process()
                }
                serverGenerated = true
                if (processedDeclarations.isNotEmpty() || errorGenerated || dtoGenerated) {
                    delayedClientTypeNames = resolver.getAllFiles().flatMap { file ->
                        file.declarations.filterIsInstance<KSClassDeclaration>().map { it.fullName }
                    }.toList()
                    return processedDeclarations
                }
            }
            if (!tupleGenerated) {
                tupleGenerated = true
                if (ctx.isJvmTarget) {
                    val processedTupleDeclarations = TypedTupleProcessor(ctx, delayedTupleTypeNames).process()
                    if (processedTupleDeclarations.isNotEmpty()) {
                        return processedTupleDeclarations
                    }
                }
            }
            if (tupleGenerated && !clientGenerated && !ctx.isBuddyIgnoreResourceGeneration && ctx.isJvmTarget) {
                clientGenerated = true
                ClientProcessor(
                    ctx,
                    explicitClientApi ?: error("Internal bug: explicitClientApi not resolved"),
                    delayedClientTypeNames
                ).process()
                delayedClientTypeNames = null
            }
            return processedDeclarations
        } catch (ex: MetaException) {
            environment.logger.error(ex.message!!, ex.declaration)
            emptyList()
        } catch (ex: DtoAstException) {
            environment.logger.error(ex.message!!)
            emptyList()
        } catch (ex: DtoException) {
            environment.logger.error(ex.message!!)
            emptyList()
        }
    }

    private fun dtoDir(configurationName: String, isTest: Boolean): Collection<String>? =
        environment.options[configurationName]
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?.let { text ->
                DtoUtils.splitDtoDirs(text)
                    .onEach { dir ->
                        if (!SourceLayout.isAllowedSourceSetDir(dir, isTest)) {
                            throw GeneratorException(
                                "Illegal KSP configuration \"" +
                                        configurationName +
                                        "\", it contains an illegal path \"" +
                                        dir +
                                        "\" which is not under a " +
                                        (if (isTest) "test" else "main") +
                                        " KMP source set (for example \"src/commonMain/\", " +
                                        "\"src/jvmMain/\", \"src/commonTest/\" or \"src/jvmTest/\")"
                            )
                        }
                    }
            }
            ?.let { DtoUtils.standardDtoDirs(it) }

    companion object {

        private val DEFAULT_MAIN_DTO_DIRS = listOf(
            "src/main/dto",
            "src/commonMain/dto",
            "src/jvmMain/dto",
            "src/nativeMain/dto"
        )

        private val DEFAULT_TEST_DTO_DIRS = listOf(
            "src/test/dto",
            "src/commonTest/dto",
            "src/jvmTest/dto",
            "src/nativeTest/dto"
        )

        private fun isTest(path: String): Boolean = SourceLayout.isTestPath(path)

        val SEPARATOR = Pattern.compile("\\s+|\\s*[,;]\\s*")
    }
}
