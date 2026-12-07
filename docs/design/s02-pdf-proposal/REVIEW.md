# S02.3 — Native PDF reader: architecture and browser UI approval

Baseline: `e3509d1ad4f4191c6e11f50cb2452de32992fbc8` (merged S02.2 PR #13). This is a review-only package, not a repository patch. Open `index.html` locally; all assets and interactions are local. Screenshots are browser examples, not native captures. No real PDF decoder, persistence, or security implementation exists in the prototype.

## Proposed scope

- PDF Open reader / Resume from the existing document-details route; EPUB remains deferred. Keep the Library filter/search/sort/scroll state on return. Pending removal, stale profile, missing/corrupt source must prevent open.
- Page-at-a-time navigation with explicit previous/next, numeric page jump, fit-page default, fit-width and bounded zoom/pan, a focus mode with accessible return to tools. No continuous scrolling across document pages in this first reader increment. Zoom changes rendering, not document content. Preserve original page geometry; dark theme does not invert PDF content by default. Toolbar and error text follow the existing themes and font scale.
- Resume by profile and document ID; persist only the last successfully displayed page. Reuse nullable `readingPosition` with validated versioned encoding `pdf:v1:<zero-based-index>`; reject/clamp out-of-range or malformed values safely. Do not alter schema v2 unless implementation proves a migration necessary. Save position off main thread; guard active profile and pending removal at write time. No claim of reliable save after abrupt process death.
- Locked PDFs, selection/search/extraction, annotations, reflow, OCR, bookmarks, editing, continuous scrolling and EPUB reading are deferred. Native rendering required on API 30–36; API-specific text/password APIs are not a prerequisite. Actual API 30 compatibility must be tested.

## Architecture / trust boundary (proposal)

Main app owns Room, private copies, UI, profile validation, repository, and session orchestration. Isolated bound service owns the untrusted PdfRenderer constructor, page count probe and all page operations. Move S02.2 import PDF preflight into the same isolated service; never retain an in-process fallback. Service declared non-exported with `android:isolatedProcess="true"`; explicitly bind. Verify actual distinct isolated UID and permission restrictions, including application startup behavior (Hilt Application startup in an isolated process must not initialize private DB/credentials). Decide the narrow module/interface layout after a native spike.

Pass only a seekable read-only ParcelFileDescriptor for the authorized private copy/staging file, not a path or a URI or profile data. Close descriptor copies according to ownership; service closes renderer/page/session on release. Validate bounded page index and dimensions in both processes, single in-flight rendering operation per session, generation/request IDs; ignore stale replies after page/profile/route change. Return bounded raster via descriptor/shared-memory transport, not a large inline Binder bitmap. Verify actual API 30 transport, read-only mapping, byte count, dimensions, stride and allocation caps before display. Never grant writes or pass app-private directory access to service. No network permission, credentials, database handles, file provider, or external service export. Do not execute links/scripts/forms or modify source. Re-check session authorization on open/return, close on profile switch/removal/background lifecycle policy. A previously handed descriptor remains readable until closed; explicitly test release and process death.

Starting performance/resource proposals (tune only with measured evidence): 16 MiB per raster, 32 MiB total retained raster budget, one rendering request in flight, 15 s open/render watchdog, no endless retries, no speculative multi-page pre-rendering in E Ink. A watchdog rejects late replies and closes/unbinds/quarantines the session; unbind/coroutine cancellation alone is NOT proof of native interruption or process termination. Demonstrate bounded recovery after wedged service, binder death and low memory before production approval. No unbounded respawn. Do not claim isolation prevents all native exploits or denial of service. Preserve S02.2 import limit and duplicate, staging and removal recovery semantics; handle parser failure as an explicit import failure without exposing incomplete records. Native engine selection remains provisional until real reader workloads are measured.

References: Android PdfRenderer https://developer.android.com/reference/android/graphics/pdf/PdfRenderer ; isolated service declaration https://developer.android.com/guide/topics/manifest/service-element . Android recommends isolating untrusted PDF rendering. These are design references, not proof of implementation.

## Proposed acceptance gates

| Gate | Required evidence |
|---|---|
| Isolation | Distinct isolated UID, non-exported service, no app-private DB/file access except granted read-only FD, no direct in-process PdfRenderer construction, import preflight included |
| Failure | Malformed/truncated/locked inputs; crash/death/timeout, invalid dimensions, cancellation, stale replies, missing files, low storage; no publication of invalid imports; no main-process crash |
| Position | First/middle/last, reopen, process recreation, per-profile, no stale writes, invalid-position fallback, remove active session |
| Navigation | Bounds, jump validation, page/width fit, zoom/pan, focus exit, no animation on E Ink; preserve library state |
| Accessibility | 48 dp controls, labelled controls, phone and E Ink, large font, compact/landscape, TalkBack navigation; document text accessibility limitation recorded |
| Compatibility | API 30 and 35/36, ARM64 and CI x86_64, varied page sizes and rotations, text/image/scanned/math/multilingual/long docs |
| Performance | Repeat S02.1 workloads end-to-end including IPC, report cold open, first raster, page latency percentiles, host + worker PSS, peak raster bytes; physical E Ink refresh and ghosting remain separate |
| Regression | All existing 22 shell/library views compared, only explicit approved changes promoted; candidate reader frames across themes, phone/E Ink, details and error; keep historical baselines immutable |
| Merge | All five CI workflows, ≥80% official new-code coverage, zero duplication, ratings A, no unreviewed hotspots, individual alert review |

## Owner approval requested

1. Details entry and resume behavior; return to unchanged Library state.
2. Page-first reader, previous/next/jump, fit-page/width and zoom/pan.
3. Focus mode and explicit tools return; document pixels preserved in all themes.
4. Error/retry/return states and large-font/landscape layout direction.
5. Isolated native renderer including import preflight, resource proposals, and deferral of locked PDF support and annotation/reflow/continuous scrolling.

Approval of browser prototype is not approval of actual Android UI or a release. Native screenshots and separate owner approval remain required before golden promotion. Dependency verification, physical acceptance, real SAF provider tests and integrated signed-release harness expansion remain open. No repository changes, commits, builds, signing, or remote changes are made by this review.
