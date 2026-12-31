// D8 alone: language features and small backports are compiled into the application classes. Never add the desugared
// JDK library (L8). For a lower API it brings its own java.util.function, and Mindustry's mod class loader looks in the
// mod before the system, so those copies clash with the system's: linking fails and the game crashes at startup.
// Android 7 (API 24) is the first with java.util.function and the collection defaults. Older versions reject this dex
// format, and Mindustry then skips the mod.
val r8 = configurations.create("r8")

repositories {
    google { content { includeGroup("com.android.tools") } }
}

dependencies {
    add(r8.name, "com.android.tools:r8:8.13.19")
}

val platform = providers.provider {
    val sdk = System.getenv("ANDROID_HOME") ?: System.getenv("ANDROID_SDK_ROOT")
        ?: error("Set ANDROID_HOME to the Android SDK to build the mobile jar")
    file("$sdk/platforms").listFiles().orEmpty()
        .filter { it.resolve("android.jar").isFile }
        .maxByOrNull { it.name.removePrefix("android-").substringBefore('.').toIntOrNull() ?: 0 }
        ?.resolve("android.jar") ?: error("Install an Android SDK platform under $sdk/platforms")
}

val program = layout.buildDirectory.file("android/program.zip")

val compileDex = tasks.register<JavaExec>("compileModDex") {
    classpath = r8
    mainClass.set("com.android.tools.r8.D8")
    maxHeapSize = "768m"
    val jar = tasks.named<Jar>("jar").flatMap { it.archiveFile }
    val game = configurations.getByName("compileClasspath") - configurations.getByName("runtimeClasspath")
    inputs.file(platform)
    inputs.file(jar)
    inputs.files(game)
    outputs.file(program)
    doFirst {
        args("--release", "--min-api", "24", "--lib", platform.get())
        game.forEach { args("--classpath", it) }
        args("--output", program.get().asFile, jar.get().asFile)
    }
}

tasks.register<Jar>("clientJar") {
    dependsOn(compileDex)
    archiveClassifier.set("client")
    from(zipTree(tasks.named<Jar>("jar").flatMap { it.archiveFile })) { exclude("META-INF/MANIFEST.MF") }
    from(zipTree(program)) { include("classes.dex") }
}
