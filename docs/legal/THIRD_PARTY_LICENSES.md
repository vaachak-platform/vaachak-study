# S06-FINAL-F02 — third-party attribution

**Status: reviewed inventory; distribution clearance pending.** Owner approved L01–L06, MIT for original code, Copyright (c) 2026 Piyush Daiya. This does not change upstream licensing.

Qualified main: `89512db7e6b239588c5f6c3b94596aa91f5da5ad`. F02.1-R1 evidence SHA-256: `86bf7fceca7ee9a3697dc492bfafe9c39ca3acd07e3834c2a5d854533f49953f`. Verified 243 evidence fingerprints; exact 150 runtime coordinates, 107 runtime artifacts with unchanged historical hashes, 43 metadata-only/no-artifact coordinates, and two desugaring artifacts. No dependencies upgraded. The 109 artifact records are an input inventory, not a final APK SBOM.

## Preserved evidence

The S02.4 ledger and notice index remain byte-for-byte unchanged in `study/src/main/assets/third-party-s024/`. See `RELEASE_RUNTIME_ARTIFACTS.tsv` for the R1 artifact identities, recovered notice hashes, and embedded archive/native entries. Six distinct recovered notice files: five previously preserved and one additional R8 configuration license. The upstream Readium 3.1.2 license remains preserved. The historical ledger has 141 declared Apache-2.0, five family-inferred Apache-2.0, three BSD-3-Clause and one MIT runtime coordinate. Cached POMs are incomplete and must not be mistaken for complete license evidence.

## Desugaring

