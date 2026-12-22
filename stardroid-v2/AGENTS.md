# stardroid-v2 — Agent Notes

Context for AI coding assistants working in `stardroid-v2/`, the active rewrite (Kotlin only,
GPLv3). See the repository root [AGENTS.md](../AGENTS.md) for branching, worktrees, and other
cross-cutting conventions.

v2's build floor is **minSdk 28** (compileSdk/targetSdk 36), but Android 9 (API 28) is
best-effort only and not officially supported — v1 remains the supported Android 9 option.
Write code assuming **API 29+ (Android 10+)** is available; do not add version guards or other
compatibility work for API 28. The moment a change genuinely needs an API 29+ feature, raise
`minSdk` back to 29 rather than working around it (see D9 in
[`docs/design/build-and-tooling.md`](docs/design/build-and-tooling.md)). Do not "correct" v2's
minSdk back to 26.

## Code Style

Every new `.kt` file must begin with this GPLv3 short header:

```
/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
```

Follow the [Google Kotlin Style Guide](https://developer.android.com/kotlin/style-guide):

- 100 character line wrap
- No `m`-prefix on properties — this convention is obsolete
- Prefer idiomatic Kotlin (`val`, data classes, extension functions, expression bodies) over
  Java-style translations

**Linting:** `./gradlew ktlintCheck` enforces the 100-character limit and Google Kotlin Style
Guide across all v2 modules (ktlint-gradle 14.2 also lints the Android modules that use AGP's
built-in Kotlin). Run `./gradlew ktlintFormat` to auto-fix most violations before committing.
Inline trailing comments (`foo, // note`) inside argument/parameter lists are not allowed by ktlint —
place comments on their own line above the element instead.

## Licensing

The v2 rewrite uses a **split-license** structure to keep the code open-source and F-Droid
compatible while protecting branding assets from copycat clones.

| Artifact | License | Owner |
|---|---|---|
| All `.kt` source code in this module | GPLv3 (+ a section 7 app-store permission) | Penterakt LLC and contributors |
| Functional resources — strings, translations, themes, layouts, UI artwork | GPLv3 | Penterakt LLC and contributors |
| GLSL shader sources (`render/gles3/src/main/assets/shaders/`) | GPLv3 | Penterakt LLC and contributors |
| Brand assets enumerated in `ASSET-LICENSES.txt` `[arr]` | All Rights Reserved | Penterakt LLC |
| Assets inherited from v1 (`[apache-v1]`) | Apache-2.0 | Varies — see `NOTICE.md` |
| Scientific data and imagery (`[third-party]`) | Its own terms — public domain **or CC BY 4.0** | N/A |

**Rules for new assets and code:**
- Every new `.kt` file must carry the GPLv3 short header shown in the Code Style section above.
- **Shaders are code, not assets.** They live under `assets/` only because that is how Android
  ships a text file, and they are GPLv3 like the Kotlin beside them. `tools/check_asset_licenses.py`
  scans `app/src/main` only, so they need no `ASSET-LICENSES.txt` entry — the row above is here
  so "anything in assets/" is not read the other way.
- **Every new asset must be classified in `ASSET-LICENSES.txt` before it can
  merge.** `tools/check_asset_licenses.py` runs in CI and fails on anything unclassified.
  Put the file wherever it belongs functionally, then add its path to the right section:
  `[arr]` (you drew it *and* it is brand identity), `[gpl]` (you drew it, functional),
  `[apache-v1]` (inherited from v1), `[third-party]` (external).
- **Do not put an asset in `[arr]` unless it is unambiguously our own brand artwork.** The
  previous rule reserved two whole directories, which asserted ownership over 2,285
  community-contributed translations and every string resource — an over-claim that also
  contradicted the GPLv3 grant, since those files are Corresponding Source.
- Do **not** place scientific datasets or third-party assets in `[arr]`.
- There is no "branding directory". Asset location carries no licence meaning at all — put a
  file where it belongs functionally, and let `ASSET-LICENSES.txt` say what it is.
- `LICENSE.md` is the authoritative notice; `NOTICE.md` records Apache-2.0
  ancestry; `CLA.md` (repo root) governs contributions.

Exactly two documents govern asset licensing: `LICENSE.md` (the terms) and
`ASSET-LICENSES.txt` (the list). `NOTICE.md` records the Apache-2.0 ancestry.
Do not add a third notice — per-directory notices are what let the old claim drift.

## Key Files

- `docs/design/` — per-area design docs; `docs/README.md` tracks implementation status.
- **The full module list** — every module, its convention plugin, its dependencies, what it
  holds — is the module graph in `docs/design/build-and-tooling.md`. It is the only full list;
  the notes below and the README go by folder. When you add, remove or rewire a module, update
  that table in the same change.
- `core/*`, `render/api` — pure Kotlin **Multiplatform** modules (JVM + iOS), shared with the
  iOS port. No Android SDK anywhere, and no JDK in common code: production code goes in
  `src/commonMain`, tests in `src/commonTest` using `kotlin.test` plus `:core:testing`'s
  Truth-shaped `assertThat` (Truth itself is JVM-only). JVM-only code needs an
  `expect`/`actual` with the JVM side in `src/jvmMain`.
- `data/` — the Room catalog store, also **Multiplatform** (Android + iOS) but not pure: the
  database, DAOs and repository are in `src/commonMain`, and Android-only code (building the DB
  from the APK asset, the satellite fetcher) is in `src/androidMain`. Never add a SQLite driver
  to `commonMain` — Android must keep the platform SQLite (D127). Catalog tests in
  `src/commonTest` run as Android instrumented tests and on the iOS simulator.
- `shared/` — the app's middle layer, used by both apps: the screens (`shared/ui`, Compose
  Multiplatform per D134), their ViewModels, the sky layers, the app's state contracts and
  controllers, notification planning, and test fakes. The same rules as `core/*`: no Android SDK
  and no JDK in common code, tests in `commonTest`. `shared/ui`'s strings are Android-format
  resources under `src/commonMain/res`, and `tm` translates them like `app/`'s.
