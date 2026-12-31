// Fights balance patches out in the real Mindustry engine, headless and without a network.
//
// The engine is compileOnly: the mode that uses Crucible brings the game version it runs on.
plugins {
    `java-library`
    id("xcore.publish")
}

group = "org.xcore"
version = "0.1.0"

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(25))
    }
    withSourcesJar()
}

repositories {
    mavenCentral()
    maven("https://maven.xpdustry.com/mindustry")
    maven("https://raw.githubusercontent.com/Zelaux/MindustryRepo/master/repository")
    maven("https://www.jitpack.io")
}

dependencies {
    compileOnly(libs.mindustry.core)
    compileOnly(libs.arc.core)
    compileOnly(libs.arc.g3d)

    testImplementation(libs.mindustry.core)
    testImplementation(libs.arc.core)
    testImplementation(libs.arc.g3d)
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.assertj.core)
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
}

publishing {
    publications {
        create<MavenPublication>("maven") {
            artifactId = "crucible"
            from(components["java"])

            pom {
                name.set("crucible")
                description.set("Tests Mindustry balance patches by fighting them out in the real engine.")
                url.set("https://github.com/XCore-mindustry/xcore/tree/main/libs/crucible")
                scm {
                    connection.set("scm:git:git://github.com/XCore-mindustry/xcore.git")
                    developerConnection.set("scm:git:ssh://git@github.com/XCore-mindustry/xcore.git")
                    url.set("https://github.com/XCore-mindustry/xcore")
                }
            }
        }
    }
}
