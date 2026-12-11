# UX02 integrated candidate — qualification required

Baseline: host-qualified R1.1 `8582481d04ea57a028008952fb6041a3c9c16391`.
Owner approved the UX01 design; implementation is not yet accepted. The prior design
and native references remain pinned. This candidate builds on the reader/notes redesign
with real Today resume, library/workspace/settings refinements, a compact EPUB menu,
and a protected wide source-summary editor. No new schema, dependency or permission.

Today orders eligible documents by saved-position presence then import time (no last-read
clock exists). A normal Today reader returns to Today; linked-note completion reopens the
admitted source through Library. The wide source summary deliberately contains no live
renderer, screenshot or cached source text. Missing/corrupt source can remain unavailable;
relink is through the original Library record, never a new import by filename.

Native testing, real SAF, private Recents, leakage, actual font/IME/TalkBack, exact visual
review and hosted gates are still required. No browser mockup is a native golden. The
original Sonar report is historical; official coverage must be recomputed and must be >=80%.
