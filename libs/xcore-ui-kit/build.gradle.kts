plugins {
    `java-library`
    id("xcore.java17")
}

group = "org.xcore"

repositories {
    mavenCentral()
    maven("https://maven.xpdustry.com/mindustry")
    maven("https://www.jitpack.io")
}

dependencies {
    api(project(":libs:xcore-ui"))
    compileOnly(libs.mindustry.core)
    compileOnly(libs.arc.core)
    testImplementation(libs.mindustry.core)
    testImplementation(libs.arc.core)
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.assertj.core)
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test { useJUnitPlatform() }
