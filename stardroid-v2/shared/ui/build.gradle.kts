plugins {
    id("skymap.kmp-compose")
}

// The screens both apps draw (D134): Compose Multiplatform, with their strings as Compose
// resources in the Android resource format (the same values-*/ folders, so tm translates them
// as it does :app's). Screens move here from :app one at a time, each bringing its strings.
kotlin {
    android {
        namespace = "com.google.android.stardroid.ui.shared"
        // Host (JVM) tests run commonTest, so the suites run on the JVM and the iOS simulator.
        withHostTestBuilder {}
        // Compose UI tests that must really draw (OffscreenRenderTest); see uiTest below.
        withDeviceTestBuilder {}.configure {
            instrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        }
    }

    // Tests that compose and draw: they need a device on Android and the simulator on iOS, so
    // they can't live in commonTest (which also runs as JVM host tests). One copy of the sources
    // is compiled into both test source sets instead.
    val uiTestSources = "src/uiTest/kotlin"

    sourceSets {
        commonMain.dependencies {
            api(project(":render:api"))
            // The ViewModels' state types the screens draw (D133).
            api(project(":shared:viewmodels"))
            // NFD for the help search's accent folding (the catalog's name search uses it too).
            implementation(project(":core:catalog"))
            implementation(libs.cmp.lifecycle.runtime.compose)
            implementation(libs.cmp.material.icons.core)
        }
        androidMain.dependencies {
            // The notification-permission ask (rememberNotificationPermissionRequest) and system
            // back (SystemBackHandler).
            implementation(libs.androidx.activity.compose)
            implementation(libs.androidx.core.ktx)
            // The location sheet's map (RemoteImage), through the app's ImageLoader.
            implementation(libs.coil.compose)
        }
        iosMain.dependencies {
            // iOS's edge swipe as back (SystemBackHandler), as Android's system back.
            implementation(libs.cmp.ui.backhandler)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(project(":core:testing"))
        }
        getByName("androidHostTest").dependencies {
            implementation(kotlin("test-junit5"))
            runtimeOnly(libs.junit.platform.launcher)
        }
        getByName("androidDeviceTest") {
            kotlin.srcDir(uiTestSources)
            dependencies {
                implementation(kotlin("test-junit"))
                implementation(libs.cmp.ui.test)
                implementation(libs.androidx.test.runner)
                implementation(libs.androidx.test.espresso.core)
                implementation(project.dependencies.platform(libs.androidx.compose.bom))
                implementation(libs.androidx.compose.ui.test.manifest)
            }
        }
        iosTest {
            kotlin.srcDir(uiTestSources)
            dependencies {
                implementation(libs.cmp.ui.test)
            }
        }
    }
}

compose.resources {
    // Public and under the app's package, so :app's Compose code reads `Res.string.x` from here
    // as it reads `R.string.x` from its own resources.
    publicResClass = true
    packageOfResClass = "com.google.android.stardroid.ui.resources"
    generateResClass = always
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

// The device test never reads a resource, and this copy task has no output directory configured
// for the KMP androidLibrary device-test variant, so it fails configuration validation.
// TODO: drop this once AGP/CMP configure the task; a rename makes it silently stop matching.
tasks.matching { it.name == "copyAndroidDeviceTestComposeResourcesToAndroidAssets" }
    .configureEach { enabled = false }
