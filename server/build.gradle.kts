plugins {
    id("apex.java-conventions")
    alias(libs.plugins.spring.boot)
}

base {
    archivesName = "apex-connect-server"
}

val mockitoAgent: Configuration = configurations.create("mockitoAgent")

dependencies {
    implementation(platform(libs.spring.boot.bom))
    mockitoAgent(platform(libs.spring.boot.bom))
    mockitoAgent(libs.mockito.core) {
        isTransitive = false
    }
    annotationProcessor(platform(libs.spring.boot.bom))
    developmentOnly(platform(libs.spring.boot.bom))

    implementation(project(":protocol"))

    implementation(libs.spring.boot.starter.webmvc)
    implementation(libs.spring.boot.starter.websocket)
    implementation(libs.spring.boot.starter.security)
    implementation(libs.spring.boot.starter.validation)
    implementation(libs.spring.boot.starter.actuator)
    implementation(libs.spring.boot.starter.jdbc)
    implementation(libs.spring.boot.starter.flyway)
    implementation(libs.flyway.database.postgresql)
    implementation(libs.caffeine)
    runtimeOnly(libs.postgresql)

    annotationProcessor(libs.spring.boot.configuration.processor)
    developmentOnly(libs.spring.boot.docker.compose)

    testImplementation(libs.spring.boot.starter.test)
    testImplementation(libs.spring.boot.testcontainers)
    testImplementation(libs.testcontainers.junit.jupiter)
    testImplementation(libs.testcontainers.postgresql)
    testRuntimeOnly(libs.junit.platform.launcher)
}

tasks.test {
    val agent: FileCollection = mockitoAgent
    jvmArgumentProviders.add(CommandLineArgumentProvider { listOf("-javaagent:${agent.asPath}") })
}

tasks.bootJar {
    archiveFileName = "apex-connect-server.jar"
}

tasks.jar {
    enabled = false
}

tasks.bootRun {
    workingDir = rootDir
}
