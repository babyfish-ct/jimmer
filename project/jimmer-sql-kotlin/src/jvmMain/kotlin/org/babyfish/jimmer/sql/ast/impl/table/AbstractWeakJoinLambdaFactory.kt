package org.babyfish.jimmer.sql.ast.impl.table

import org.babyfish.jimmer.impl.util.ClassCache
import org.babyfish.jimmer.sql.ast.table.WeakJoin
import org.objectweb.asm.ClassReader
import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.MethodVisitor
import org.objectweb.asm.Opcodes
import org.objectweb.asm.tree.InsnList
import org.objectweb.asm.tree.MethodNode
import java.io.IOException
import java.lang.invoke.SerializedLambda
import java.lang.reflect.InvocationTargetException

abstract class AbstractWeakJoinLambdaFactory {

    protected fun getLambda(join: Any): WeakJoinLambda? {
        val lambdaInfo = CACHE.get(join.javaClass).get(join) ?: return null
        val types = getTypes(lambdaInfo.implClass, lambdaInfo.implMethodSignature)
        return lambdaInfo.getLambda(types[0], types[1])
    }

    protected fun getClassInvariantLambda(join: Any): WeakJoinLambda? {
        val lambdaInfo = CACHE.get(join.javaClass).get(join) ?: return null
        return lambdaInfo.getClassInvariantLambda(this)
    }

    protected abstract fun getTypes(implClass: String, implMethodSignature: String): Array<Class<*>>

    private class LambdaInfoSlot {

        @Volatile
        private var value: Any? = null

        fun get(join: Any): LambdaInfo? {
            var v = value
            if (v == null) {
                val lambdaInfo = create(join)
                v = lambdaInfo ?: NIL
                value = v
            }
            return if (v !== NIL) v as LambdaInfo else null
        }
    }

    private class LambdaInfo(
        private val instructions: InsnList,
        val implClass: String,
        val implMethodSignature: String
    ) {

        @Volatile
        private var primaryLambda: WeakJoinLambda? = null

        @Volatile
        private var classInvariantLambda: WeakJoinLambda? = null

        fun getLambda(sourceType: Class<*>, targetType: Class<*>): WeakJoinLambda {
            var lambda = primaryLambda
            if (lambda != null &&
                lambda.sourceType === sourceType &&
                lambda.targetType === targetType
            ) {
                return lambda
            }
            lambda = WeakJoinLambda(instructions, sourceType, targetType)
            if (primaryLambda == null) {
                primaryLambda = lambda
            }
            return lambda
        }

        fun getClassInvariantLambda(factory: AbstractWeakJoinLambdaFactory): WeakJoinLambda {
            var lambda = classInvariantLambda
            if (lambda == null) {
                val types = factory.getTypes(implClass, implMethodSignature)
                lambda = getLambda(types[0], types[1])
                classInvariantLambda = lambda
            }
            return lambda
        }
    }

    private class ClassVisitorImpl(
        private val methodName: String
    ) : ClassVisitor(Opcodes.ASM9) {

        var methodNode: MethodNode? = null

        override fun visitMethod(
            access: Int,
            name: String,
            descriptor: String,
            signature: String?,
            exceptions: Array<out String>?
        ): MethodVisitor? {
            if (name == methodName) {
                val node = MethodNode()
                methodNode = node
                return node
            }
            return null
        }
    }

    companion object {

        private val NIL = Any()

        private val CACHE: ClassCache<LambdaInfoSlot> =
            ClassCache { LambdaInfoSlot() }

        private fun create(join: Any): LambdaInfo? {
            val serializedLambda = getSerializedLambda(join) ?: return null
            var classReader: ClassReader? = null
            val inputStream = Thread.currentThread().contextClassLoader.getResourceAsStream(
                serializedLambda.implClass + ".class"
            )
            if (inputStream != null) {
                try {
                    try {
                        classReader = ClassReader(inputStream)
                    } finally {
                        inputStream.close()
                    }
                } catch (ex: IOException) {
                    // Nothing
                }
            }
            if (classReader == null) {
                throw IllegalStateException(
                    "Cannot read the byte code of \"" +
                        serializedLambda.implClass +
                        "\", is your application running as native code? " +
                        "Two choices: " +
                        "\n1. Use class implementation of " + WeakJoin::class.java.name +
                        "\n2. Run application as JVM mode"
                )
            }
            val cv = ClassVisitorImpl(serializedLambda.implMethodName)
            classReader.accept(cv, ClassReader.SKIP_DEBUG or ClassReader.SKIP_FRAMES)
            InsnListUtils.eraseLambdaMagicNumber(cv.methodNode!!.instructions)
            return LambdaInfo(
                cv.methodNode!!.instructions,
                serializedLambda.implClass,
                serializedLambda.implMethodSignature
            )
        }

        private fun getSerializedLambda(join: Any): SerializedLambda? {
            val writeReplace = try {
                join.javaClass.getDeclaredMethod("writeReplace")
            } catch (ex: NoSuchMethodException) {
                return null
            }
            writeReplace.isAccessible = true
            val serializedLambda = try {
                writeReplace.invoke(join)
            } catch (ex: IllegalAccessException) {
                throw AssertionError("Internal bug", ex)
            } catch (ex: InvocationTargetException) {
                throw AssertionError("Cannot get writeReplace of lambda $join", ex)
            }
            if (serializedLambda !is SerializedLambda) {
                throw IllegalStateException("Not a SerializedLambda: ${serializedLambda.javaClass}")
            }
            return serializedLambda
        }
    }
}
