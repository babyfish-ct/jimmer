package org.babyfish.jimmer.spring.repository.support;

import org.babyfish.jimmer.spring.repository.JRepository;
import org.babyfish.jimmer.spring.repository.bytecode.ClassCodeWriter;
import org.babyfish.jimmer.spring.repository.bytecode.JavaClassCodeWriter;
import org.babyfish.jimmer.spring.repository.bytecode.JavaClasses;
import org.babyfish.jimmer.sql.JSqlClient;
import org.jetbrains.annotations.NotNull;
import org.springframework.data.repository.core.EntityInformation;
import org.springframework.data.repository.core.RepositoryInformation;
import org.springframework.data.repository.core.RepositoryMetadata;
import org.springframework.data.repository.core.support.RepositoryFactorySupport;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.UndeclaredThrowableException;

public class JimmerRepositoryFactory extends RepositoryFactorySupport {

    private static final String K_REPOSITORY_CLASS_NAME =
            "org.babyfish.jimmer.spring.repository.KRepository";

    private static final String K_SQL_CLIENT_CLASS_NAME =
            "org.babyfish.jimmer.sql.kt.KSqlClient";

    private final Object sqlClient;

    public JimmerRepositoryFactory(Object sqlClient) {
        this.sqlClient = sqlClient;
    }

    @NotNull
    @Override
    public <T, ID> EntityInformation<T, ID> getEntityInformation(Class<T> domainClass) {
        return null;
    }

    @NotNull
    @Override
    protected Object getTargetRepository(RepositoryInformation metadata) {
        Class<?> repositoryInterface = metadata.getRepositoryInterface();
        boolean jRepository = JRepository.class.isAssignableFrom(repositoryInterface);
        Class<?> kRepositoryClass = optionalClass(K_REPOSITORY_CLASS_NAME, repositoryInterface.getClassLoader());
        boolean kRepository = kRepositoryClass != null && kRepositoryClass.isAssignableFrom(repositoryInterface);
        if (jRepository && kRepository) {
            throw new IllegalStateException(
                    "Illegal repository interface \"" +
                            repositoryInterface.getName() +
                            "\", it can not extend both \"" +
                            JRepository.class.getName() +
                            "\" and \"" +
                            K_REPOSITORY_CLASS_NAME +
                            "\""
            );
        }
        Class<?> kSqlClientClass = optionalClass(K_SQL_CLIENT_CLASS_NAME, repositoryInterface.getClassLoader());
        boolean jSqlClient = sqlClient instanceof JSqlClient;
        boolean kSqlClient = kSqlClientClass != null && kSqlClientClass.isInstance(sqlClient);
        if (jSqlClient) {
            if (!jRepository) {
                throw new IllegalStateException(
                        "The type of current sqlClient object is \"" +
                                JSqlClient.class.getName() +
                                "\", but repository interface \"" +
                                repositoryInterface.getName() +
                                "\" does not extend  \"" +
                                JRepository.class.getName() +
                                "\""
                );
            }
        } else if (kSqlClient) {
            if (!kRepository) {
                throw new IllegalStateException(
                        "The type of current sqlClient object is \"" +
                                K_SQL_CLIENT_CLASS_NAME +
                                "\", but repository interface \"" +
                                repositoryInterface.getName() +
                                "\" does not extend  \"" +
                                K_REPOSITORY_CLASS_NAME +
                                "\""
                );
            }
        } else {
            throw new IllegalStateException(
                    "Illegal repository interface \"" +
                            repositoryInterface.getName() +
                            "\", it is neither \"" +
                            JRepository.class.getName() +
                            "\" nor \"" +
                            K_REPOSITORY_CLASS_NAME +
                            "\""
            );
        }
        if (repositoryInterface.getTypeParameters().length != 0) {
            throw new IllegalStateException(
                    "Illegal repository interface \"" +
                            repositoryInterface.getName() +
                            "\", It itself must not contain any generic parameters, " +
                            "because it must solidify the generic parameters for the super interface \"" +
                            (jRepository ? JRepository.class.getName() : K_REPOSITORY_CLASS_NAME) +
                            "\""
            );
        }

        Class<?> clazz = null;
        try {
            clazz = Class.forName(
                    ClassCodeWriter.implementationClassName(repositoryInterface),
                    true,
                    repositoryInterface.getClassLoader()
            );
        } catch (ClassNotFoundException ex) {
            // Do nothing
        }
        if (clazz == null) {
            ClassCodeWriter writer;
            if (jRepository) {
                writer = new JavaClassCodeWriter(metadata);
            } else {
                try {
                    writer = (ClassCodeWriter) Class.forName(
                            "org.babyfish.jimmer.spring.repository.bytecode.KotlinClassCodeWriter",
                            true,
                            repositoryInterface.getClassLoader()
                    ).getConstructor(RepositoryInformation.class).newInstance(metadata);
                } catch (ReflectiveOperationException ex) {
                    throw new AssertionError("Internal bug", ex);
                }
            }
            byte[] bytecode = writer.write();
            clazz = JavaClasses.define(bytecode, repositoryInterface);
        }
        try {
            Class<?> sqlClientClass = jRepository ? JSqlClient.class : kSqlClientClass;
            return clazz.getConstructor(sqlClientClass).newInstance(sqlClient);
        } catch (InstantiationException | IllegalAccessException | NoSuchMethodException ex) {
            throw new AssertionError("Internal bug", ex);
        } catch (InvocationTargetException ex) {
            Throwable targetException = ex.getTargetException();
            if (targetException instanceof RuntimeException) {
                throw (RuntimeException) targetException;
            }
            if (targetException instanceof Error) {
                throw (Error) targetException;
            }
            throw new UndeclaredThrowableException(ex.getTargetException(), "Failed to create repository");
        }
    }

    @NotNull
    @Override
    protected Class<?> getRepositoryBaseClass(RepositoryMetadata metadata) {
        return metadata.getRepositoryInterface();
    }

    private static Class<?> optionalClass(String className, ClassLoader classLoader) {
        try {
            return Class.forName(className, false, classLoader);
        } catch (ClassNotFoundException ex) {
            return null;
        }
    }
}
