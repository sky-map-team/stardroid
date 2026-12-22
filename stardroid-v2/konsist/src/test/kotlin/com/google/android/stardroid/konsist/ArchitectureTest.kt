/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.konsist

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.verify.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Enforces the pure/Android boundary, the inward-only dependency rule (D20), and the
 * `:render:gles3` sibling-backend boundary (render-gles3.md §2).
 *
 * The structural guarantee for the pure/Android checks is that pure modules apply
 * `skymap.pure-kmp` (Kotlin Multiplatform, whose commonMain sees neither the Android SDK nor the
 * JDK) or, for the JVM build tools, `skymap.pure-kotlin` (a `kotlin("jvm")` module with no Android
 * SDK on the classpath), so `import android.*` cannot even compile. Those tests are the
 * belt-and-braces gate that also catches a module accidentally switched to an Android plugin, and
 * document the rule as an executable spec. `:render:gles3` has no such structural backstop — both it and `:render:gles1`
 * are ordinary Android library modules, so nothing stops one importing the other's internals by
 * hand, and this gate is the only thing that would catch it.
 */
class ArchitectureTest {
    private val pureModuleSource =
        // Leading `(?:.*/)?` (not `.*/`) so the gate matches whether Konsist yields absolute or
        // repo-relative paths.
        Regex(
            """(?:.*/)?(core/(math|astronomy|catalog|events|testing)|render/(api|testscene)""" +
                """|data/generator|shared/(model|testing))/src/.*\.kt$""",
        )

    private fun pureModuleFiles() =
        Konsist.scopeFromProject().files
            // Normalize separators so the gate also works on Windows checkouts.
            .filter { pureModuleSource.matches(it.path.replace('\\', '/')) }

    @Test
    fun `architecture gate actually scans pure module files`() {
        // Guards against a vacuous pass if the path filter ever stops matching (e.g. a layout
        // change): the two checks below are only meaningful if they have files to inspect.
        assertTrue(pureModuleFiles().isNotEmpty()) {
            "Architecture gate found no pure-module sources to scan — check pureModuleSource."
        }
    }

    // AndroidX libraries that are Kotlin Multiplatform — JVM and iOS builds, no Android SDK —
    // despite the name, so a pure module may use them. Each must also compile for the pure
    // modules' JVM and iOS targets, which the build itself checks.
    private val multiplatformAndroidx =
        listOf(
            // DataStoreSettings / DataStoreStartupState in :shared:model (iOS port phase 4).
            "androidx.datastore.core.",
            "androidx.datastore.preferences.core.",
        )

    @Test
    fun `pure modules do not import the Android framework`() {
        pureModuleFiles().assertFalse { file ->
            file.hasImport { import ->
                import.name.startsWith("android.") ||
                    (
                        import.name.startsWith("androidx.") &&
                            multiplatformAndroidx.none { import.name.startsWith(it) }
                    ) ||
                    // Catch any Android-only library — Google (Play Services, Material) and
                    // third-party Android variants (kotlinx.coroutines.android, rxandroid, …) —
                    // while still allowing our own `com.google.android.stardroid.*` packages.
                    (
                        (import.name.contains(".android.") || import.name.endsWith(".android")) &&
                            !import.name.startsWith("com.google.android.stardroid.")
                    )
            }
        }
    }

    @Test
    fun `pure modules do not depend on Android-only modules`() {
        // The :app module's namespace is the package root `com.google.android.stardroid` (no
        // `.app` segment), so denylisting specific Android-module packages would silently miss
        // app classes such as `com.google.android.stardroid.activities.*`. Allow-list instead:
        // every in-project import from a pure module must resolve to one of the pure packages.
        val allowedPureModulePackages =
            listOf(
                "com.google.android.stardroid.math.",
                "com.google.android.stardroid.astronomy.",
                "com.google.android.stardroid.catalog.",
                "com.google.android.stardroid.events.",
                "com.google.android.stardroid.render.api.",
                // :shared:model, the app's state contracts and controllers shared with iOS.
                "com.google.android.stardroid.settings.",
                "com.google.android.stardroid.startup.",
                "com.google.android.stardroid.time.",
                "com.google.android.stardroid.location.",
                "com.google.android.stardroid.analytics.",
                "com.google.android.stardroid.clouds.",
                "com.google.android.stardroid.sensors.",
                "com.google.android.stardroid.testscene.",
                // :core:testing's assertions, for the pure modules' test sources.
                "com.google.android.stardroid.testing.",
            )
        pureModuleFiles().assertFalse { file ->
            file.hasImport { import ->
                import.name.startsWith("com.google.android.stardroid.") &&
                    allowedPureModulePackages.none { import.name.startsWith(it) }
            }
        }
    }

