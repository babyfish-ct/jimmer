package org.babyfish.jimmer.sql.ast.impl

object ParameterUtils {

    @JvmStatic
    @Suppress("UNCHECKED_CAST")
    fun <T> validate(predicateName: String, parameterName: String, parameter: T?): T {
        if (parameter == null) {
            throw NullPointerException(
                "The predicate \"" +
                    predicateName +
                    "\" cannot accept a null parameter \"" +
                    parameterName +
                    "\", this is to ensure that the current predicate can be created to avoid bugs; " +
                    "if you are sure you expect to ignore the creation of the current predicate " +
                    "when the parameter is null in order to achieve the purpose of dynamic query, " +
                    "please use \"" +
                    predicateName +
                    "If\""
            )
        }
        return parameter as T
    }
}
