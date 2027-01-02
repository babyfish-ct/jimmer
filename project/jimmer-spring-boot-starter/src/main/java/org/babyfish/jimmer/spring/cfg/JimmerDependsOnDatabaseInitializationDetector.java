package org.babyfish.jimmer.spring.cfg;

import org.babyfish.jimmer.sql.JSqlClient;
import org.springframework.boot.sql.init.dependency.AbstractBeansOfTypeDependsOnDatabaseInitializationDetector;

import java.util.HashSet;
import java.util.Set;

class JimmerDependsOnDatabaseInitializationDetector extends AbstractBeansOfTypeDependsOnDatabaseInitializationDetector {

    @Override
    protected Set<Class<?>> getDependsOnDatabaseInitializationBeanTypes() {
        Set<Class<?>> types = new HashSet<>();
        types.add(JSqlClient.class);
        try {
            types.add(
                    Class.forName(
                            "org.babyfish.jimmer.sql.kt.KSqlClient",
                            false,
                            JimmerDependsOnDatabaseInitializationDetector.class.getClassLoader()
                    )
            );
        } catch (ClassNotFoundException ignored) {
        }
        return types;
    }
}
