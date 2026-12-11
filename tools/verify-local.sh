#!/usr/bin/env bash
set -euo pipefail
cd "$(git rev-parse --show-toplevel)"
python3 tools/qa/design_contract.py
python3 tools/qa/test_contract.py
python3 tools/qa/native_goldens.py verify
python3 tools/qa/test_native_goldens.py
python3 tools/qa/test_reader_candidate.py
python3 tools/qa/test_qualification.py
python3 tools/qa/test_library_candidate.py
python3 tools/ci/test_manifest_security.py
python3 tools/ci/test_mobsf_input.py
python3 tools/ci/test_sonar_quality.py
python3 tools/ci/test_worker_coverage.py
python3 tools/ci/test_sonar_preflight.py
./gradlew detekt :core:lintDebug :study:lintDebug :core:jacocoDebugUnitTestReport :study:jacocoDebugUnitTestReport :study:assembleDebug :study:processDebugMainManifest :study:processReleaseMainManifest --no-daemon --no-configuration-cache --stacktrace --console=plain
python3 tools/ci/manifest_security.py
python3 -B tools/ci/test_sql_security.py
python3 -B tools/ci/sql_security.py
python3 -B tools/qa/test_device_readiness.py
