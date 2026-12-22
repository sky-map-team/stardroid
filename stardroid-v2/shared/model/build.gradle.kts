plugins {
    id("skymap.pure-kmp")
}

// The app's state and controllers, shared with the iOS app: the contracts every screen, layer
// and controller programs against (Settings, StartupState, ExperimentConfig, Analytics, the
// location and geocoding edges) and the platform-free controllers over them (TimeController and
// its clocks, LocationController, StartupRouter). The Android implementations of the contracts —
// DataStore, Firebase, the platform location and geocoder services — stay in :app.
kotlin {
    // ReentrantLock is an expect class (the clocks' @Synchronized, made multiplatform); expect/
    // actual classes are still Beta, and warn without this.
    compilerOptions.freeCompilerArgs.add("-Xexpect-actual-classes")

    sourceSets {
        commonMain.dependencies {
            // ViewDirectionMode, LatLong, LayerId and Instant appear in the contracts' signatures.
            api(project(":core:astronomy"))
            api(project(":core:math"))
            api(project(":render:api"))
            // An announcement's language lookup takes a LocaleSpec.
            api(project(":core:catalog"))
            // The cloud forecast's request URL is built from its grid cell.
            implementation(project(":core:events"))
            api(libs.kotlinx.coroutines.core)
            // The announcements payload and seen-state, read as JSON trees (no compiler plugin).
            implementation(libs.kotlinx.serialization.json)
            // DataStoreSettings and DataStoreStartupState. Multiplatform since DataStore 1.1, and
            // already what Android ships (under datastore-preferences), so no new library there.
            api(libs.androidx.datastore.preferences.core)
        }
        commonTest.dependencies {
            implementation(project(":shared:testing"))
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}

// SiteLocalesDriftTest reads the site's locale list, so editing it reruns the test.
val siteLocalesFile = rootProject.layout.projectDirectory.file("../web/src/i18n/locales.ts")

tasks.named<Test>("jvmTest") {
    inputs.file(siteLocalesFile).withPropertyName("siteLocalesFile")
    systemProperty("skymap.siteLocalesFile", siteLocalesFile.asFile.absolutePath)
}
