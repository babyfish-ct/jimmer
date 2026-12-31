package org.babyfish.jimmer.sql.fetcher.compiler

import org.antlr.v4.runtime.ANTLRInputStream
import org.antlr.v4.runtime.BaseErrorListener
import org.antlr.v4.runtime.CommonTokenStream
import org.antlr.v4.runtime.RecognitionException
import org.antlr.v4.runtime.Recognizer
import org.antlr.v4.runtime.Token
import org.babyfish.jimmer.meta.ImmutableProp
import org.babyfish.jimmer.meta.TargetLevel
import org.babyfish.jimmer.sql.Entity
import org.babyfish.jimmer.sql.fetcher.FieldConfig
import org.babyfish.jimmer.sql.fetcher.Fetcher
import org.babyfish.jimmer.sql.fetcher.FetcherLexer
import org.babyfish.jimmer.sql.fetcher.FetcherParser
import org.babyfish.jimmer.sql.fetcher.ListFieldConfig
import org.babyfish.jimmer.sql.fetcher.RecursiveFieldConfig
import org.babyfish.jimmer.sql.fetcher.impl.FetcherImpl
import org.babyfish.jimmer.sql.fetcher.impl.FetcherImplementor
import java.util.Objects
import java.util.function.Consumer

class FetcherCompiler private constructor() {

    private class ErrorListenerImpl : BaseErrorListener() {

        override fun syntaxError(
            recognizer: Recognizer<*, *>?,
            offendingSymbol: Any?,
            line: Int,
            charPositionInLine: Int,
            msg: String?,
            e: RecognitionException?
        ) {
            throw FetcherCompileException(
                msg,
                e,
                line,
                charPositionInLine
            )
        }
    }

