import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Raising this and pushing to main publishes a new release.
val appVersion = "1.1.0"

// The code this build is made from, written in exported games.
val engineCommit = providers.exec { commandLine("git", "describe", "--always", "--dirty", "--exclude=*", "--abbrev=12") }
    .standardOutput.asText.map { it.trim() }

android {
    namespace = "io.github.dottorbooom.trovailsocio"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }
    buildToolsVersion = "37.0.0"

    defaultConfig {
        applicationId = "io.github.dottorbooom.trovailsocio"
        minSdk = 26
        targetSdk = 37
        // 1.2.3 becomes 10203: Android accepts an update only if this number grows.
        versionCode = appVersion.split(".").fold(0) { code, part -> code * 100 + part.toInt() }
        versionName = appVersion
        buildConfigField("String", "ENGINE_COMMIT", "\"${engineCommit.get()}\"")
    }

    buildFeatures { buildConfig = true }

    signingConfigs {
        // A fixed key kept in this private repository, so that every build can update the previous one.
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        release {
            optimization { enable = true }
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    jvmToolchain(21)
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
    }
}

dependencies {
    implementation(project(":engine"))
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.kotlin.test)
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.launcher)
}

tasks.withType<Test>().configureEach { useJUnitPlatform() }

/** Used by the release workflow. */
tasks.register("printVersion") {
    val version = appVersion
    doLast { println(version) }
}
