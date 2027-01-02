package org.babyfish.jimmer.sql.ast.impl.table

import org.babyfish.jimmer.lang.Generics
import org.babyfish.jimmer.sql.ast.table.BaseTable
import org.babyfish.jimmer.sql.ast.table.Table
import org.babyfish.jimmer.sql.ast.table.WeakJoin
import org.babyfish.jimmer.sql.ast.table.spi.AbstractTypedTable
import java.lang.reflect.Type

class JWeakJoinLambdaFactory : AbstractWeakJoinLambdaFactory() {

    override fun getTypes(implClass: String, implMethodSignature: String): Array<Class<*>> {
        val asmTypes = org.objectweb.asm.Type.getArgumentTypes(implMethodSignature)
        val types = Array<Class<*>>(asmTypes.size) { Nothing::class.java }
        for (i in asmTypes.indices) {
            val className = asmTypes[i].internalName.replace('/', '.')
            val type: Class<*>
            try {
                type = Class.forName(className)
            } catch (ex: ClassNotFoundException) {
                throw IllegalArgumentException(
                    "Cannot pass the work join type \"" +
                        implClass +
                        "\", the type arguments[" +
                        i +
                        "] \"" +
                        className +
                        "\" cannot be found"
                )
            }
            if (BaseTable::class.java.isAssignableFrom(type)) {
                types[i] = type
                continue
            }
            if (!AbstractTypedTable::class.java.isAssignableFrom(type)) {
                throw IllegalArgumentException(
                    "Cannot pass the work join type \"" +
                        implClass +
                        "\", the type arguments[" +
                        i +
                        "] \"" +
                        className +
                        "\" must be derived class of \"" +
                        AbstractTypedTable::class.java.name +
                        "\""
                )
            }
            if (type.typeParameters.isNotEmpty()) {
                throw IllegalArgumentException(
                    "Cannot pass the work join type \"" +
                        implClass +
                        "\", the type arguments[" +
                        i +
                        "] \"" +
                        className +
                        "\" cannot contains generic type parameter"
                )
            }
            val arguments: Array<Type> = Generics.getTypeArguments(type, Table::class.java)
            if (arguments.isEmpty()) {
                throw IllegalArgumentException(
                    "Cannot pass the work join type \"" +
                        implClass +
                        "\", the type arguments[" +
                        i +
                        "] \"" +
                        className +
                        "\" must specify the generic parameter of \"" +
                        Table::class.java.name +
                        "\""
                )
            }
            val argumentType = arguments[0]
            if (argumentType !is Class<*>) {
                throw IllegalArgumentException(
                    "Cannot pass the work join type \"" +
                        implClass +
                        "\", the type arguments[" +
                        i +
                        "] \"" +
                        className +
                        "\" must use class to specify the generic parameter of \"" +
                        Table::class.java.name +
                        "\""
                )
            }
            types[i] = argumentType
        }
        return types
    }

    companion object {

        private val INSTANCE = JWeakJoinLambdaFactory()

        @JvmStatic
        fun get(join: WeakJoin<*, *>): WeakJoinLambda =
            INSTANCE.getClassInvariantLambda(join)!!
    }
}