    companion object {

        private val JAVA_CODE_VALUE = Any()

        @JvmStatic
        fun compile(code: String?): Fetcher<*> =
            compile(code, null, null)

        @JvmStatic
        fun compile(code: String?, classLoader: ClassLoader?): Fetcher<*> =
            compile(code, classLoader, null)

        @Suppress("UNCHECKED_CAST")
        @JvmStatic
        fun <T> compile(code: String?, type: Class<T>?): Fetcher<T> =
            compile(
                code,
                null,
                Objects.requireNonNull(type, "The argument `type` cannot be null") as Class<*>
            ) as Fetcher<T>

        @Suppress("UNCHECKED_CAST")
        private fun compile(
            code: String?,
            classLoader: ClassLoader?,
            type: Class<*>?
        ): Fetcher<*> {
            val lexer = FetcherLexer(
                ANTLRInputStream(code)
            )
            lexer.removeErrorListeners()
            lexer.addErrorListener(ErrorListenerImpl())
            val parser = FetcherParser(
                CommonTokenStream(lexer)
            )
            parser.removeErrorListeners()
            parser.addErrorListener(ErrorListenerImpl())

            val ctx = parser.fetcher()
            var fetcher: FetcherImplementor<*> = FetcherImpl<Any?>(
                type(ctx, classLoader, type) as Class<Any?>
            )
            fetcher = addFields(fetcher, ctx.body)
            return fetcher
        }

        private fun type(
            ctx: FetcherParser.FetcherContext,
            classLoader: ClassLoader?,
            type: Class<*>?
        ): Class<*> {
            val ctxType = ctx.type
            if (ctxType == null) {
                if (type == null) {
                    throw FetcherCompileException(
                        "The argument `type` must be specified for fetcher code without javaType name prefix",
                        ctx.start.line,
                        ctx.start.charPositionInLine
                    )
                }
                if (!type.isInterface || !type.isAnnotationPresent(Entity::class.java)) {
                    throw IllegalArgumentException(
                        "The argument `type` is \"" +
                            type.name +
                            "\" which is not entity java type"
                    )
                }
                return type
            }
            val parts: List<Token> = ctxType.parts
            val typeName = parts.joinToString(".") { it.text }

            val javaType: Class<*>
            if (type != null && typeName == type.name) {
                javaType = type
            } else {
                try {
                    javaType = if (classLoader != null) {
                        Class.forName(typeName, true, classLoader)
                    } else {
                        Class.forName(typeName)
                    }
                } catch (ex: ClassNotFoundException) {
                    throw FetcherCompileException(
                        "There is no javaType \"" +
                            typeName +
                            "\"",
                        ex,
                        parts[0].line,
                        parts[0].charPositionInLine
                    )
                }
                if (type != null && !type.isAssignableFrom(javaType)) {
                    throw FetcherCompileException(
                        "The fetcher whose javaType is \"" +
                            typeName +
                            "\" cannot be convert to the fetcher whose javaType is \"" +
                            type.name +
                            "\"",
                        parts[0].line,
                        parts[1].charPositionInLine
                    )
                }
            }
            if (!javaType.isInterface || !javaType.isAnnotationPresent(Entity::class.java)) {
                throw FetcherCompileException(
                    "The \"" +
                        typeName +
                        "\" is not entity java type",
                    parts[0].line,
                    parts[0].charPositionInLine
                )
            }
            return javaType
        }

        private fun addFields(
            fetcher: FetcherImplementor<*>,
            body: FetcherParser.FetchBodyContext
        ): FetcherImplementor<*> {
            var currentFetcher = fetcher
            for (field in body.fields) {
                currentFetcher = addField(currentFetcher, field)
            }
            return currentFetcher
        }

        @Suppress("UNCHECKED_CAST")
        private fun addField(
            fetcher: FetcherImplementor<*>,
            field: FetcherParser.FieldContext
        ): FetcherImplementor<*> {
            if (field.implicit != null) {
                return fetcher
            }
            val propName = field.prop.text
            val prop: ImmutableProp? = fetcher.immutableType.props[propName]
            if (prop == null) {
                throw FetcherCompileException(
                    "There is no property \"" +
                        propName +
                        "\" declared in \"" +
                        fetcher.immutableType +
                        "\"",
                    field.prop.line,
                    field.prop.charPositionInLine
                )
            }
            if (prop.isId) {
                return fetcher
            }
            var limit = Int.MAX_VALUE
            var offset = 0
            var depth = 0
            var batchSize = 0
            var recursive = false
            for (argument in field.arguments) {
                val value = parseValue(argument.value.text)
                if (value == null) {
                    throw FetcherCompileException(
                        "Illegal value expression \"" +
                            argument.value.text,
                        argument.value.line,
                        argument.value.charPositionInLine
                    )
                }
                when (argument.name.text) {
                    "batchSize" -> {
                        if (value !is Int) {
                            throw FetcherCompileException(
                                "Illegal value of `batchSize` must be integer",
                                argument.value.line,
                                argument.value.charPositionInLine
                            )
                        }
                        batchSize = value
                    }
                    "limit" -> {
                        if (value !is Int) {
                            throw FetcherCompileException(
                                "Illegal value of `limit` must be integer",
                                argument.value.line,
                                argument.value.charPositionInLine
                            )
                        }
                        limit = value
                    }
                    "offset" -> {
                        if (value !is Int) {
                            throw FetcherCompileException(
                                "Illegal value of `offset` must be integer",
                                argument.value.line,
                                argument.value.charPositionInLine
                            )
                        }
                        offset = value
                    }
                    "depth" -> {
                        if (value !is Int) {
                            throw FetcherCompileException(
                                "Illegal value of `depth` must be integer",
                                argument.value.line,
                                argument.value.charPositionInLine
                            )
                        }
                        depth = value
                    }
                    "recursive" -> {
                        if (value === JAVA_CODE_VALUE) {
                            throw FetcherCompileException.CodeBasedRecursionException(
                                "For fetcher which will be serialized and sent to remote microservice, " +
                                    "argument value of `recursive` cannot be java code",
                                argument.value.line,
                                argument.value.charPositionInLine
                            )
                        }
                        if (value !is Boolean) {
                            throw FetcherCompileException(
                                "Illegal value of `recursive` must be integer",
                                argument.value.line,
                                argument.value.charPositionInLine
                            )
                        }
                        recursive = value
                    }
                    "filter" -> {
                        throw FetcherCompileException.CodeBasedFilterException(
                            "For fetcher which will be serialized and sent to remote microservice, " +
                                "argument `filter` is not supported",
                            argument.value.line,
                            argument.value.charPositionInLine
                        )
                    }
                    else -> {
                        throw FetcherCompileException(
                            "Unsupported fetcher field argument \"" +
                                argument.name.text +
                                "\"",
                            argument.value.line,
                            argument.value.charPositionInLine
                        )
                    }
                }
            }
            if ((batchSize != 0 || limit != Int.MAX_VALUE || offset != 0) &&
                !prop.isAssociation(TargetLevel.PERSISTENT)
            ) {
                throw FetcherCompileException(
                    "The field argument \"batchSize\", \"limit\" or \"offset\" " +
                        "can not be specified for non-remote association \"" +
                        prop +
                        "\"",
                    field.prop.line,
                    field.prop.charPositionInLine
                )
            }
            if ((depth != 0 || recursive) && prop.targetType != prop.declaringType) {
                throw FetcherCompileException(
                    "The field argument \"depth\" or \"recursive\" can not be specified for non-recursive association \"" +
                        prop +
                        "\"",
                    field.prop.line,
                    field.prop.charPositionInLine
                )
            }
            var childFetcher: FetcherImplementor<*>? = null
            val body = field.body
            if (body != null) {
                if (!prop.isAssociation(TargetLevel.ENTITY) ||
                    (prop.isTransient && !prop.hasTransientResolver())
                ) {
                    throw FetcherCompileException(
                        "The child fetcher can not be specified for non-association property \"" +
                            prop +
                            "\"",
                        field.prop.line,
                        field.prop.charPositionInLine
                    )
                }
                val newChildFetcher: FetcherImplementor<*> = FetcherImpl<Any?>(
                    prop.targetType!!.javaClass as Class<Any?>
                )
                childFetcher = addFields(newChildFetcher, body)
            }
            if (depth == 0 && !recursive && childFetcher == null) {
                return fetcher.add(propName)
            }
            return fetcher.add(
                propName,
                childFetcher,
                cfgBlock(
                    batchSize,
                    limit,
                    offset,
                    depth,
                    recursive
                )
            )
        }

        private fun parseValue(value: String?): Any? {
            if ("<java-code>" == value) {
                return JAVA_CODE_VALUE
            }
            if ("true" == value) {
                return true
            }
            if ("false" == value) {
                return false
            }
            return try {
                Integer.parseInt(value)
            } catch (ex: NumberFormatException) {
                null
            }
        }

        private fun cfgBlock(
            batchSize: Int,
            limit: Int,
            offset: Int,
            depth: Int,
            recursive: Boolean
        ): Consumer<FieldConfig<*, *>>? {
            if (batchSize == 0 &&
                limit == Int.MAX_VALUE &&
                offset == 0 &&
                depth == 0 &&
                !recursive
            ) {
                return null
            }
            return Consumer { cfg ->
                if (batchSize != 0) {
                    cfg.batch(batchSize)
                }
                if (limit != Int.MAX_VALUE || offset != 0) {
                    if (offset.toLong() + limit > Int.MAX_VALUE) {
                        (cfg as ListFieldConfig<*, *>).limit(Int.MAX_VALUE - offset, offset)
                    } else {
                        (cfg as ListFieldConfig<*, *>).limit(limit, offset)
                    }
                }
                if (depth != 0) {
                    (cfg as RecursiveFieldConfig<*, *>).depth(depth)
                }
                if (recursive) {
                    (cfg as RecursiveFieldConfig<*, *>).depth(Int.MAX_VALUE)
                }
            }
        }
    }
}
