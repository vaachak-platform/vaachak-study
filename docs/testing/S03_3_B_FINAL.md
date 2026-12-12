# S03.3-B final candidate — not release acceptance

Baseline R2 `6cb0c716c17f9006ce83c21def89dab0c96f1218` / tree `7294655f27d4ebed8cbbfd1b81609ab82b2f0257` passed 130 JVM and 274 native executions. Owner accepted exactly three EPUB frames; historical UX02 references remain pinned. New overlay is archived reconciliation only. Fresh B native/hosted qualification required.

- Protected PDF markup uses source edition and immutable source width/height inside encrypted versioned ink payload. Canonical rectangle is letterboxed to existing 1000×1400 paper coordinates. Zoom, pan and viewport resize transform both page raster and strokes together. No PDF mutation, no ordinary reader overlay. Missing/changed/unavailable source shows ink only, with drawing disabled while source unavailable; retry allowed.
- EPUB notes remain source-linked blank/ruled ink; no reflow-coordinate mapping. Existing v1 ink encoding preserved; v2 carries PDF geometry. Room v7 unchanged. Older pre-B builds cannot decode v2; do not downgrade. No migration or destructive reset.
- PNG ink-only, white background, no paper rules, PDF pixels, title, caption or source metadata. Existing saved-revision SAF consent and fresh lease used; provider partial writes remain possible. No plaintext staging files.
- Standard Android input remains the default; no vendor SDK or claim of hardware latency improvement. Synthetic pointer tests are not physical pressure or palm-rejection evidence.

Physical acceptance required on Samsung Galaxy S25 Ultra (S Pen), BOOX Leaf C (touch-only), BOOX Note Air2 Plus (stylus and E Ink). Record actual OS, screen configuration, selected serial, exact APK, pen pressure, palm rejection, zoom/pan alignment, partial erasing, persistence, PNG picker/write/cancel, source loss/relink, accessibility, privacy, refresh and ghosting. Do not capture protected note pixels via screen capture or disable FLAG_SECURE. Manual outcomes must be explicit; no Titan 2 requirement.

S04/S05 precede S06 release. No signed APK or production acceptance is claimed here.
