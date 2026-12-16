# Vaachak Study v1.0.0

First planned public production release of Vaachak Study, the offline academic reading and learning companion to Leisure Vaachak.

## Included

- Local PDF and EPUB library, workspaces, metadata editing, exact-copy relink, reading progress, bookmarks and reader tools. PDF text search/extraction requires API 35+; EPUB support is bounded to supported editions.
- Private encrypted Notes and learning records, source-linked notes, basic offline handwriting and fixed-page PDF ink markup, text and ink-only PNG export where supported.
- Flashcards, deterministic spaced review, objective question bank, local practice, timed examinations and attempt history.
- Offline Tutor with manually authored curriculum, prerequisites, lessons, diagnostics, evidence and explicit budgeted study plans. No generated AI content or validated mastery predictions.
- Light, Dark, System and E Ink appearance; adaptive phone bottom navigation and wide navigation rail. Local profiles organize data, not password security boundaries.

## Installation and compatibility

Package: `org.vaachak.reader.study`; version 1.0.0 (code 2); Android 11/API 30 minimum, target API 36. Download `VaachakStudy-v1.0.0-release.apk` and its accompanying `SHA256SUMS.txt` and `THIRD_PARTY_NOTICES.txt` from the GitHub release. Verify the checksum before installing. Use a fresh installation for this first public version; migration from retired development schemas v1–v6 is unsupported. Do not uninstall or clear an older installation containing valuable data without first retaining required originals and available explicit exports. Debug and Leisure have separate application IDs. No sample books or Gutenberg test publications are bundled for users; import your own PDF/EPUB files.

## Privacy and limitations

No INTERNET or network-state permission, no cloud accounts or sync, and no connected AI in this release. Imported documents remain app-private, not independently encrypted by Vaachak. Sensitive Notes and learning records use Keystore-backed authenticated encryption; local device/key loss or uninstall may permanently prevent recovery. Explicit exports are readable outside Study. Logical deletion is not secure erasure. Ordinary reader screenshots remain available; protected screens use selective secure-window/overlay controls. No guarantee against compromised devices, all overlays, or every screenshot/task-snapshot surface.

Physical phone, E Ink hardware, stylus, manual TalkBack/keyboard/contrast and full performance certification are deferred, not passed. Signed acceptance is on API35 phone and E Ink emulators. API30 capture denial is not pixel-redaction proof; historical protected capture anomaly cause remains unresolved. Advanced selection, continuous/crop PDF, OCR, connected AI, sync and expanded research/voice workflows remain future scope. See the repository security and device-support documentation for details.

## Qualification and integrity

- Implementation PR #44 and licensing PR #45 merged. All six qualified main CI workflows passed; official main coverage 83.5%, duplication 0.0%; zero open CodeQL alerts in final reviewed inventory, eight previously reviewed MobSF findings retained, including open tapjacking #2.
- Exact signed production APK: both API35 device profiles passed 16/16 runtime groups; 18/18 protected central 65×65 samples with secure flags, no new crash/ANR events. Strict visual comparison 15/36 exact; 18 phone fixture-name differences and three E Ink Today archived-reference matches explicitly accepted (V01/V02). Original strict results retained.
- Built locally using canonical release script; signed payload preserves all 176 unsigned entries, with three signing metadata additions. Single RSA4096 signer, verified v3 signature and alignment.

Build source commit: `25c3b36ed014c682a748b239184a18221e38dc24`

APK SHA-256: `2ea7d74032bc8512fb16c6c756d55bc525caa7db382788929427a7387c9fbdac`

Signing certificate SHA-256: `f22cec3110586b2e4689726cdb3835c3e198f7a20964befe76ef5c2155d05856`

Original code MIT; third-party terms remain applicable. Read the accompanying `THIRD_PARTY_NOTICES.txt`. Release is subject to final owner authorization and confirmation of applicable redistribution terms. This note is prepared before publication; no claim of public availability is made until published.

## Evidence retention and final dispositions

- F03.1 archive `0c881ed6267ec4be63dc8648c37e59fab6e1a66a2465192eb47ad2369c6c2e2c`; original/rebuilt unsigned SHA-256 `c42eb715d1ebd14277715fd25ff18e3da31fd8ed35c674ad6a7e9c7b2589bbc7`; F03.5-R1 receipt `465d8e106efbbd0e0f8c45e40c4dcb571178e57cc7247e7e7e0cf89a841ceff2`.
- F04 archive `a2dae66bce00a6472d3e519aca6c56f053da6a17c4b840dc503c769521f92820` (815 fingerprints); F04 review `c54c9effe727d82db0a4139bbb40ec4e6561f1ccd6a33fe8a6a98fd5c349b07d`. Owner subsequently approved V01 and V02. Both rotations restored and both emulators shut down. Cold median/max phone 477/525 ms, E Ink 550/852 ms; PSS ~26.5 MiB each, observational only. No signed hot/jank measurements.
- F05.1 `7aee955873fedf33391caa061401e12274ebd7256756e67d02edd3f8d1dd439e`; F05.2 `c9f2fc67173a8718f1dd8679da2a0aca6b010abee071477cbede6b704f0ee811`. No new scanner findings: #2, #99–105 unchanged; retain open. L8 task alone executed, zero output files, empty keep rules; final DEX/R8 showed no j$ definitions/references/mappings. Technical non-retention recommended, not absolute proof of no optimized fragments. Retain version-matched source candidate internally; not certified corresponding source. Emoji2 1.4.0 actual marker FLATBUFFERS_1_12_0; recovered upstream license and Table header identical across tags. Exact historical generated AOSP correspondence unverified; notices retained conservatively.
- All 15 packaged attribution entries preserved; supplemental [notice register](THIRD_PARTY_NOTICES.md) and plain-text release companion contain reviewed texts. Original test fixture paths and hashes unchanged; no exact test-only fixture path/hash match in inspected APK. GitHub source archives may contain test assets and design images; owner must confirm applicable rights, original terms and jurisdiction before publication. No new binary package wrapper. No legal certification or blanket security waiver.

Documentation closeout is separate from the immutable build source; the release tag targets the actual build commit, while updated documentation lives on main. No application/build/CI changes, new signing or emulator reruns are proposed. Publication remains explicitly owner-gated.
