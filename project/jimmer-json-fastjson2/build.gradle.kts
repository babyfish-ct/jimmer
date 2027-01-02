plugins {
    `java-publish-convention`
}

dependencies {
    compileOnly(projects.jimmerCore)
    api(libs.fastjson2)
}
