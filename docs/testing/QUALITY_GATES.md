# Quality gates

Five required workflows based on mobile: Android CI (build/unit tests/static analysis), Lint & Static Analysis (Detekt/Lint), SonarCloud Analysis (JVM + instrumented JaCoCo XML, fail on missing coverage, quality gate), CodeQL, OWASP MobSFScan. Pin actions to reviewed SHAs, use least privilege and sanitized artifacts. Configure Dependabot. Use `SONAR_TOKEN` secret reference only; expected organization `vaachak-platform`, project `vaachak-platform_vaachak-study`, verify actual values and access. User reports secret added; not independently validated.

Minimum new-code coverage 80%; target 0% new-code duplication; zero unresolved blocking issues, new unresolved CodeQL alerts, unreviewed security hotspots or unresolved high-risk findings. No lowered thresholds, bogus test stubs, unjustified exclusions, missing report acceptance or bypassed checks. Document any nonblocking residual issue and owner disposition. Require all applicable tests and workflows passing; PR checks may need trusted context for secret-dependent jobs.

Test data: synthetic/redistributable PDFs and EPUBs, large/scanned/encrypted/malformed examples, equations, tables, multilingual text, invalid archives, lifecycle and profile cases. Use controlled network fixtures; no live keys in CI.

Release: verify package, monotonic versionCode, minified signed APK, registered public signing certificate, SHA-256, upgrade/migration and exact-artifact phone/E Ink acceptance; release notes and verification evidence; SBOM proposed. Local signing only, no production private key in CI. Publish manual GitHub Release from verified tagged commit.

## S02.SEC manifest and alert review

Required Lint workflow validates actual merged debug/release manifests and the extraction rules; MobSF release snapshot must pass the same gate. Review all findings by actual source and exposure; retain owner-approved residual risks. See [security acceptance](../security/S02_SECURITY_HARDENING.md).

## Scope-aware CI (CI.1)

For pull requests, inspect the complete merge-base-to-head Git tree diff; for
pushes to main, inspect the full before-to-after diff. A nonempty change set
consisting exclusively of ordinary non-executable Markdown in the explicit
root/docs allowlist qualifies for lightweight documentation validation. Design
contracts and assets, approved references, workflow/configuration/build changes,
source, resources, dependencies, tests, scripts, symlinks and file-mode changes
never qualify for that route. Renames are treated as deletion plus addition.
Unknown/empty push scope and manual/scheduled workflows use full qualification;
a classifier error fails the job rather than skipping gates.

Keep all five existing workflow and job names and triggers. For verified docs-only
changes, their inexpensive checkout/scope steps complete and expensive steps are
omitted; the separate CI Scope & Documentation job runs the Git-backed policy
tests and documentation validation. This preserves check identities without
workflow-level path filters. No GitHub branch protection or ruleset is modified
by this change. Require the documentation check when repository protection permits.
Do not equate a documentation-only success with a new code coverage measurement.
The docs guard checks UTF-8, conflict markers, and newly introduced common inline
and reference-definition relative links outside code; checks links to deleted
eligible Markdown files. It is not a complete Markdown parser, remote link check,
fragment validator or certification of the technical content.

All other changes run the five existing full workflows, including this CI.1 PR.
The official Sonar PR coverage exception is only for a nonempty verified inventory
of the eligible Markdown paths and explicitly named CI maintenance files, with
no changed/deleted production sources. Full JVM/native JaCoCo preflight, actual
Sonar analysis, successful CE task and server gate, scoped inventory and reported
security/duplication checks still apply. Positive new executable/uncovered lines,
nonzero reported duplication or unreviewed reported hotspots fail closed. New-code
coverage is NOT_APPLICABLE, never a manufactured percentage. Main full analysis,
production coverage >=80%, zero duplication, scanner rules and security thresholds
remain unchanged. Other no-production scopes still require explicit review.

Local Android testing is not required for strictly docs-only changes. CI changes
require host guard tests and full hosted qualification, with no application-level
requalification if the reviewed change set leaves the application/test sources,
build configuration and design references unchanged. For implementation PRs,
retain the existing E Ink-first/CI-first qualification and release policy.

## S05 implementation qualification

For PR #42 candidate `3790dd9`, official new-code coverage was 80.91524728093577%, up from 76.2%; duplication was 0.0% and the reported production inventory contained no test sources. All eight hosted PR checks passed, five maintainability findings were accepted, and Sonar reported zero security hotspots. See [workflow evidence](https://github.com/vaachak-platform/vaachak-study/actions/runs/49438340022) and [S05 final qualification](S05_FINAL_QUALIFICATION.md). Post-merge [main Sonar workflow 49444149163](https://github.com/vaachak-platform/vaachak-study/actions/runs/49444149163) verified 83.4% coverage, 0.0% duplication and zero test sources in the production inventory. R1 added one JVM test source only; no thresholds, scanner controls, schema or visual references were changed. The subsequent Markdown-only update is not a fresh coverage measurement or application qualification.

## S06 release attribution qualification

The consolidated licensing PR adds only the specifically named ordinary license,
notice, attribution register and packaged attribution files in `LICENSING_FILES`
in `tools/ci/ci_scope.py`, alongside the README and reviewed CI maintenance.
These files do not qualify for lightweight documentation-only CI. Run all six
hosted workflows, including JVM and native JaCoCo preflight, actual SonarCloud
analysis, the official server quality gate and production inventory checks.
The existing non-production PR rule applies only with no changed production
source and no reported new executable or uncovered lines, positive duplication
or unreviewed hotspots. New-code coverage is NOT_APPLICABLE, not a fabricated
percentage. Deletion, symlink, executable or unknown attribution paths are not
approved by this rule. No directory-wide exemption is introduced; production and
main coverage thresholds and scanner controls are unchanged. This is engineering
qualification of attribution packaging, not distribution clearance. Verify the
actual minified and signed APK, applicable notices, fixture exclusion and
corresponding-source obligations before publication.
