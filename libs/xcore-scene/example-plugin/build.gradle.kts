import com.xpdustry.toxopid.extension.anukeXpdustry
import com.xpdustry.toxopid.spec.ModPlatform

plugins {
    java
    alias(libs.plugins.shadow)
    alias(libs.plugins.toxopid)
}

group = "org.xcore"
version = "0.1.0"

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(25))
    }
}

toxopid {
    compileVersion = libs.versions.mindustry.get()
    platforms = setOf(ModPlatform.SERVER)
}

repositories {
    mavenCentral()
    anukeXpdustry()
}

dependencies {
    implementation(project(":libs:xcore-scene"))

    compileOnly(libs.mindustry.core)
    compileOnly(libs.arc.core)
}

tasks {
    shadowJar {
        archiveFileName = "scene-hub.jar"
    }

    build {
        dependsOn(shadowJar)
    }
}
