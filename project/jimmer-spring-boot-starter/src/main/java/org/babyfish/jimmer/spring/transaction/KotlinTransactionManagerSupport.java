package org.babyfish.jimmer.spring.transaction;

import org.babyfish.jimmer.sql.JSqlClient;
import org.babyfish.jimmer.sql.kt.KSqlClient;
import org.babyfish.jimmer.sql.kt.KSqlClientKt;
import org.babyfish.jimmer.sql.kt.impl.KSqlClientImplementor;

final class KotlinTransactionManagerSupport {

    private KotlinTransactionManagerSupport() {}

    static Object toKotlinSqlClient(JSqlClient sqlClient, KSqlClient kotlinSqlClient) {
        return kotlinSqlClient instanceof KSqlClientImplementor ?
                kotlinSqlClient :
                KSqlClientKt.toKSqlClient(sqlClient);
    }
}
