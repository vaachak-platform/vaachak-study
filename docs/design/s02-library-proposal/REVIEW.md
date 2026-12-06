# Vaachak Study — S02.2 Library UI approval proposal

Status: **awaiting owner approval**. Baseline: merged S01, `8082c33e8f1f627193934a73769beaff8a1ad8ec`. This package is an independent, offline HTML/CSS/JS design model, not an Android implementation or new approved design contract. Original V1 assets remain unchanged.

## How to review

Open `index.html` in a desktop browser. Select a device, theme, font scale and library state. Scroll inside the simulated device; the Library navigation tab returns to the library. Try PDF/EPUB filtering, title/author/filename search, sorting, list/grid toggling, document details, import outcomes, cancel/remove, and switching profiles. All examples are synthetic. The actual system picker, validation, persistence, file cleanup and authentication are not implemented in the prototype.

## Proposed changes for S02.2

| Area | Proposed UI | Scope boundary |
|---|---|---|
| Library | Empty and populated states; import, search, format filters, sort, grid/list; count | New records start “Not started”; no fabricated reading progress. |
| Cards | Neutral typographic cover, title, known author or “Author unknown”, format, size | No downloaded covers; actual cover extraction deferred. |
| Import | Explain local private copy; launch Android Storage Access Framework; show success, duplicate, invalid file; cancellation is non-destructive | Prototype simulates file choices; Android import is separately qualified. In production show progress and safe cancellation for long copies, and explicit actionable errors for permission, space, unsupported file, corrupt file or interruption. |
| Document details | Original filename, format, size, date added, active profile and storage policy | Open reader visibly unavailable until S02.3/S02.4. No invented page count or author metadata. |
| Remove | Explicit confirmation; remove only active-profile entry and its private copy | Original selected file remains unchanged. Recover safely from cleanup failure; never report successful deletion before state is consistent. |
| Profile | Existing profile context and selection | Logical isolation only; no claim of PIN authentication. Capture profile at import start; avoid writing to another profile after switching. |
| Workspaces | Disabled “Later” action | Real workspace management S02.5. No phantom navigation. |
| Layout | Existing monochrome Light/Dark/E Ink theme, five destinations, header Settings/profile, 720dp rail threshold (920 at font ≥1.3) | Phone/compact/landscape are representative previews; native geometry and accessibility require QA. |

S02.2 implementation decisions proposed: source SHA-256 identifies file content; deduplicate within a profile; bounded streaming into app-private staging, safe validation and recovery; no network permission; retain original bytes; Room v1→v2 migration; no PDFium runtime dependency or reader integration. Metadata obtained locally when reliable; fallback to sanitized filename. Detailed subject organization, editing, page progress and source anchoring evolve with later milestones. Search subject is intentionally deferred until workspace/subject metadata exists. No shared global document removal. Existing S01 navigation and settings remain unchanged.

## Review choices

Approve the Library grid/list appearance, import messaging and duplicate handling, details/removal interaction, and wide/compact layout. Confirm whether to retain disabled Workspaces and Open reader buttons or omit them until the functionality arrives. Any corrections can be made in this proposal without changing production code.

## Validation and limitations

Browser checks cover populated/empty state, filtering, no-results and clear filters, list/grid, sorting, details, cancel and confirmed removal, simulated imports, duplicate handling, invalid-file failure, profile-local sample state. Layout check covers 4 representative viewport sizes × 3 font scales for horizontal content overflow. 11 PNG captures generated. No JS runtime exceptions or external HTTP(S) requests observed. Browser policy in the test environment blocked `file://` navigation; tests loaded the exact delivered HTML text into Chromium instead. Mac user should open the local file directly; no network or server needed. This does not validate real Android UI, storage, security, TalkBack, or E Ink refresh. Preview typography and controls approximate native Compose. Design captures are NOT new Android pixel goldens. Upon approval, implementation will preserve unaffected S01 references, capture new affected native screens, obtain owner approval before changing golden references, and keep the quality/security thresholds unchanged. Major UI change warrants phone plus E Ink native qualification under the previously agreed policy.
