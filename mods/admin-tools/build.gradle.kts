import com.xpdustry.toxopid.extension.anukeXpdustry
import com.xpdustry.toxopid.spec.ModMetadata
import com.xpdustry.toxopid.spec.ModPlatform
import java.util.zip.ZipFile

plugins {
    java
    id("xcore.java17")
    alias(libs.plugins.toxopid)
}

val metadata = ModMetadata.fromJson(file("mod.json"))
version = metadata.version
val release = providers.gradleProperty("release").isPresent

repositories {
    mavenCentral()
    anukeXpdustry()
    maven("https://www.jitpack.io")
}

toxopid {
    compileVersion.set("v${metadata.minGameVersion}")
    runtimeVersion.set(compileVersion)
    platforms.set(setOf(ModPlatform.ANDROID, ModPlatform.DESKTOP))
}

dependencies {
    compileOnly(toxopid.dependencies.mindustryCore)
    compileOnly(toxopid.dependencies.arcCore)
    implementation(project(":protocol"))
    implementation(project(":libs:xcore-ui"))
    implementation(project(":libs:xcore-ui-kit"))

    testImplementation(toxopid.dependencies.mindustryCore)
    testImplementation(toxopid.dependencies.arcCore)
    testImplementation(libs.gson)
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test { useJUnitPlatform() }

tasks.jar {
    inputs.property("release", release)
    if (release) exclude("admintools/dev/**", "admintools/rollback/RollbackDemo*.class")
    from("mod.json")
    from("bundles") { into("bundles") }

    // Only the shared client packets travel with the client.
    val dependencies = configurations.runtimeClasspath.get()
    dependsOn(dependencies)
    from({ dependencies.map { zipTree(it) } }) {
        include("org/xcore/protocol/packet/auth/**", "org/xcore/protocol/packet/mod/**", "org/xcore/protocol/packet/rollback/**",
            "org/xcore/ui/**")
    }
}

tasks.named<JavaExec>("runMindustryDesktop") {
    for (key in listOf("screen", "mobile", "mobile.landscape", "screenshot", "width", "height", "delay", "exit", "dev")) {
        val name = "admintools.$key"
        providers.systemProperty(name).orElse(providers.gradleProperty(key)).orNull?.let {
            systemProperty(name, it)
        }
    }
}

// Use our own D8 step for both development and release clients.
apply(from = "android.gradle.kts")
tasks.dexJar { enabled = false }
tasks.mergeJar {
    enabled = false
    dependsOn("clientJar")
}

// Keep D8 out of the root JVM build. Only this task produces the distributable jar.
tasks.register("releaseJar") {
    group = "distribution"
    description = "Verify and package AdminTools for Android and Desktop (-Prelease)."
    val merged = tasks.named<Jar>("clientJar")
    val output = layout.buildDirectory.file("libs/AdminTools.jar")
    inputs.files(merged)
    inputs.property("release", release)
    outputs.file(output)
    doLast {
        check(release) { "Use -Prelease to exclude the developer harness" }
        val jar = merged.get().outputs.files.singleFile
        ZipFile(jar).use { zip ->
            val names = mutableSetOf<String>()
            for (entry in zip.entries()) {
                check(names.add(entry.name)) { "Duplicate entry: ${entry.name}" }
                if (entry.name.endsWith(".class")) {
                    check(entry.name.startsWith("admintools/") || entry.name.startsWith("org/xcore/"))
                    check(!entry.name.startsWith("admintools/dev/") && !entry.name.startsWith("org/xcore/plugin/"))
                    val header = zip.getInputStream(entry).use { it.readNBytes(8) }
                    check(header[6].toInt() == 0 && (header[7].toInt() and 255) <= 61) { entry.name }
                }
            }
            for (name in listOf("classes.dex", "mod.json", "bundles/bundle.properties", "admintools/AdminTools.class",
                "org/xcore/protocol/packet/auth/AuthStatusPacket.class", "org/xcore/ui/kit/Kit.class")) {
                check(name in names) { "Missing $name" }
            }
            for (name in names.filter { it.endsWith(".dex") }) {
                val dex = zip.getInputStream(zip.getEntry(name)).use { it.readBytes().toString(Charsets.ISO_8859_1) }
                check("Ladmintools/dev/" !in dex && "Lorg/xcore/plugin/" !in dex) { name }
                if (name == "classes.dex") check("Ladmintools/AdminTools;" in dex)
                check("Lj$/" !in dex) { "$name bundles JDK backports, which crash the game; see android.gradle.kts" }
            }
        }
        jar.copyTo(output.get().asFile, overwrite = true)
    }
}
