plugins {
    `java-convention`
}

dependencies {
    api(projects.jimmerSqlKotlin)
    annotationProcessor(projects.jimmerApt)
}