    // Every source set of the multiplatform modules except the JVM-only ones: jvmMain and jvmTest
    // in the pure modules, and the Android ones (androidMain, androidHostTest, androidDeviceTest)
    // in :data and the :shared modules with an Android target.
    private val sharedModuleCommonSource =
        Regex(
            """(?:.*/)?((core/[a-z]+|render/(api|testscene))/src/(?!jvm)|data/src/(?!android)|""" +
                """shared/[a-z]+/src/(?!jvm|android))[A-Za-z]+/.*\.kt$""",
        )

    private fun sharedModuleCommonFiles() =
        Konsist.scopeFromProject().files.filter {
            sharedModuleCommonSource.matches(it.path.replace('\\', '/'))
        }

    @Test
    fun `shared modules keep JVM-only APIs out of common code`() {
        // The iOS targets compile these source sets, so the compiler already rejects a JDK import
        // there; this documents the rule and catches a platform class sneaking into commonMain
        // should a source set ever gain a JVM dependency. JDK code belongs in jvmMain, behind an
        // expect/actual (as NameNormalizer's canonical decomposition is).
        val files = sharedModuleCommonFiles()
        assertTrue(files.isNotEmpty()) {
            "Shared-module gate found no common sources to scan — check sharedModuleCommonSource."
        }
        files.assertFalse { file ->
            file.hasImport { import ->
                import.name.startsWith("java.") || import.name.startsWith("javax.")
            }
        }
    }

    @Test
    fun `shared code uses only names Kotlin Native accepts`() {
        // Kotlin/Native rejects characters in backtick names that the JVM allows — so far a comma
        // and parentheses have both come up — and Linux CI never compiles the iOS targets, so a
        // test added from an Android-only workflow would otherwise fail only later, on macOS.
        // Letters, digits, spaces, hyphens and apostrophes are known to be safe everywhere.
        val backtickName = Regex("fun `([^`]*)`")
        val rejected =
            sharedModuleCommonFiles().flatMap { file ->
                backtickName.findAll(file.text)
                    .map { it.groupValues[1] }
                    .filter { name -> name.any { !it.isLetterOrDigit() && it !in " -'" } }
                    .map { "${file.name}: `$it`" }
                    .toList()
            }
        assertTrue(rejected.isEmpty()) {
            "Rename these for Kotlin/Native (a comma becomes \" - \"):\n" +
                rejected.joinToString("\n")
        }
    }

    private val gles3ModuleSource =
        Regex("""(?:.*/)?render/gles3/src/.*\.kt$""")

    // The one allowed caller (render-gles3.md §2 — the backend is selected at MainActivity's
    // construction site): every :app source set (main, debug, gms, fdroid, test, androidTest).
    private val appModuleSource =
        Regex("""(?:.*/)?app/src/.*\.kt$""")

    private fun gles3ModuleFiles() =
        Konsist.scopeFromProject().files.filter {
            gles3ModuleSource.matches(it.path.replace('\\', '/'))
        }

    // Everything that could import gles3's internals if the boundary ever slipped: every file
    // outside both :render:gles3 itself and :app. Built as an explicit exclusion of the two
    // known-allowed regexes rather than one combined pattern with a negative lookahead — a
    // lookahead only constrains the characters immediately at that position, and backtracking
    // on the greedy `.*` prefix can hop past a literal "app/" segment and still satisfy it from
    // a different split point (confirmed: an earlier version of this rule let
    // `app/src/main/kotlin/.../RendererBackends.kt` slip through, because `.*` backtracked to
    // stop one directory short of "app/", leaving "app/" itself outside the lookahead's view
    // while a *later* "/src/" in the same path still satisfied the rest of the pattern).
    private fun nonGles3AppFiles() =
        Konsist.scopeFromProject().files.filterNot { file ->
            val path = file.path.replace('\\', '/')
            gles3ModuleSource.matches(path) || appModuleSource.matches(path)
        }

    @Test
    fun `gles3 boundary gate actually scans gles3 and app files`() {
        assertTrue(gles3ModuleFiles().isNotEmpty()) {
            "gles3 boundary gate found no :render:gles3 sources to scan — check gles3ModuleSource."
        }
        assertTrue(nonGles3AppFiles().isNotEmpty()) {
            "gles3 boundary gate found no non-gles3 sources to scan — check the exclusion regexes."
        }
    }

