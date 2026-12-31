import org.gradle.api.plugins.JavaPluginExtension
import org.gradle.jvm.tasks.Jar
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

plugins {
    `kotlin-multiplatform-publish-convention`
    `dokka-convention`
}

val antlrTool by configurations.creating {
    isCanBeConsumed = false
    isCanBeResolved = true
}

kotlin {
    sourceSets {
        named("jvmMain") {
            dependencies {
                implementation(libs.kotlin.stdlib)
                implementation(libs.kotlin.reflect)
                api(projects.jimmerCoreKotlin)
                implementation(libs.slf4j.api)
                implementation(libs.jetbrains.annotations)
                compileOnly(libs.h2)
                compileOnly(libs.postgresql)
                compileOnly(libs.caffeine)
                compileOnly(libs.spring.data.redis)
                compileOnly(libs.quarkus.redis.client)
                compileOnly(libs.redisson)
                compileOnly(libs.antlr)
            }
        }
        named("jvmTest") {
            dependencies {
                implementation(libs.kotlin.test)
                implementation(projects.jimmerSqlTest.jimmerSqlTestSupport)
                implementation(projects.jimmerSqlTest.jimmerSqlTestModelKotlin)
                implementation(libs.bundles.jackson)
                implementation(libs.h2)
                implementation(libs.mysql.connector.java)
                implementation(libs.postgresql)
                implementation(libs.javax.validation.api)
                implementation(libs.spring.jdbc)
                implementation(libs.hibernate.validation)
                implementation(libs.caffeine)
                implementation(projects.jimmerJsonJackson2)
                implementation(projects.jimmerJsonJackson3)
            }
        }
    }
}

dependencies {
    add("antlrTool", libs.antlr)
}

configurations.named("antlrTool") {
    exclude(group = "com.ibm.icu", module = "icu4j")
}

configurations.named("jvmMainCompileOnly") {
    exclude(group = "com.ibm.icu", module = "icu4j")
}

val antlrGrammarDir = layout.projectDirectory.dir("src/jvmMain/antlr")
val antlrGeneratedDir = layout.buildDirectory.dir("generated-src/antlr/jvmMain")

val generateJvmMainGrammarSource = tasks.register<JavaExec>("generateJvmMainGrammarSource") {
    description = "Processes the jvmMain Antlr grammars."
    val grammarFiles = fileTree(antlrGrammarDir) {
        include("**/*.g4")
    }
    inputs.files(grammarFiles).withPropertyName("grammarFiles")
    outputs.dir(antlrGeneratedDir)
    classpath = antlrTool
    mainClass.set("org.antlr.v4.Tool")
    args(
        listOf("-o", antlrGeneratedDir.get().asFile.absolutePath) +
            grammarFiles.files.sortedBy { it.invariantSeparatorsPath }.map { it.absolutePath }
    )
}

extensions.getByType<JavaPluginExtension>().sourceSets.named("jvmMain") {
    java.srcDir(antlrGeneratedDir)
}

tasks.withType<Jar>().configureEach {
    dependsOn(generateJvmMainGrammarSource)
}

tasks.withType<KotlinCompile>().configureEach {
    dependsOn(generateJvmMainGrammarSource)
}

tasks.withType<JavaCompile>().configureEach {
    dependsOn(generateJvmMainGrammarSource)
    options.compilerArgs.add("-Xmaxerrs")
    options.compilerArgs.add("2000")
}
