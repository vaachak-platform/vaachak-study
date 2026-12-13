# S04-B-FINAL — integrated examination candidate

Owner-approved S04 UX decisions D01–D10 are recorded in `docs/design/s04/OWNER_APPROVAL.md`.
A-R4 candidate `1506cc76d7e72c8b5c2cb5fcd8edabdbac583843`: host 145 JVM and 102 QA, 7/7 focused native per profile.
This candidate extends the existing v8 encrypted learning payload with exam header/item types; schema and existing wire types unchanged.
Active exam views omit keys, explanations and source anchors; normal learning repository entry points reject active exams.
Timing uses elapsed realtime, UTC ceiling and boot counter, with conservative finalization on detected rollback/reboot/unavailability.
Answer admission is checked inside the serialized authorized transaction. No background alarms or proctoring are claimed.
Submitted snapshots are immutable, integer-quarter-point scoring; retry creates new untimed practice.
No native goldens are changed. All affected historical differences require owner review. Protected screen capture is prohibited.
Host, full native regression, API 30/34/35, genuine old APK upgrade, visual review and hosted CI are outstanding until evidence is reviewed.
Physical-device acceptance remains deferred under issue #33; no signed release claim.
