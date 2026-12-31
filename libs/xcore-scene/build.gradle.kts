// Animated world scenes for vanilla clients: pictures travel as map assets, motion is compiled to
// world processor code that each client runs by itself. See README.md.
plugins {
    `java-library`
}

group = "org.xcore"

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(25))
    }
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

    testImplementation(libs.mindustry.core)
    testImplementation(libs.arc.core)
    testImplementation(libs.arc.g3d)
    testImplementation(project(":libs:mindustry-testkit:fixtures"))
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.assertj.core)
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test { useJUnitPlatform() }