    @Test
    fun `render gles3 does not import render gles1`() {
        // The two backends are siblings behind the same SkyRenderer contract, not layers — one
        // reaching into the other's internals (e.g. to avoid duplicating a formula) would be
        // exactly the coupling the sibling-module design was meant to avoid.
        gles3ModuleFiles().assertFalse { file ->
            file.hasImport { import ->
                import.name.startsWith("com.google.android.stardroid.render.gles1.")
            }
        }
    }

    @Test
    fun `nothing outside app depends on render gles3`() {
        // render-gles3.md §2: "nothing may depend on :render:gles3 except :app". Only :app is
        // meant to choose a backend; every other module — including :render:gles1 — must stay
        // ignorant of the sibling's existence.
        nonGles3AppFiles().assertFalse { file ->
            file.hasImport { import ->
                import.name.startsWith("com.google.android.stardroid.render.gles3.")
            }
        }
    }

    // :render:metal itself; its harness, as RendererTestActivity is for the GL backends; and the
    // iOS app (:app-ios), which chooses its renderer as :app chooses between the GL backends.
    private val metalModuleSource =
        Regex("""(?:.*/)?(render/metal(-harness)?|app-ios)/src/.*\.kt$""")

    @Test
    fun `nothing in the Gradle tree depends on render metal`() {
        // D128: :render:metal is the iOS backend, chosen by the iOS app alone (:app-ios, and
        // exercised by its harness), as :app alone chooses between the GL backends. No shared or
        // Android module may reach into it.
        val others =
            Konsist.scopeFromProject().files.filterNot {
                metalModuleSource.matches(it.path.replace('\\', '/'))
            }
        assertTrue(others.isNotEmpty()) { "metal boundary gate found nothing to scan" }
        others.assertFalse { file ->
            file.hasImport { import ->
                import.name.startsWith("com.google.android.stardroid.render.metal.")
            }
        }
    }

    // Every source set of the shared UI module.
    private val sharedUiSource = Regex("""(?:.*/)?shared/ui/src/[A-Za-z]+/.*\.kt$""")

    @Test
    fun `shared UI formats strings as Android does`() {
        // Compose resources' stringResource(resource, *args) replaces only %1$s and %1$d, and the
        // strings also use %.1f, %+.1f, %02d and %%, which it would leave in the text. Shared
        // screens format through formattedStringResource (D137); this catches a call that a
        // screen's move left behind — a rewrite by pattern misses the ones that pick their
        // resource with an expression.
        val files =
            Konsist.scopeFromProject().files.filter {
                sharedUiSource.matches(it.path.replace('\\', '/'))
            }
        assertTrue(files.isNotEmpty()) { "Shared UI gate found no files - check sharedUiSource." }
        val offenders =
            files.flatMap { file ->
                stringResourceCallsWithArguments(file.text).map { "${file.name}: $it" }
            }
        assertTrue(offenders.isEmpty()) {
            "Format these through formattedStringResource:\n" + offenders.joinToString("\n")
        }
    }

    /** The `stringResource(...)` calls in [source] that pass anything after the resource. */
    private fun stringResourceCallsWithArguments(source: String): List<String> {
        // Comments name the call too; whole-line ones only, so "skymap://" in a string survives.
        val text =
            source
                .replace(Regex("""/\*.*?\*/""", RegexOption.DOT_MATCHES_ALL), "")
                .replace(Regex("""(?m)^\s*//.*$"""), "")
        val call = Regex("""(?<![A-Za-z0-9_.])stringResource\(""")
        return call.findAll(text).mapNotNull { match ->
            val open = match.range.last
            var depth = 0
            var topLevelComma = -1
            var index = open
            while (index < text.length) {
                when (text[index]) {
                    '(', '[', '{' -> depth++
                    ')', ']', '}' -> if (--depth == 0) break
                    ',' -> if (depth == 1 && topLevelComma < 0) topLevelComma = index
                    '"' -> index = text.indexOf('"', index + 1).coerceAtLeast(index)
                }
                index++
            }
            val rest = if (topLevelComma < 0) "" else text.substring(topLevelComma + 1, index)
            if (rest.isBlank()) null else text.substring(match.range.first, index + 1).take(80)
        }.toList()
    }
}
