# Development and contribution standards

Use substantial, coherent feature branches and PRs; one integrated deliverable per PR by default, unless risk or reviewability requires a split. Protected main, squash merge, delete merged branches, no force pushes, required checks and review resolution. Configure repository rules, issue/PR templates, Dependabot and private vulnerability reporting in S01. Do not claim settings are enabled before verifying.

PR body: scope and non-goals; architecture/security implications; tests and exact commands; migration/rollback; acceptance matrix; unresolved findings and owner decisions. No unrelated refactor or quality gate weakening. Pin actions by reviewed commit SHA, least privilege, never expose secrets to untrusted PRs. Dependency versions belong in a central catalog.

Every implementation includes business-rule unit tests, integration/instrumentation tests where appropriate, and UI/accessibility coverage for affected flows. Redacted test evidence, no copyrighted/private corpus. Explicit error states, bounded I/O, cancellation, stable wire schemas, profile isolation and no destructive migrations. Documentation accompanies features.

Run the five required workflows and local verification appropriate to the change; CI cannot replace physical-device or release APK acceptance. See [quality gates](docs/testing/QUALITY_GATES.md). Do not merge a failed or missing required gate. Document and approve nonblocking residual findings rather than suppressing them.

During remediation, use impact-based local native testing. Run all required CI checks before full local regression. See the [qualification policy](docs/testing/QUALIFICATION_POLICY.md); merge only after required regression and review.