- `app-ios/` + `ios/SkyMap/` — the iOS app, in two halves: `app-ios/` is its Kotlin (the
  `SkyMapKit` framework: wiring, iOS platform edges, the Compose root), and `ios/SkyMap/` is the
  XcodeGen Swift shell that links it. `ios/RendererHarness/` does the same for
  `render/metal-harness`. See `ios/README.md` to build and run them.
- `render/api` — pure renderer contract + shared projection and vertex builders;
  `render/gles1` — a GLES1 backend written to match v1's rendering behaviour (an independent
  implementation, not a port; see `NOTICE.md`); `render/metal` — the iOS backend, Kotlin/Native
  calling Metal, with its shaders in `render/metal/shaders/*.metal` (render-metal.md).
  **The `.metal` shaders are hand-transcribed from `render/gles3`'s GLSL, not generated: a change
  to either must be mirrored in the other** (including constants — `MetalShaderConstantParityTest`
  catches only some drift). The Kotlin in `render/api` is the golden reference for shared maths.
- `app/` — the Android app: `MainActivity` and the nav host over `shared/ui`'s screens, Hilt
  wiring, sensors, location, camera, widgets, notifications, the `gms`/`fdroid` flavors.
- `konsist/` — architecture-gate tests enforcing the pure/Android module boundary (D20).
- `build-logic/` — Gradle convention plugins; a module's plugin decides which platforms it
  builds for (table in `docs/design/build-and-tooling.md`).

## Translations

v2's translation pipeline is now live (`.tmconfig.toml` + the `tm` CLI, same tool as v1) —
this supersedes the root `AGENTS.md` note that translations happen later via a separate
pipeline; that note was written before this was wired up.

- `tm languages` — coverage summary per locale. `tm coverage <locale>` — per-file detail.
- `.tmconfig.toml`'s `primary_languages` list is the 28 **core** languages v2 ships
  officially. `ca` (Catalan), `hu` (Hungarian) and `ru` (Russian) exist as partial/legacy
  locale directories but are **intentionally excluded** from core — do not treat their low
  coverage as a bug or try to backfill them.
- Any change to translatable content (`whatsnew.xml`, `strings.xml`, `credits.xml`,
  `help.xml`, `eula.xml`, the fastlane changelog, or catalog `source-data/` content covered
  by `.tmconfig.toml`'s `[[sources]]`) goes stale in every locale's translation the moment
  the English source changes.
- **Never run `tm translate` without asking first.** It calls out to an LLM provider and
  rewrites files across all 28 locales, so it is the maintainer's call, not an automatic
  step. When a change leaves translations stale, say so, say roughly how many strings are
  affected, and propose the command — then wait:
  ```bash
  tm translate --all-primary --include-stale
  ```
  This is normally a handful of strings (the ones you just touched, plus anything newly
  added since the last run), not a large backlog. Once approved and run, verify with
  `tm languages` — all 28 primary locales should read 100% coverage, 0 stale.
- **Run `tm` from the checkout you are editing, and never export `TM_PROJECT_ROOT` globally.**
  `tm` serves more than one project, and the variable overrides the current directory, so with
  it set, `tm translate` from a worktree silently writes into whichever checkout it names
  (the main one, with stale English). Unset, `tm` uses the directory you are in. If you find it
  exported, pass `tm -p "$PWD" ...` and dry-run first. See `skymap.release` Step 4.
- Read-only commands (`tm languages`, `tm coverage`, `tm validate`) need no permission; run
  them freely to work out what a change actually left stale. Deleting strings usually
  leaves nothing to translate at all — coverage stays at 100% because there is no new
  English source — so check before assuming a run is needed.

## Sharing

Settings → Sharing (`Settings.sharingEnabled`, default on) turns off everything that sends
content out of the app. Any new share feature must hide its entry point when it is off — gate on
it in addition to any experiment flag — and never launch a share sheet while it is off. See
`docs/design/social-sharing.md`.

## Privacy

[`PRIVACY_POLICY.md`](../PRIVACY_POLICY.md) says what the app collects and which services it
talks to, and the stores' privacy forms must agree with it. **Update the policy in the same
change** whenever you:

- add, remove or repurpose an analytics event, parameter or user property
  (`AnalyticsEvents.kt`), or log anything typed by the user;
- add a network request to a host the policy doesn't name, or send new data to one it does
  (Geoapify, CelesTrak, Firebase, Remote Config);
- add an SDK that collects data, or request a new permission or a more precise location;
- change what the Settings opt-out controls, or what is recorded before the terms are accepted.

Also check what the change touches around it: the in-app terms text (`eula.xml`), `TERMS.md`
section 3, the iOS privacy manifest (`PrivacyInfo.xcprivacy`) and the Play Data safety and App
Store privacy answers. Say in the PR description that you checked. The policy's date line
(`Last Updated`) changes with it.

## Testing

`./gradlew check` from the module root runs unit tests (JUnit 5 + Truth), ktlint, and the
Konsist architecture gate — it must pass before any commit. The shared modules' tests run on
the JVM and, on a Mac with Xcode installed, on the iOS simulator too; without Xcode the iOS
test tasks are skipped with a warning. Instrumented tests
(`./gradlew connectedDebugAndroidTest connectedAndroidDeviceTest`, including the D19 renderer
perf smoke gate; the second name is `:data`'s, as a multiplatform module) need an emulator or
device; CI runs both suites on every PR (`.github/workflows/android.yml`). Pure
modules must stay testable without Android.
