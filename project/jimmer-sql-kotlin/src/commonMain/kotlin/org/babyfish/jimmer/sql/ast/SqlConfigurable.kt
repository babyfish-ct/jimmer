package org.babyfish.jimmer.sql.ast

import org.babyfish.jimmer.lang.OldChain

interface SqlConfigurable<S : SqlConfigurable<S>> {

    @OldChain
    fun jdbcFetchSize(fetchSize: Int?): S

    @OldChain
    fun jdbcQueryTimeout(queryTimeout: Int?): S
}
