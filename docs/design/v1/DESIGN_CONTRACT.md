# Vaachak Study — UI/UX design proposal 01

**Status:** owner review; not approved, implemented or Android-qualified. The offline HTML prototype is a disposable visual/interaction model using synthetic data. No Android source or repository settings change. This design covers the intended roadmap, not the shipped S01 feature set.

## 1. Product direction and references

Study should look like Leisure Vaachak, with a calm monochrome interface, book-oriented covers, high-contrast text, restrained dividers and predictable navigation. Reviewed Leisure v2.0.0 README, theme colors, typography, navigation and adaptive settings documentation in `vaachak-platform/vaachak-mobile`. This proposal uses their design language, not a pixel clone. No external fonts, image assets or requests are needed by the prototype.

- Light: `#FAFAFA` background, `#FFFFFF` surfaces, black/near-black primary, gray separators.
- Dark: black background, `#121212` surfaces, white primary, readable gray secondary text.
- E Ink: white backgrounds, black text and outlines, optional gray contrast adjustment; binary high-contrast end of slider. No reliance on hue. Avoid gradients, shimmer, animations, auto-scrolling and decorative shadows in the app. Device frame shadow is prototype presentation only.
- Shared app chrome: 18sp bold title, 14sp section labels, 12–14sp metadata (must remain readable), 16sp body; reading serif by default with user-selectable typography. Reader typography independent of app theme. Sizes are targets, not measured Android results.
- 48dp minimum interactive target, accessible labels, visible focus, selected state by shape/line + text, predictable back navigation. Test large font at 1.3 and 2.0; permit intentional vertical scroll/pagination. No essential action hidden solely behind color or gesture.

## 2. Navigation decision for approval

Five phone bottom destinations: Today, Library, Notes, Tutor, Practice. Settings is a labeled accessibility action in the top bar; active profile is immediately visible and a separate profile switch action is available. This is a proposed change from S01's six-item two-row text navigation. Settings remains an independent destination, not removed. Wide layouts may include Settings in the rail for discoverability. Reader, flashcard session and exam should minimize chrome and preserve a reliable exit/resume path; prototype retains the shared app shell for non-reader sessions to show navigation. Do not add a secondary duplicate navigation bar in production.

Adapt to window width, not brand. Proposed wide threshold 720dp; higher threshold (920dp) when font scale >=1.3, aligned with Leisure settings. Evaluate rail/detail pane minimum usable widths; when insufficient, return to sequential screens. Reference phone 411×914dp, E Ink 802×1069dp, compact 360×640dp, landscape 914×411dp. The HTML controls show representative CSS geometry, not real Android insets. Real rotation and font scale qualification are required.

## 3. Screen contract

| Screen | User goal / key interactions | Implementation milestone |
|---|---|---|
| Today | Resume document, edit study goal, open daily plan, due review, recent notes, workspaces; empty state with import | Shell and goal S01; populate S02–S05 |
| Library | Local file picker, title/author/subject search, filter PDF/EPUB, grid/list, workspaces, progress | S02 |
| Workspace | Organize textbooks, papers, manuals and linked artifacts by subject/project | S02 onward |
| Document details | Edition and source metadata, file type, progress, linked notes and cards | S02–S04 |
| Reader | Full-screen content, contents, search, page/locator, bookmark, display controls; separate PDF and EPUB controls | S02 |
| Reader selection | Highlight, note, flashcard draft, ask Tutor; retain exact source locator, phone sheet or wide side pane | S03–S05; AI S07 |
| Notes | Filter notes/highlights, create, edit, source jump, export; no silent source detachment | S03 |
| Tutor | Offline curriculum and objectives, guided lesson, progressive hints, practice, prerequisites, evidence-based mastery; optional AI clearly separate | S05; AI S07 |
| Practice | Due cards, question bank, quick practice, exam setup, mistake notebook | S04 |
| Flashcards | Reveal then self-rate; source link; deterministic schedule | S04 |
| Exam | Explicit setup, timing/scoring rules, question navigator, save/resume, confirmation and locked submission | S04 |
| Review | Score from submitted answers, explanations and source links, missed concepts | S04–S05 |
| Study plan | Local goals, upcoming tasks, due reviews; no invented progress | S05 |
| Settings | Category then detail on narrow windows; category/detail panes on wide; local profile, appearance, reading, library, learning, providers, sync, privacy | S01 shell; populate corresponding milestones |

Settings categories: General; Appearance; Library & storage; Reading; Tutor & Practice; AI & providers; Sync & backup; About & privacy. AI and sync controls remain unavailable until their qualified implementation. No secrets displayed. S01 must not present unimplemented features as usable or fabricate sample progress in production. Empty states are primary for a new install; prototype explicitly offers sample library / empty library and notes views.

## 4. Interaction and privacy contracts

- Reader selection retains document identity (hash/edition), PDF page and bounds or EPUB locator. Notes and cards can be manually created; AI drafts require approval. Returning to source restores locator. Missing/changed source must be explicitly handled.
- Tutor is not just a chat screen. Offline guided lesson, practice and revision are independent of provider configuration. Reading progress does not equal mastery. AI modes show provider and source excerpt before consent. Never silently route to a different provider or change scores.
- Exam mode must not show answers or live explanations before submission unless explicitly configured as practice; timers persist across lifecycle, scoring and negative marking deterministic. Submission and destructive operations use confirmation. Prototype has three fixed questions and does not run a timer.
- Keep profile context clear. S01 profile isolation is logical, not PIN security; future profile authentication must be separately qualified. Offline mode has no network permission in S01. No real provider, file picker, storage, sync, account, import or PDF renderer exists in the browser demo. Synthetic fixtures, sample sources, dates and scores demonstrate layout; they do not represent real user data.

## 5. Design acceptance and QA after approval

Implement approved shell/theme/available S01 states as one consolidated S01 revision, not a separate feature PR. Existing domain logic and security/quality controls remain unchanged. Existing R6 phone QA passed for the previous candidate; UI changes require fresh evidence. Mac only; do not introduce remote execution. Both dedicated AVDs, selected serial only, Titan 2 can remain connected. Keep unit and instrumentation JaCoCo, Detekt, Android Lint, SonarCloud, CodeQL and MobSFScan. Do not reduce thresholds.

For every newly implemented screen: semantic navigation, real production component rendering with synthetic fixtures, light/dark/E Ink checks, viewport bounds, system bars, large fonts, landscape, empty/loading/error states where relevant, and screenshot capture for exact APK candidate. Review initial native reference images before establishing any golden baselines. Browser prototype PNGs are design references only, not pixel goldens for Android. Physical E Ink checks remain required for refresh/ghosting/stylus hardware.

## 6. Owner approval

Approve or request changes to each section using the prototype review checklist. Explicit decision requested: five bottom destinations with Settings in the top bar vs six equal destinations. Also review the Today information density, library cover treatment, reader selection pane, Tutor structure and assessment navigation. Do not implement future features until the design direction is accepted. Detailed screens may receive owner-approved refinements as later engines and capabilities are qualified.

## 7. Known prototype limitations

The preview uses an HTML/CSS simulation with original simple SVG icons and sample content, not real Android Compose. The wide/compact/font controls approximate viewports, and the mock reader has illustrative calculus text rather than real document rendering. Source jumps illustrate flow and are not robust document-specific locators. Demo state is memory-only and reset on reload; profile switching illustrates navigation rather than actual isolation. Only representative settings details are interactive. No persistent review scheduling, real AI, timer, import, file export or security controls operate in the prototype. The approval export downloads a local text checklist, not an application export. Android implementation requires further actual testing after approval.
