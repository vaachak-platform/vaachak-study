# Offline Tutor and Learning Planner — user guide

S05 adds a private, local learning workspace. You supply the curriculum, lesson content and question-bank material. The Tutor does not call a cloud model, invent chapters or generate authoritative scores for open responses.

## Open your private workspace

1. Select the intended local profile, then choose **Tutor → Open private Tutor**. Alternatively, select **Today → Open private study plan**.
2. The Tutor hub contains **Curriculum**, **Lessons**, **Diagnostic**, **Preferences**, **Evidence** and **Planner**. Use **Back to Tutor** to return to the hub.
3. Use **Lock private Tutor** when finished. After a lock, interruption or profile change, reopen the private workspace explicitly. An active examination takes precedence over access to answer-bearing learning content.

## Build a curriculum

Create a subject and add topics and objectives. Specify prerequisite topics and review their blockers before proceeding. Use supported document contents to preview topic candidates and explicitly select the rows to import, or enter topics manually if contents are unavailable. A TOC entry is not proof of understanding. The reader action **Link to Tutor** supplies an admitted source position; choose to link it in Curriculum rather than treating a navigation action as an automatic save. PDF page and EPUB locator references retain their edition identity; a changed or missing source must not be silently substituted.

Map current existing Practice questions and cards to the appropriate topics. Edit or remove links deliberately; previous evidence is tied to the recorded revision.

## Preferences, lessons and diagnostics

Set a goal, starting level, language, pace, depth, daily available minutes and hints preference as appropriate. Subject preferences can override profile defaults. These are user preferences, not psychological labels or a prediction of success.

Author lesson blocks with explanations, examples, exercises and hints. Use Check/Reveal when needed, acknowledge objectives, and explicitly finish a lesson. Saved progress is distinct from understanding evidence. For diagnostics, use explicitly mapped questions from Practice, submit the completed assessment to obtain feedback, or save/leave or discard as offered. Unsubmitted and assisted work does not count as independent understanding merely because it was visited.

## Understand the Evidence screen

- **Coverage:** acknowledged current objectives, not reading time.
- **Recall:** explicit review ratings and due cards, not objective correctness.
- **Understanding:** independent, unassisted deterministic answers tied to current question revisions. The interface distinguishes limited/no evidence and historical evidence.

Do not interpret the labels as a validated mastery measure, aptitude result or pass probability. Adding fresh relevant questions and completing independent attempts improves the basis for recommendations.

## Make and maintain a study plan

1. Open **Planner** and enter **Available minutes (5–180)**.
2. Choose **Generate preview**. Review estimated minutes, unused budget, blocked targets, and the work carried forward. A preview is not a saved plan.
3. Use **Move up**, **Remove task** and **Add eligible task** to adjust eligible work within the budget. Reading may be offered as an explicit choice. Stale or unavailable targets may be blocked.
4. If a saved plan already exists, explicitly select **Replace or carry forward** before accepting the new plan. Choose **Accept plan**, or **Discard preview** to leave it unchanged.
5. Launch the actual learning activity. Matching committed ratings, submitted assessments and completed lessons establish progress; reading can be explicitly self-reported. Skipped/deferred work is not scored as learning. Use **Refresh saved plan** to review the saved state and history.
6. **Reset all saved plans** requires confirmation and removes plans/progress, not curriculum or learning evidence. This is logical deletion, not guaranteed secure erasure.

Minutes are estimates, not a stopwatch or a guarantee of readiness. A new day/zone and stale content may require a new preview; accepted history is not silently rewritten.

## Limits and privacy

The workflow uses the existing private learning admission and local encrypted learning records. Device/OS, overlay and release limitations remain; no signed-release certification is implied. Connected AI, automatic curriculum generation, cloud sync and new portable Tutor export are not presented as delivered S05 features. See [requirements](TUTOR_REQUIREMENTS.md), [qualification](../testing/S05_FINAL_QUALIFICATION.md) and [security policy](../../SECURITY.md).

## v1.0.0 release note

The existing offline Tutor ships in the qualified v1.0.0 candidate. Signed API35 acceptance includes private admission and empty-plan preview rejection/discard; nonempty planner execution retains its scoped engineering evidence. See [general guide](USER_GUIDE.md) and [release qualification](../RELEASE_V1.0.0.md). No connected AI, physical-device or universal accessibility claim.
