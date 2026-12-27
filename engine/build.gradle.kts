import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.jvm)
}

// Java 17 bytecode, so that the Android app can consume this module.
kotlin {
    jvmToolchain(21)
    explicitApi()
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
        allWarningsAsErrors = true
    }
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

dependencies {
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.kotlin.test)
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.launcher)
}

tasks.test {
    useJUnitPlatform()
    testLogging {
        events("failed", "skipped")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}

fun registerTool(name: String, mainClassName: String, about: String) =
    tasks.register<JavaExec>(name) {
        group = "verification"
        description = about
        classpath = sourceSets.test.get().runtimeClasspath
        mainClass = "io.github.dottorbooom.trovailsocio.engine.simulation.$mainClassName"
    }

registerTool("simulate", "SimulationKt", "Measures how often the estimate finds the partner in bot games.")
registerTool("benchmark", "BenchmarkKt", "Measures the time and the noise of the estimate.")
registerTool("recordEstimates", "Record", "Writes the estimates of bot games to a file.")
registerTool("evaluateEstimates", "Evaluate", "Compares recorded versions of the estimate on the same games.")
registerTool("decideRelease", "Decide", "Applies the rule of docs/third-bot-protocol.md to recorded estimates.")
registerTool("describeMixedTable", "Describe", "Compares recorded versions by kind of call, caller and partner.")
registerTool("fingerprintGames", "Fingerprint", "Prints a digest of bot games, to check that two versions see the same ones.")
registerTool("replayGames", "Replay", "Repeats the estimates of exported games and compares them, bit by bit.")
