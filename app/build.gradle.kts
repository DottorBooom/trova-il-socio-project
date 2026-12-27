import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Raising this and pushing to main publishes a new release.
val appVersion = "1.3.0"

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
        // Android 9: the first version that lets an app change its signing key. See signing/sign.sh.
        minSdk = 28
        targetSdk = 37
        // 1.2.3 becomes 10203: Android accepts an update only if this number grows.
        versionCode = appVersion.split(".").fold(0) { code, part -> code * 100 + part.toInt() }
        versionName = appVersion
        buildConfigField("String", "ENGINE_COMMIT", "\"${engineCommit.get()}\"")
    }

    buildFeatures { buildConfig = true }

    // The language can be changed inside the app, so both are always installed.
    bundle { language { enableSplit = false } }

    buildTypes {
        release {
            optimization { enable = true }
            // The debug key of this computer. The workflow signs published APKs again with the real one.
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
