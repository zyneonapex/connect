plugins {
    id("apex.java-conventions")
    `java-library`
    `maven-publish`
}

base {
    archivesName = "apex-connect-protocol"
}

dependencies {
    api(libs.jackson.annotations)

    testImplementation(platform(libs.spring.boot.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}

tasks.compileJava {
    options.release = 21
}

publishing {
    publications {
        create<MavenPublication>("protocol") {
            artifactId = "apex-connect-protocol"
            from(components["java"])
            pom {
                name = "Apex Connect Protocol"
                description = "Data types shared by the Apex Connect server and its clients."
                url = "https://github.com/zyneonapex/connect"
                scm {
                    url = "https://github.com/zyneonapex/connect"
                    connection = "scm:git:https://github.com/zyneonapex/connect.git"
                }
            }
        }
    }
    repositories {
        maven {
            name = "GitHubPackages"
            url = uri("https://maven.pkg.github.com/zyneonapex/connect")
            credentials(PasswordCredentials::class)
        }
    }
}
