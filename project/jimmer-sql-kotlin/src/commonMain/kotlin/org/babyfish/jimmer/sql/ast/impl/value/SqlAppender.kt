package org.babyfish.jimmer.sql.ast.impl.value

interface SqlAppender {

    fun sql(text: String): SqlAppender

    fun variable(variable: Any?): SqlAppender
}
