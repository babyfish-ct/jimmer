import org.gradle.api.publish.PublishingExtension
import org.gradle.api.publish.maven.MavenPublication

plugins {
    id("kotlin-multiplatform-convention")
    id("publish-convention")
}

// The root Kotlin Multiplatform publication only carries common metadata. During the JVM-only
// phase, let plain Maven consumers resolve the JVM artifact through the unsuffixed coordinate.
extensions.configure<PublishingExtension> {
    publications.withType(MavenPublication::class.java).configureEach {
        if (name == "kotlinMultiplatform") {
            pom.withXml {
                val root = asNode()
                val dependencies = root.children()
                    .filterIsInstance<groovy.util.Node>()
                    .firstOrNull { it.name().toString().endsWith("dependencies") }
                    ?: root.appendNode("dependencies")
                dependencies.appendNode("dependency").apply {
                    appendNode("groupId", project.group.toString())
                    appendNode("artifactId", "${project.name}-jvm")
                    appendNode("version", project.version.toString())
                    appendNode("scope", "compile")
                }
            }
        }
    }
}
