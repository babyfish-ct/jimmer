plugins {
    `kotlin-publish-convention`
    `ksp-convention`
    alias(libs.plugins.buildconfig)
}

dependencies {
    implementation(projects.jimmerJsonJackson2)
    implementation(projects.jimmerJsonJackson3) { isTransitive = false }
    compileOnly(projects.jimmerSqlKotlin)
    api(projects.jimmerClient)
    api(libs.spring.boot.starter.jdbc)
    api(libs.spring.data.commons)

    compileOnly(libs.jackson2.databind)
    compileOnly(libs.jackson3.databind)
    compileOnly(libs.spring.boot.starter.web)
    compileOnly(libs.spring.data.redis)
    compileOnly(libs.caffeine)
    compileOnly(libs.spring.graphql)
    compileOnly(libs.javax.validation.api)
    compileOnly(libs.jakarta.validation.api)
    compileOnly(libs.springdoc.openapi.common)

    annotationProcessor(libs.spring.boot.configurationProcessor)

    testAnnotationProcessor(projects.jimmerApt)
    testAnnotationProcessor(libs.lombok)

    kspTest(projects.jimmerKsp)

    testImplementation(projects.jimmerSqlKotlin)
    testImplementation(libs.spring.boot.starter.test)
    testImplementation(libs.spring.boot.starter.validation)
    testImplementation(libs.spring.boot.starter.web)
    testImplementation(libs.javax.validation.api)
    testImplementation(libs.jakarta.validation.api)
    testImplementation(libs.h2)
    testRuntimeOnly(libs.antlrRuntime)
    testRuntimeOnly(libs.bundles.jackson)
    testRuntimeOnly(projects.jimmerClientSwagger)
    testRuntimeOnly(projects.jimmerClientScalar)
    testImplementation(projects.jimmerJsonGson)
    testImplementation(projects.jimmerJsonFastjson2)
    testImplementation(projects.jimmerJsonJackson2)
    testImplementation(projects.jimmerJsonJackson3)
}

buildConfig {
    packageName("org.babyfish.jimmer.spring.cfg")
    className("SwaggerUiVersion")
    useJavaOutput()
    buildConfigField("String", "DEFAULT_VALUE", "\"${libs.versions.swaggerUi.get()}\"")
}

kotlin {
    sourceSets.test {
        kotlin.srcDir("build/generated/ksp/test/kotlin")
    }
}

ksp {
    arg("jimmer.source.excludes", "org.babyfish.jimmer.spring.java")
}
