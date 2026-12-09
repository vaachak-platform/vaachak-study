# S02.SEC — Security hardening before S03

Status: merged and owner-accepted with residual risks; not a security certification.
S02.6 PR #23 and S02.SEC PR #24 are merged. See the final merge disposition below.
The original candidate scope and historical gate descriptions are retained for traceability.

## Final merge disposition — 2026-12-09

PR #24 squash-merged at `312d05c9c06a1b10567615fdeb6fda72acdea309`, final
qualified head `9e9c1f9e8bf19be51b059cb1a10b757b115c02aa`. All five final
hosted workflows passed; official new-code coverage 96.29629629629629%,
duplication 0.0%. See [engineering acceptance](https://github.com/vaachak-platform/vaachak-study/pull/24#issuecomment-7556536830)
and [owner acceptance](https://github.com/vaachak-platform/vaachak-study/pull/24#issuecomment-7556672878).
The owner accepted carried-forward R2 full regression with unchanged application APK,
R3 phone and final E Ink impacted tests, and the documented residual risks. Final impact
run `e5ad7f986b3747019bd0863b150712b9`, archive SHA-256
`c02edce8e327211c73db166afa63207dbcba95b81683603cf8e4784431b39649`.
Supplemental captures differ only in the fixture profile-name header (1,175 pixels each);
no golden changes. Owner terminal output confirmed 20 reviewed findings dismissed and
only tapjacking note #2 open on main and the PR merge ref before merge. Actual API 30,
real overlays, physical accessibility and signed release remain unqualified. The prior
intermittent bookmark timeout is unresolved. Historical pending statements below describe
pre-merge checkpoints, not current status. The encryption design approval gate was
satisfied on 2026-12-09; see [S03 owner-approved architecture](S03_ENCRYPTION_ARCHITECTURE.md).
Implementation and security qualification remain required before private research notes ship.

## Scope and owner decisions

| ID | Implementation / decision | Remaining evidence |
|---|---|---|
| SEC-01 | Fail-closed merged debug/release manifest and extraction-rule gate; also validate the release snapshot before MobSF scan. | Actual Gradle outputs, hosted gates and release APK check. |
| SEC-02 | Encryption-at-rest threat assessment below; no storage migration in this PR. | Approve S03 design and implement/test before persisting private research notes. |
| SEC-03 | Review each alert by source, variant, exposure, rule, severity and disposition; retain evidence. | Review new PR and main findings, no blanket exclusions. |
| SEC-04 | Protect document-removal and workspace-deletion confirmation windows against obscured touches. | Synthetic native event tests, normal cancel/confirm, real overlay and API 30/physical acceptance. |
| SEC-05 | Preserve ordinary reader screenshots; selective privacy requirements for future sensitive screens. | Product/UI design and verification before sensitive screens ship. |
| SEC-06 | No mandatory root block or obsolete SafetyNet; document compromised-device boundary. | Revisit enterprise/server requirements. |
| SEC-07 | Remain offline. No TLS pinning/CT changes before networking design. | Network threat review before OPDS, AI or sync connectivity. |

## Effective manifest gate

Both actual AGP merged manifests must match their expected package and SDK values,
explicitly disable backup and cleartext, reference the existing extraction rules,
contain neither INTERNET nor ACCESS_NETWORK_STATE nor SYSTEM_ALERT_WINDOW, and
request HIDE_OVERLAY_WINDOWS without a max SDK. This normal API 31 permission hides
other applications' non-system overlays; it does not authorize creating an overlay.
The debug sentinel must be private, not grant URI permissions, and have the debug
authority; it must be absent in release. The source extraction rules must cover all
nine existing domains in cloud backup and device transfer, with no alternate rules
resource in Study source sets. The gate is not a packaged resource-table analysis.
No other permission, backup policy or scanner result is changed. The existing SDK
validation, tracked-source inventory and lossless SARIF mapping remain mandatory.

## Destructive confirmation protection

Document removal (including retry) and workspace deletion use the same guarded
Material3 confirmation dialog. It installs a delegating callback on the actual
dialog window, not the parent Activity, for the lifetime of the dialog. API 31+
requests hiding non-system overlays. API 30 and later consume both fully and
partially obscured MotionEvents. If an obstruction is first reported after DOWN,
forward ACTION_CANCEL once and consume the rest of that gesture until a new DOWN;
merely losing the flag before UP must not authorize the old gesture. Normal clean
touch, keyboard/accessibility semantics and normal dismissal remain available.
The guard does not alter UI text, layout, reader windows, storage, profile checks,
system picker or screenshot policy. It does not block trusted system overlays or
malicious accessibility/privileged actors, and cannot defend a compromised OS.

Official design references:
- https://developer.android.com/privacy-and-security/risks/tapjacking
- https://developer.android.com/reference/android/view/Window#setHideOverlayWindows(boolean)
- https://developer.android.com/reference/android/Manifest.permission#HIDE_OVERLAY_WINDOWS

Do not dismiss alert #2 as a false positive. Synthetic flags exercise the actual
callback path but do not establish physical overlay behavior. On a dedicated API
30 and API 31+ test device, review full/partial untrusted overlay, mid-gesture
appearance/disappearance, cancel/confirm with no overlay, TalkBack, keyboard and
accessibility overlay behavior; document hardware/OS and limitations. If a real
untrusted overlay reaches a sensitive action or legitimate accessibility is broken,
stop and correct. Owner disposition and evidence required before closing the note.

## Encryption-at-rest assessment (SEC-02)

Current assets: imported documents in app-private no-backup storage; Room library
metadata, progress and bookmarks; future private notes, indices, exports and AI
context. The app uses Android sandbox and OS protection; Room is not an encrypted
application database and private documents are not independently encrypted by
Vaachak. A locked device with correctly configured OS encryption is a different
threat from an unlocked stolen device, debugging-enabled device, compromised
process/OS or an authorized export. Profiles provide application isolation, not
independent OS security principals. Deletion is logical, not forensic; interrupted
stage cleanup is a documented retention limitation.

| Design option | Assessment |
|---|---|
| OS sandbox/encryption only | Minimal complexity; current accepted reader baseline, not protection against an unlocked compromised process. |
| Keystore-backed authenticated encryption of sensitive note records | Candidate for S03; limits plaintext at rest but index, temporary files, metadata and exports need a consistent design. |
| Encrypted database | Evaluate if full metadata/index confidentiality is required; additional reviewed dependency, key lifecycle, migration, failure and performance costs. |
| User-controlled encrypted export | Separate recovery/portability design; avoid implicit cloud backup and unrecoverable keys. |

Recommendation: before persistent private research notes ship, agree on the data
classification and key/recovery policy, then prototype authenticated encryption
with Android Keystore-backed keys and explicit user-unlock behavior. Decide if the
entire database/index needs encryption; never silently reset a database on key
loss. Verify migration without data loss, versioned ciphertext, authentication
failure, key invalidation, profile switching, interrupted writes, backup/restore,
index/export plaintext leakage, screenshots and E Ink latency. Do not log secrets
or invent cryptography. Keep existing Room schema and document bytes unchanged in
this deliverable. S03 design approval is a gate, not an assertion that encryption
has already been implemented.

## Alert review and privacy policy

2026-12-08 review: #8, #15–18, #33, #45–56 are fixed/bound synthetic SQL in
instrumentation-only migration fixtures. #42/#43 are Compose item keys. #44 is a
standalone debug manifest overlay finding: owner verified both merged manifests
with backup and cleartext disabled, correct rules, and sentinel isolation. All
21 warnings were reviewed; subsequent owner API output reported zero warnings
and seven notes. #32 is a fixed-string staging-cleanup diagnostic with no user
information. #7 root detection and #5 global screenshot prevention are deliberate
residual-risk decisions; #4 SafetyNet is obsolete; #3/#6 are not applicable to the
current offline scope. Owner agreed to recommended dispositions. Actual execution
of the six note dismissals has not been independently verified. #2 remains tracked.

Ordinary reader screenshots are useful and intentionally remain possible. Future
sensitive notes/credentials/AI authorization should define selective privacy controls,
including Recents/recording/casting behavior and accessible opt-in policy; no global
FLAG_SECURE and no test-only security bypass. Mandatory root detection and Play
Integrity are not required for the current offline distribution. Before networking,
review TLS trust, origin-bound authorization, redirects, certificate transparency
support, connectivity cancellation, request redaction and offline enforcement;
no blanket pinning without a documented operational requirement.

For every new scanner result: verify exact tool/rule/source/variant and exposure,
record reproduction or false-positive evidence, remediate genuine vulnerabilities,
and obtain owner disposition of residual risks. Do not suppress rules or reduce
thresholds to get a green dashboard. A passing scanner job does not prove zero risk.

## Acceptance and rollback

1. Guarded apply after merged S02.6; run affected Python manifest/SARIF tests,
   Detekt/Lint, Study unit tests and APK/test APK compilation. Run actual merged
   debug/release manifest validation. No Core implementation or schema changes.
2. Target only ConfirmationOverlayTest and StudyAppTest#libraryManagementAndMetadata
   on the dedicated E Ink AVD. Expect 2/2 Study tests, exact APK identity, and both
   supplemental captures; management also exercises document-removal cancel/confirm.
   Synthetic touch testing is not a physical overlay qualification.
3. Existing five required hosted workflows; official new-code coverage >=80%,
   no weakened thresholds or scanner exclusions. Review all findings.
4. After CI green, full strict native regression: expected 26 Core + 8 Study tests.
   Review any visual diffs, do not rewrite historical goldens. Because touch behavior
   changes in confirmation windows, qualify phone/compact as well before merge and
   keep API 30/physical overlay and accessibility evidence explicitly tracked.
5. Record exact source/APK identities, receipts, CI and owner decisions; no signed
   release/physical-device claim without actual evidence. Rollback is a normal code
   revert (no database or data-format migration); retain security risk disclosure.

## R2/R3 qualification evidence — 2026-12-09

### Application candidate

- R2 commit: `2e8a9cd05c571e79f06a8417045b4d7fa95e74a5`.
- Five required hosted workflows passed.
- Official new-code coverage: 96.29629629629629%.
- New-code duplication: 0.0%.
- Targeted E Ink security instrumentation: 2/2 passed.
- Full E Ink run `20261209-085742-eink`: 26 Core and 8 Study
  tests passed; 29 strict visual comparisons passed; both
  supplemental management captures preserved.
- All 73 receipt-listed evidence fingerprints verified.
- E Ink archive SHA-256:
  `99fd4103962e920aed79b9e8da3a61c6f4b7bfb5a65aecdf70f78dea272b0303`.
- Qualified application APK SHA-256:
  `b06d86cb7852d0189e4779854d38d20f917e34b6a679d0e62559fa563975b05f`.

### Compact phone qualification

- API 35 synthetic overlay test passed in the initial phone run.
- Initial management failure and R2 navigation failure retained.
- R3 corrects instrumentation navigation and captures failure
  screenshots and semantics. No application source changes.
- R3 run `27e42339ab1f4db492ddca1145c85259`: 1/1 management test
  passed without failures, errors or skips.
- Both supplemental phone modal captures reviewed at 1080x2400.
- All eight R3 evidence file hashes verified.
- Embedded E Ink receipt is byte-identical to the original.
- R3 tested the same application APK as accepted E Ink qualification.
- R3 instrumentation SHA-256:
  `c8a4dfda2469dbf5e20bc244f8969821cc7dfdbbfad648c5bfb90721a7bb02e9`.
- Phone R3 archive SHA-256:
  `3f00719f61b4f2e991e827922b1b7e8f880920518b44467d48aee1ff77a96809`.

### Residual limitations and final gates

- Earlier PDF bookmark-loading timeout did not recur in targeted
  diagnosis or clean full qualification. Root cause remains unknown.
- No assertion deadlines, scanner rules or quality thresholds relaxed.
- No historical golden or database schema changed.
- Full phone regression and strict phone visual comparison not run.
- Real overlay suppression, API 30, physical-device and actual
  accessibility-service behavior remain unqualified.
- Alert #2 remains tracked; no dismissal authorized by this record.
- Current scanner inventory and residual-risk owner disposition
  remain required before merge.
- Final hosted CI and impacted-workflow qualification remain pending
  for the R3 instrumentation/documentation commit.
- Existing evidence applies to its recorded source and APK identities;
  it is not a fresh full regression receipt for a subsequent commit.
- Encryption-at-rest design approval remains required before S03
  persists private research notes.
