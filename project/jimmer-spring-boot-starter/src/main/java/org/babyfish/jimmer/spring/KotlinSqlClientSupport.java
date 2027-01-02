package org.babyfish.jimmer.spring;

import org.babyfish.jimmer.spring.util.ApplicationContextUtils;
import org.babyfish.jimmer.sql.JSqlClient;
import org.babyfish.jimmer.sql.ast.query.specification.JSpecification;
import org.babyfish.jimmer.sql.filter.Filter;
import org.babyfish.jimmer.sql.kt.ast.query.specification.KSpecification;
import org.babyfish.jimmer.sql.kt.ast.query.specification.KSpecificationKt;
import org.babyfish.jimmer.sql.runtime.Customizer;
import org.babyfish.jimmer.sql.runtime.Initializer;
import org.babyfish.jimmer.sql.kt.KSqlClient;
import org.babyfish.jimmer.sql.kt.cfg.KCustomizer;
import org.babyfish.jimmer.sql.kt.cfg.KCustomizerKt;
import org.babyfish.jimmer.sql.kt.cfg.KInitializer;
import org.babyfish.jimmer.sql.kt.cfg.KInitializerKt;
import org.babyfish.jimmer.sql.kt.filter.KFilter;
import org.babyfish.jimmer.sql.kt.filter.impl.JavaFiltersKt;
import org.babyfish.jimmer.sql.runtime.JSqlClientImplementor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationContext;

import java.util.Collection;
import java.util.Collections;
import java.util.stream.Collectors;

/**
 * Optional bridge to Kotlin SQL APIs.
 *
 * This class must only be loaded or invoked when Kotlin SQL is present
 * on the classpath; Java-only applications must not touch Kotlin SQL types.
 */
public final class KotlinSqlClientSupport {

    private static final Logger LOGGER = LoggerFactory.getLogger(JSqlClient.class);

    private KotlinSqlClientSupport() {}

    public static boolean isAvailable() {
        try {
            Class.forName(
                    "org.babyfish.jimmer.sql.kt.KSqlClient",
                    false,
                    KotlinSqlClientSupport.class.getClassLoader()
            );
            return true;
        } catch (ClassNotFoundException ex) {
            return false;
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void initializeByLanguage(
            ApplicationContext ctx,
            JSqlClient.Builder builder,
            boolean isKotlin,
            Collection<Filter<?>> javaFilters,
            Collection<Customizer> javaCustomizers,
            Collection<Initializer> javaInitializers
    ) {
        Collection<KFilter<?>> kotlinFilters =
                (Collection) ApplicationContextUtils.getBeansOfType(ctx, KFilter.class);
        Collection<KCustomizer> kotlinCustomizers =
                (Collection) ApplicationContextUtils.getBeansOfType(ctx, KCustomizer.class);
        Collection<KInitializer> kotlinInitializers =
                (Collection) ApplicationContextUtils.getBeansOfType(ctx, KInitializer.class);

        if (isKotlin) {
            if (!javaFilters.isEmpty()) {
                LOGGER.warn(
                        "Jimmer is working in kotlin mode, but some java filters " +
                        "has been found in spring context, they will be ignored"
                );
            }
            if (!javaCustomizers.isEmpty()) {
                LOGGER.warn(
                        "Jimmer is working in kotlin mode, but some java customizers " +
                        "has been found in spring context, they will be ignored"
                );
            }
            if (!javaInitializers.isEmpty()) {
                LOGGER.warn(
                        "Jimmer is working in kotlin mode, but some java initializers " +
                        "has been found in spring context, they will be ignored"
                );
            }
            builder.addFilters(
                    kotlinFilters
                            .stream()
                            .map(JavaFiltersKt::toJavaFilter)
                            .collect(Collectors.toList())
            );
            builder.addCustomizers(
                    kotlinCustomizers
                            .stream()
                            .map(KCustomizerKt::toJavaCustomizer)
                            .collect(Collectors.toList())
            );
            builder.addInitializers(
                    kotlinInitializers
                            .stream()
                            .map(KInitializerKt::toJavaInitializer)
                            .collect(Collectors.toList())
            );
        } else {
            if (!kotlinFilters.isEmpty()) {
                LOGGER.warn(
                        "Jimmer is working in java mode, but some kotlin filters " +
                        "has been found in spring context, they will be ignored"
                );
            }
            if (!kotlinCustomizers.isEmpty()) {
                LOGGER.warn(
                        "Jimmer is working in java mode, but some kotlin customizers " +
                        "has been found in spring context, they will be ignored"
                );
            }
            if (!kotlinInitializers.isEmpty()) {
                LOGGER.warn(
                        "Jimmer is working in kotlin mode, but some kotlin initializers " +
                        "has been found in spring context, they will be ignored"
                );
            }
            builder.addFilters(javaFilters);
            builder.addCustomizers(javaCustomizers);
            builder.addInitializers(javaInitializers);
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static JSpecification<?, ?> toJavaSpecification(Object specification) {
        if (specification instanceof KSpecification<?>) {
            return (JSpecification<?, ?>) (JSpecification<?, ?>)
                    KSpecificationKt.toJavaSpecification((KSpecification<Object>) specification);
        }
        return null;
    }

    public static JSqlClientImplementor getKotlinJavaClient(ApplicationContext ctx) {
        Collection<KSqlClient> clients = ApplicationContextUtils.getBeansOfType(ctx, KSqlClient.class);
        if (clients.isEmpty()) {
            throw new IllegalStateException(
                    "No KSqlClient bean has been found in spring context"
            );
        }
        return (JSqlClientImplementor) clients.iterator().next().getJavaClient();
    }
}
