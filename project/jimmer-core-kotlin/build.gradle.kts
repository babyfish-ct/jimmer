plugins {
    `kotlin-multiplatform-publish-convention`
    `dokka-convention`
    `ksp-multiplatform-convention`
    alias(libs.plugins.buildconfig)
}

kotlin {
    sourceSets {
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
        named("jvmTest") {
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
