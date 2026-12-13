// Top-level build file where you can add configuration options common to all sub-projects/modules.

plugins {
    id("com.android.application") version "8.3.2" apply false
    id("com.android.library") version "8.3.2" apply false
    id("org.jetbrains.kotlin.android") version "1.9.22" apply false
    id("com.google.dagger.hilt.android") version "2.48.1" apply false
    id("com.google.devtools.ksp") version "1.9.22-1.0.17" apply false
}

extra["compileSdk"] = 35
extra["minSdk"] = 24
extra["targetSdk"] = 35
extra["compose"] = "1.6.1"
extra["composeCompiler"] = "1.5.8"

tasks.register("clean", Delete::class) {
    delete(rootProject.buildDir)
}