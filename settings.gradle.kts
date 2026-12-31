pluginManagement {
    includeBuild("build-logic")
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
}

rootProject.name = "xcore"

include(
    ":libs:flubundle",
    ":libs:msav",
    ":libs:crucible",
    ":libs:cloud-mindustry:lib",
    ":libs:cloud-mindustry:example-plugin",
    ":libs:xcore-scene",
    ":libs:xcore-scene:example-plugin",
    ":libs:xcore-ui",
    ":libs:xcore-ui-kit",
    ":libs:mindustry-testkit:core",
    ":libs:mindustry-testkit:ui",
    ":libs:mindustry-testkit:fixtures",
    ":protocol",
    ":mods:admin-tools",
    ":plugins:xcore",
    ":plugins:tilelogger",
    ":plugins:tilelogger:native",
    ":services:map-renderer",
)
