# Tutor requirements

Tutor is a first-class navigation destination, distinct from contextual AI Assistant. Compact navigation: Today, Library, Notes, Tutor, Practice; Settings accessible from app menu. Larger windows may show Settings in rail.

## Offline foundation (S05)
- Create/edit curriculum from manual syllabus or supported document TOC; objectives, topics and prerequisites. Validate cycles and missing dependencies. User controls sequence and overrides.
- Per-profile/per-subject goals, knowledge level, language, pace, depth, duration, hints preference. No fixed learning-style labels.
- Diagnostic assessment, structured lessons, worked examples, exercises, comprehension checks, hints and answer reveal; resume after process death.
- Reuse flashcards, notes, question banks and planner; schedule revision using independent attempts and recall evidence. Distinguish coverage, recall and understanding; show evidence counts and uncertainty. Self-review open responses where deterministic scoring is not suitable.

## Connected Tutor (S07+)
Personal, Socratic, Textbook, Problem-Solving, Examination, Revision and Feynman explanation modes. Research and Technical Tutor in S09; oral/viva, voice, handwritten and multimodal evaluation in S10. Use provider-agnostic requests and source modes (document/workspace/general knowledge). Explain, compare, teach, ask guiding questions, provide progressive hints and draft learning plans/cards/tests. Require user acceptance before changing curriculum or bank. Ground citations in resolvable source references, label insufficient evidence and model-generated feedback; never silently change scores.

## State and evidence
LearnerProfile, Curriculum, Topic, TopicPrerequisite, LearningObjective, Lesson, TutorSession, TutorMessage, Exercise, Assessment, AssessmentAttempt, MasteryEvidence, LearningPlan, TutorRecommendation, SourceReference, MistakeRecord. Reuse shared entities rather than duplicate scoring or source models. Version state, persist accepted content, provide view/edit/reset/export and deletion.

## Privacy and presentation
Minimize authorized context; no automatic sharing of learning history or documents; local profile isolation, cancellation on lock/profile/offline transition, optional encrypted sync only. No execution of model-generated commands. E Ink static/paginated lessons, batched AI updates, non-color cues, static equations, configurable low-refresh timers, TTS with installed voices, focus mode. Voice permissions and cloud transfer separately disclosed.

Acceptance: user creates curriculum, completes diagnostics, resumes offline lessons, practices with shared question bank, sees traceable recommendation; AI later passes citation, injection, consent, offline, isolation and draft validation tests.

## S05 implementation cross-reference

[Owner-approved D01–D12](../design/s05/OWNER_APPROVAL.md) establishes the design, not release certification. [PR #42](https://github.com/vaachak-platform/vaachak-study/pull/42) implements the offline foundation using the existing encrypted learning domain. The [user guide](S05_TUTOR_USER_GUIDE.md) describes the current UI and [qualification record](../testing/S05_FINAL_QUALIFICATION.md) identifies the verified candidate and remaining limitations. Where the proposed design and implemented behavior differ, retain the original design and record the explicit disposition; do not silently reinterpret a requirement as passed. Connected Tutor modes remain future work.
