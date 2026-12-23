plugins {
    `java-library`
}

extensions.configure<JavaPluginExtension> {
    sourceCompatibility = JavaVersion.VERSION_1_8
}

tasks.test {
    useJUnitPlatform()
    systemProperty("user.timezone", "Asia/Shanghai")
}
tasks.withType<JavaCompile>().configureEach {
    options.compilerArgs.add("-parameters")
}
tasks.withType<Javadoc>().configureEach {
    options.encoding = "UTF-8"
}

val libs = extensions.getByType<VersionCatalogsExtension>().named("libs")
val junitBom = libs.findLibrary("junit-bom").get()
val junitJupiter = libs.findLibrary("junit-jupiter").get()
val junitPlatformLauncher = libs.findLibrary("junit-platform-launcher").get()

testing.suites.withType<JvmTestSuite>().configureEach {
    dependencies {
        implementation(platform(junitBom))
        implementation(junitJupiter)
        runtimeOnly(junitPlatformLauncher)
    }
}
