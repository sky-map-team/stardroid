plugins {
    id("skymap.pure-kmp")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            // MeteorShower, LatLong, Ephemeris, Instant all appear in the engine's public API.
            api(project(":core:math"))
            api(project(":core:astronomy"))
            api(project(":core:catalog"))
            // The cloud forecast response, read as a JSON tree (no compiler plugin).
            implementation(libs.kotlinx.serialization.json)
        }
    }
}

// The tonight's-pick simulation (tonight-sheet-redesign.md §6.7) takes minutes and rewrites a
// committed report, so `check` skips it. `./gradlew :core:events:jvmTest -PtonightPickSimulation`
// runs it alone, on the pool :data:generator exports from source-data/. `=false` leaves it off.
val pickSimulation =
    providers.gradleProperty("tonightPickSimulation").orNull.let { it != null && it != "false" }
val pickPool = rootProject.layout.projectDirectory.dir("data/generator/build/pick-pool")
val simulationReport =
    rootProject.layout.projectDirectory.file("docs/design/tonight-pick-simulation.md")

tasks.named<Test>("jvmTest") {
    if (pickSimulation) {
        dependsOn(":data:generator:exportPickPool")
        inputs.dir(pickPool).withPropertyName("pickPool")
            .withPathSensitivity(PathSensitivity.RELATIVE)
        outputs.file(simulationReport).withPropertyName("simulationReport")
        systemProperty("skymap.pickPool", pickPool.asFile.absolutePath)
        systemProperty("skymap.pickSimulationReport", simulationReport.asFile.absolutePath)
        filter.includeTestsMatching("*TonightPickSimulation*")
    } else {
        filter.excludeTestsMatching("*TonightPickSimulation*")
    }
}
