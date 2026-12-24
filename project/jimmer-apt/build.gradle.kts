plugins {
    `java-publish-convention`
}

dependencies {
    implementation(projects.jimmerMapstructApt)
    implementation(projects.jimmerCore)
    implementation(projects.jimmerDtoCompiler)
    runtimeOnly(projects.jimmerJsonJackson2)

    implementation(libs.spring.core)
    implementation(libs.intellij.annotations)
    implementation(libs.javapoet)

    testImplementation(projects.jimmerSql)
}

tasks.test {
    systemProperty("jimmer.test.classpath", sourceSets.test.get().runtimeClasspath.asPath)
}
