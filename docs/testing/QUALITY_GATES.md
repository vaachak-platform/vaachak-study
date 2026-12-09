# Quality gates

Five required workflows based on mobile: Android CI (build/unit tests/static analysis), Lint & Static Analysis (Detekt/Lint), SonarCloud Analysis (JVM + instrumented JaCoCo XML, fail on missing coverage, quality gate), CodeQL, OWASP MobSFScan. Pin actions to reviewed SHAs, use least privilege and sanitized artifacts. Configure Dependabot. Use `SONAR_TOKEN` secret reference only; expected organization `vaachak-platform`, project `vaachak-platform_vaachak-study`, verify actual values and access. User reports secret added; not independently validated.

Minimum new-code coverage 80%; target 0% new-code duplication; zero unresolved blocking issues, new unresolved CodeQL alerts, unreviewed security hotspots or unresolved high-risk findings. No lowered thresholds, bogus test stubs, unjustified exclusions, missing report acceptance or bypassed checks. Document any nonblocking residual issue and owner disposition. Require all applicable tests and workflows passing; PR checks may need trusted context for secret-dependent jobs.

Test data: synthetic/redistributable PDFs and EPUBs, large/scanned/encrypted/malformed examples, equations, tables, multilingual text, invalid archives, lifecycle and profile cases. Use controlled network fixtures; no live keys in CI.

Release: verify package, monotonic versionCode, minified signed APK, registered public signing certificate, SHA-256, upgrade/migration and exact-artifact phone/E Ink acceptance; release notes and verification evidence; SBOM proposed. Local signing only, no production private key in CI. Publish manual GitHub Release from verified tagged commit.

## S02.SEC manifest and alert review

Required Lint workflow validates actual merged debug/release manifests and the extraction rules; MobSF release snapshot must pass the same gate. Review all findings by actual source and exposure; retain owner-approved residual risks. See [security acceptance](../security/S02_SECURITY_HARDENING.md).
