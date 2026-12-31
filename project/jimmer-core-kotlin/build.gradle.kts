
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget

plugins {
    `kotlin-multiplatform-publish-convention`
    `dokka-convention`
    `ksp-multiplatform-convention`
    alias(libs.plugins.buildconfig)
}

kotlin {
    applyDefaultHierarchyTemplate()
    // Kotlin/Native test source sets are hierarchical fragments: code generated into a
    // target test source set (e.g. macosArm64Test) is not visible from the shared nativeTest
    // source set. Add the shared native test sources to each target test source set so KSP
    // can generate directly into the same fragment that consumes it.
    targets.withType<KotlinNativeTarget>().configureEach {
        compilations.getByName("test").defaultSourceSet.kotlin.srcDir("src/nativeTest/kotlin")
        compilations.getByName("test").defaultSourceSet.kotlin.srcDir("src/commonTest/kotlin")
    }
    sourceSets {
        named("commonMain") {
            dependencies {
                api(libs.kotlinx.datetime)
            }
        }
        named("commonTest") {
            dependencies {
                implementation(libs.kotlin.test)
            }
            kotlin.setSrcDirs(emptyList<String>())
        }
        named("jvmMain") {
            dependencies {
                api(libs.asm)
                api(libs.asm.tree)
                api(libs.jspecify)
                api(libs.kotlin.reflect)
                implementation(libs.javax.validation.api)
                implementation(libs.kotlin.stdlib)
            }
        }
        named("nativeTest") {
            dependencies {
                implementation(libs.kotlin.test)
            }
            // Shared native test files are contributed to each native target's test source set above.
            kotlin.setSrcDirs(emptyList<String>())
        }
        named("jvmTest") {
            kotlin.srcDir("src/commonTest/kotlin")
            dependencies {
                implementation(libs.kotlin.test)
                implementation(libs.mapstruct)
                implementation(libs.javax.validation.api)
                implementation(libs.jackson.annotations)
                implementation(projects.jimmerJsonJackson2)
                implementation(projects.jimmerJsonJackson3)
                runtimeOnly(libs.bundles.jackson)
            }
            kotlin.srcDir("build/generated/ksp/jvm/jvmTest/kotlin")
        }
    }
}

dependencies {
    add("jvmTestAnnotationProcessor", projects.jimmerApt)
    add("kspJvmTest", projects.jimmerKsp)
    listOf(
        "LinuxX64",
        "MacosArm64",
        "MacosX64",
        "IosArm64",
        "IosSimulatorArm64",
        "IosX64",
        "MingwX64"
    ).forEach {
        add("ksp${it}Test", projects.jimmerKsp)
    }
}

ksp {
    arg("jimmer.source.excludes", "org.babyfish.jimmer.kt.model.JavaData")
}

buildConfig {
    val versionParts = (project.version as String).split('.')
    packageName("org.babyfish.jimmer")
    className("JimmerVersion")
    buildConfigField("int", "major", versionParts[0])
    buildConfigField("int", "minor", versionParts[1])
    buildConfigField("int", "patch", versionParts[2])
    useKotlinOutput {
        internalVisibility = false
    }
}
