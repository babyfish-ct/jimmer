package org.babyfish.jimmer.spring.cfg;

import org.babyfish.jimmer.spring.SqlClients;
import org.babyfish.jimmer.sql.JSqlClient;
import org.babyfish.jimmer.sql.kt.KSqlClient;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@ConditionalOnClass(name = "org.babyfish.jimmer.sql.kt.KSqlClient")
public class KotlinSqlClientConfig {

    @Bean(name = "sqlClient")
    @ConditionalOnMissingBean({JSqlClient.class, KSqlClient.class})
    @ConditionalOnExpression("'kotlin'.equalsIgnoreCase(environment.getProperty('jimmer.language'))")
    public KSqlClient kotlinSqlClient(ApplicationContext ctx) {
        return SqlClients.kotlin(ctx);
    }
}