`com.android.tools:desugar_jdk_libs:2.1.5` declares GPLv2 with the Classpath Exception in its POM. The configuration artifact declares BSD-3-Clause and its recovered R8 copyright/license is preserved verbatim. The exact upstream license blob `8b400c7ab81b7b18baff3f81d597f5e511883134` is pinned to [the version preparation commit](https://github.com/google/desugar_jdk_libs/commit/73170c345e6a762fc6a1f0301bb15218850023ef). This is a version-matched source candidate, not proof of exact correspondence to the published Maven binary. Independent Vaachak code retains MIT under the applicable exception; any distributed covered library code requires its own license and applicable corresponding source. Inspect the final minified APK for included desugared code; if included, establish the exact corresponding source, build/installation material and equivalent-access distribution (or another reviewed GPLv2-compliant mechanism). A mutable upstream link alone is not sufficient evidence. No signing or publication permission is implied.

## Remaining release gates

- Verify component-specific notices for Apache artifacts and Guava listenablefuture's missing direct license declaration. Preserve applicable copyright and NOTICE material, not merely a generic license text.
- Recover missing exact metadata where needed; distinguish platform/BOM metadata from packaged code. Review relocated protobuf and Emoji2 repackaged JAR, native libraries, and generated/desugared code.
- Verify complete original Gutenberg terms and fixture provenance; preserve bytes and exclude test-only content from the production APK.
- Inspect exact release APK for packaged assets, notice hashes and actual retained code; review distribution package and source obligations before publication.
- The prior attribution bundle explicitly remains partial. Do not claim legal clearance on the basis of this record.

### Artifacts with no recovered embedded notice entry (44)

- `com.android.tools:desugar_jdk_libs:2.1.5`
- `androidx.arch.core:core-common:2.2.0`
- `androidx.arch.core:core-runtime:2.2.0`
- `androidx.autofill:autofill:1.0.0`
- `androidx.concurrent:concurrent-futures:1.1.0`
- `androidx.customview:customview-poolingcontainer:1.0.0`
- `androidx.customview:customview:1.0.0`
- `androidx.documentfile:documentfile:1.0.0`
- `androidx.dynamicanimation:dynamicanimation:1.0.0`
- `androidx.emoji2:emoji2:1.4.0`
- `androidx.fragment:fragment:1.5.1`
- `androidx.graphics:graphics-path:1.0.1`
- `androidx.interpolator:interpolator:1.0.0`
- `androidx.legacy:legacy-support-core-utils:1.0.0`
- `androidx.loader:loader:1.0.0`
- `androidx.localbroadcastmanager:localbroadcastmanager:1.0.0`
- `androidx.print:print:1.0.0`
- `androidx.startup:startup-runtime:1.1.1`
- `androidx.tracing:tracing:1.2.0`
- `androidx.versionedparcelable:versionedparcelable:1.1.1`
- `androidx.viewpager:viewpager:1.0.0`
- `com.google.code.findbugs:jsr305:3.0.2`
- `com.google.dagger:dagger-lint-aar:2.57.2`
- `com.google.dagger:dagger:2.57.2`
- `com.google.dagger:hilt-android:2.57.2`
- `com.google.dagger:hilt-core:2.57.2`
- `com.google.guava:listenablefuture:1.0`
- `com.jakewharton.timber:timber:5.0.1`
- `com.mcxiaoke.koi:core:0.5.5`
- `com.squareup.okio:okio-jvm:3.9.1`
- `javax.inject:javax.inject:1`
- `org.jetbrains.kotlin:kotlin-android-extensions-runtime:2.1.21`
- `org.jetbrains.kotlin:kotlin-parcelize-runtime:2.1.21`
- `org.jetbrains.kotlin:kotlin-reflect:2.1.21`
- `org.jetbrains.kotlin:kotlin-stdlib:2.3.10`
- `org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2`
- `org.jetbrains.kotlinx:kotlinx-coroutines-core-jvm:1.10.2`
- `org.jetbrains.kotlinx:kotlinx-datetime-jvm:0.7.1`
- `org.jetbrains.kotlinx:kotlinx-serialization-core-jvm:1.8.1`
- `org.jetbrains.kotlinx:kotlinx-serialization-json-jvm:1.8.1`
- `org.jetbrains:annotations:23.0.0`
- `org.jspecify:jspecify:1.0.0`
- `org.readium.kotlin-toolkit:readium-shared:3.1.2`
- `org.readium.kotlin-toolkit:readium-streamer:3.1.2`

### Coordinates with no cached POM (23)

- `androidx.lifecycle:lifecycle-common-java8:2.10.0`
- `androidx.lifecycle:lifecycle-common-jvm:2.10.0`
- `androidx.lifecycle:lifecycle-common:2.10.0`
- `androidx.lifecycle:lifecycle-livedata-core-ktx:2.10.0`
- `androidx.lifecycle:lifecycle-livedata-core:2.10.0`
- `androidx.lifecycle:lifecycle-livedata:2.10.0`
- `androidx.lifecycle:lifecycle-process:2.10.0`
- `androidx.lifecycle:lifecycle-runtime-android:2.10.0`
- `androidx.lifecycle:lifecycle-runtime-compose-android:2.10.0`
- `androidx.lifecycle:lifecycle-runtime-compose:2.10.0`
- `androidx.lifecycle:lifecycle-runtime-ktx-android:2.10.0`
- `androidx.lifecycle:lifecycle-runtime-ktx:2.10.0`
- `androidx.lifecycle:lifecycle-runtime:2.10.0`
- `androidx.lifecycle:lifecycle-viewmodel-android:2.10.0`
- `androidx.lifecycle:lifecycle-viewmodel-ktx:2.10.0`
- `androidx.lifecycle:lifecycle-viewmodel-savedstate-android:2.10.0`
- `androidx.lifecycle:lifecycle-viewmodel-savedstate:2.10.0`
- `androidx.lifecycle:lifecycle-viewmodel:2.10.0`
- `androidx.savedstate:savedstate-android:1.4.0`
- `androidx.savedstate:savedstate-compose-android:1.4.0`
- `androidx.savedstate:savedstate-compose:1.4.0`
- `androidx.savedstate:savedstate-ktx:1.4.0`
- `androidx.savedstate:savedstate:1.4.0`

## F02.3-R1 recovery and final-artifact gate

Recovery archive SHA-256 `0f172a263dce4b93431d4f065833c01f33d1c6f316cec6962fcc8be56bb09db0`; 109/109 evidence fingerprints verified. 59/60 targeted source archives recovered (37 cached exact matches, 22 downloads); 83 distinct headers covering 1,688 source files, two distinct recovered notice texts; 23/23 missing POMs recovered, all explicitly declare Apache-2.0. The five formerly inferred AndroidX entries now have direct POM evidence. Historical ledger unchanged. The exact recovered bytes and provenance index are packaged in `study/src/main/assets/third-party-s024/recovered-upstream-notices.txt` and `recovered-upstream-index.json`.

Source recovery returned HTTP 404 for `com.google.dagger:dagger-lint-aar:2.57.2`. No headers or notice entries were recovered for customview-poolingcontainer, Timber, Koi, or either coroutines artifact in this run. These are evidence limitations, not license reclassifications. Some source jars may be partial or contain samples; no proof of exact binary correspondence follows from matching coordinates.

Relocated DataStore protobuf (523 class entries) still needs the complete applicable copyright notice; recovered BSD terms alone omit an explicit copyright line. Emoji2 repackaged flatbuffer JAR (49 classes) requires applicable upstream attribution; Guava listenablefuture (one class) has recovered source header evidence. Verify native libraries and other embedded/generated code. Confirm all required notices, including for retained components without recovered notices, before distribution.

Source candidate `desugar_jdk_libs` commit `73170c345e6a762fc6a1f0301bb15218850023ef`, version 2.1.5, SHA-256 `cf0b48cb046b6517ed8e2a816c125116a907e13e48e341882ba6f4016a155d9f` (10,158 entries including 9,124 files) retained outside Git. It contains LICENSE, ADDITIONAL_LICENSE_INFO, ASSEMBLY_EXCEPTION and Bazel build material. Additional licensing documents are packaged verbatim. This is not proof of corresponding source; inspect minified release APK and R8 mapping/usage for retained covered library code, review source/build correspondence and distribution obligations if retained. If code absence cannot be established, treat the source obligation as open. Do not publish solely on this record.

Engineering licensing merge may proceed subject to owner acceptance and CI; distribution clearance is separate. No dependency or application behavior change.
