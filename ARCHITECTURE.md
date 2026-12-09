# Proposed architecture

Android-first Kotlin, Compose/Material 3, Hilt, Room, DataStore, coroutines/Flow, Gradle Kotlin DSL, JDK 21. Match the proven mobile toolchain after compatibility review; no dependency version is frozen by this document. Keep business rules platform-neutral where practical, with KMP-ready boundaries rather than prematurely supporting another OS.

Start with application `:study`, shared domain/data `:core`, and test support as justified. Split into core model/database/security/network/document/learning/assessment/AI/designsystem and feature library/reader/workspace/notes/flashcards/assessment/tutor/curriculum/planner/analytics/settings as complexity warrants. Do not create empty Gradle modules. UI state flows from ViewModels and repositories; platform adapters implement interfaces; deterministic scoring/scheduling remain independent of providers and UI.

Document engine contract covers import, rendering, text extraction, selection geometry, page labels, navigation, search and resource cleanup. Evaluate PdfRenderer, AndroidX PDF, PDFium-based engines and licensing-compatible alternatives; choose only after API 30 and E Ink tests. Readium is the EPUB candidate. Preserve original layout and provide honest unsupported states for scanned, encrypted or complex documents. Bound parsing work and isolate risky native processing where feasible.

Document identity uses profile scope, immutable content fingerprint and edition metadata. Source references carry document ID, version hash, PDF page/index/geometry or EPUB locator, and optional exact quotation. Detect changed editions; do not silently re-anchor. A source may belong to multiple workspaces without duplication. Notes, cards, questions and lessons reference shared locators.

Tutor orchestrates curriculum/topic/prerequisite, lesson/session, assessment and planner services. Keep learner profile and evidence history explicit. AI generates drafts through a provider interface, never directly mutates records. Retrieval starts with local FTS and bounded passages; citations must resolve to actual source evidence. Distinguish general knowledge and unsupported answers. Offline lessons and tests work without network.

All storage operations enforce profile scope; atomic writes, versioned schemas, migrations, cancellation and interrupted-session recovery are required. Optional sync uses independently reviewed versioned protocol and authenticated encryption; append-only attempts/review events use stable IDs and idempotency. No assumption that existing leisure sync schema supports Study.

See [ADR](docs/adr/0001-platform-direction.md) and [threat model](docs/security/THREAT_MODEL.md).

## S03 approved private-note storage design

[Encryption-at-rest architecture](docs/security/S03_ENCRYPTION_ARCHITECTURE.md) is the owner-approved decision record (2026-12-09) for new encrypted note content, key/session policy, profile routing, source anchors, search and export. The initial note key policy does not require a device PIN or unlocked-device-required key; foreground/profile checks are application policy, not cryptographic authentication. Implementation and acceptance evidence remain required; existing Room v5 and documents are unchanged.
