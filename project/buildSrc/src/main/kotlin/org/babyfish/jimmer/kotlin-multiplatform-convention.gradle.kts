import org.gradle.api.plugins.JavaPluginExtension
import org.gradle.api.tasks.compile.JavaCompile
import org.gradle.api.tasks.javadoc.Javadoc
import org.gradle.api.tasks.testing.Test
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension

plugins {
    kotlin("multiplatform")
}

extensions.configure<JavaPluginExtension> {
    sourceCompatibility = JavaVersion.VERSION_1_8
    targetCompatibility = JavaVersion.VERSION_1_8
}

extensions.configure<KotlinMultiplatformExtension> {
    jvm {
        compilerOptions {
            freeCompilerArgs.addAll("-Xjsr305=strict", "-Xjvm-default=all")
            jvmTarget.set(JvmTarget.JVM_1_8)
            javaParameters = true
        }
    }
    linuxX64()
    macosArm64()
    macosX64()
    iosArm64()
    iosSimulatorArm64()
    iosX64()
    mingwX64()
}

tasks.withType<JavaCompile>().configureEach {
    options.compilerArgs.add("-parameters")
    options.encoding = "UTF-8"
}

tasks.withType<Javadoc>().configureEach {
    options.encoding = "UTF-8"
}

tasks.withType<Test>().configureEach {
    useJUnit()
    systemProperty("user.timezone", "Asia/Shanghai")
}

// Dokka registers an internal, consuming variant with the exact `java-runtime` usage, which
// shadows the JVM target's `java-runtime-jars` variant for plain Java consumers.
afterEvaluate {
    configurations.configureEach {
        if (name.endsWith("PublicationPluginApiOnlyConsumable~internal")) {
            isCanBeConsumed = false
        }
    }
}
