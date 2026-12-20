// Android 5.0 ships neither java.util.function nor the Java collection defaults. Toxopid's
// stock dexJar does language desugaring only. D8 records the backports this jar actually
// uses and L8 emits just those in classes2.dex (separate from the application by design).
val r8 = configurations.create("r8")
val backports = configurations.create("backports") { isTransitive = false }
val rules = configurations.create("backportRules") { isTransitive = false }

repositories {
    google { content { includeGroup("com.android.tools") } }
}

dependencies {
    add(r8.name, "com.android.tools:r8:8.13.19")
    add(backports.name, "com.android.tools:desugar_jdk_libs:2.1.5")
    add(rules.name, "com.android.tools:desugar_jdk_libs_configuration:2.1.5")
}

val platform = providers.provider {
    val sdk = System.getenv("ANDROID_HOME") ?: System.getenv("ANDROID_SDK_ROOT")
        ?: error("Set ANDROID_HOME to the Android SDK to build the mobile jar")
    file("$sdk/platforms").listFiles().orEmpty()
        .filter { it.resolve("android.jar").isFile }
        .maxByOrNull { it.name.removePrefix("android-").substringBefore('.').toIntOrNull() ?: 0 }
        ?.resolve("android.jar") ?: error("Install an Android SDK platform under $sdk/platforms")
}

val dir = layout.buildDirectory.dir("android")
val config = dir.map { it.file("desugar.json") }
val keep = dir.map { it.file("keep.pro") }
val program = dir.map { it.file("program.zip") }
val library = dir.map { it.file("library.zip") }

fun JavaExec.androidTool(tool: String) {
    classpath = r8
    mainClass.set("com.android.tools.r8.$tool")
    inputs.file(platform)
    inputs.files(rules)
    maxHeapSize = "768m"
    doFirst {
        args("--release", "--min-api", "21", "--lib", platform.get(),
            "--desugared-lib", config.get().asFile)
    }
}

val compileDex = tasks.register<JavaExec>("compileModDex") {
    androidTool("D8")
    val jar = tasks.named<Jar>("jar").flatMap { it.archiveFile }
    val game = configurations.getByName("compileClasspath") - configurations.getByName("runtimeClasspath")
    inputs.file(jar)
    inputs.files(game)
    outputs.files(config, keep, program)
    doLast { check(keep.get().asFile.isFile) }
    doFirst {
        zipTree(rules.singleFile).matching { include("META-INF/desugar/d8/desugar.json") }
            .singleFile.copyTo(config.get().asFile, overwrite = true)
        game.forEach { args("--classpath", it) }
        args("--desugared-lib-pg-conf-output", keep.get().asFile, "--output", program.get().asFile, jar.get().asFile)
    }
}

val compileBackports = tasks.register<JavaExec>("compileModBackports") {
    androidTool("L8")
    dependsOn(compileDex)
    inputs.files(backports, config, keep)
    outputs.file(library)
    doFirst {
        args("--pg-conf", keep.get().asFile, "--output", library.get().asFile,
            backports.singleFile, rules.singleFile)
    }
}

tasks.register<Jar>("clientJar") {
    dependsOn(compileBackports)
    archiveClassifier.set("client")
    from(zipTree(tasks.named<Jar>("jar").flatMap { it.archiveFile })) { exclude("META-INF/MANIFEST.MF") }
    from(zipTree(program)) { include("classes.dex") }
    from(zipTree(library)) {
        include("classes.dex")
        rename("classes.dex", "classes2.dex")
    }
}
