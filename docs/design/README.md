# Approved Vaachak Study UI/UX

**Baseline: V1 — approved by the owner on December 5, 2026.** This approval supersedes the proposal/review status inside the preserved original [design contract](v1/DESIGN_CONTRACT.md). The original review artifact is retained without alteration. Approval covers the proposed navigation, themes, screen structure, responsive behavior and study workflows; it does not certify implemented software or every future interaction detail.

- [Interactive prototype](v1/index.html) — download/open locally in a browser; GitHub may display HTML as source rather than execute it.
- [Original design contract](v1/DESIGN_CONTRACT.md) and [prototype instructions](v1/README.md).
- [Screen-to-deliverable acceptance matrix](SCREEN_MATRIX.md) and [machine-readable contract](contract-v1.json).
- [Local QA procedure](../testing/LOCAL_EMULATOR_QA.md).

The preserved V1 assets are pinned by SHA-256 in the machine-readable contract. Future intentional deviations need an owner-approved new version or explicitly recorded clarification, with associated matrix and tests updated. Do not silently overwrite V1, auto-approve a new golden, or mark deferred features as passing. The app must be tested on actual Android; browser PNGs are references, not Android goldens.

## S01 approved implementation slice

Five icon-and-label primary destinations, pinned header/profile/settings actions, adaptive rail at 720dp (920dp for font scale >=1.3), monochrome Light/Dark/E Ink/System, real local profile and study-goal operations, eight settings categories with narrow drill-down and wide detail pane. Future features use honest unavailable/empty states, not the prototype's synthetic progress. Native QA asserts navigation, layout, visible controls, real data isolation/persistence and theme frame checks, and exports exact candidate identity and design-check evidence. Review native captures before establishing pixel goldens. Larger font, rotation, full screen-specific viewport tests and physical hardware checks are not established by baseline portrait QA alone.

## Native V1 approval — December 5, 2026

The owner approved the R7.2 phone and E Ink visual appearance after review of both 18-frame galleries. The [native manifest](native-v1/manifest.json) pins the 36 original PNGs, source/APK identities and archive hashes. These are regression references for S01 only; do not auto-update. See [native regression procedure](../testing/NATIVE_REGRESSION.md).

## Native S02.3 reader approval — December 6, 2026

See [owner decision](S02_PDF_APPROVAL.md) and [reader manifest](native-s02-reader/manifest.json). R3 adds seven strict reader comparisons per profile to the existing 22; live repeatability remains pending. The S01 and S02.2 references and manifests are unchanged.

## Native S02.4 EPUB approval — December 8, 2026

Owner approved the exact R4.1 phone and E Ink captures. See [acceptance](../testing/S02_EPUB_ACCEPTANCE.md) and [overlay manifest](native-s024-epub/manifest.json). The overlay supersedes only the active document-details reference on each profile and records 28 new EPUB frames. All prior reference files and the V1 contract are retained unchanged.

## Native S02.5 E Ink approval — 2026-12-08

The owner approved the Tools button in the exact native R1 E Ink page-jump capture. [Overlay manifest](native-s025-reader/manifest.json) pins one frame without replacing historical references. Phone S02.5 is unobserved and retains its historical reference; no additional emulator run was authorized for this delivery. See [acceptance](../testing/S02_INTEGRATED_READER_QA.md).

## S02.6 approved E Ink native reconciliation

The merged S02.5 reference chain is preserved (101 pinned PNGs). The S02.6 candidate activates Workspaces and adds document-management controls. Two supplemental modal captures are required for owner review, in addition to the existing 29 exact comparisons. Owner approved eight E Ink overrides and both supplemental captures on 2026-12-08. See [overlay manifest](native-s026-library/manifest.json). The original receipt remains FAIL; archived replay is not a fresh device run. Phone references remain historical. See [candidate acceptance](../testing/S02_LIBRARY_CLOSURE_QA.md).
