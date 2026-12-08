#!/usr/bin/env bash
# ---------------------------------------------------------------------------
# run-native-image-agent.sh
#
# Attaches the GraalVM native-image tracing agent to a live JVM run and
# records all reflection, serialization, JNI, and resource access into
# infrastructure/src/main/resources/META-INF/native-image/org.corfudb/
# corfu-infrastructure/.
#
# Prerequisites:
#   - GraalVM JDK installed and on PATH (check: native-image --version)
#   - CorfuDB built: ./mvnw -pl common,runtime,infrastructure package -DskipTests
#
# Usage:
#   ./scripts/run-native-image-agent.sh [merge]
#
# Pass "merge" as the first argument to merge into an existing config
# directory (e.g., when running a second test suite pass).
# ---------------------------------------------------------------------------
set -euo pipefail

REPO_ROOT="$(cd "$(dirname "$0")/.." && pwd)"
CONFIG_DIR="${REPO_ROOT}/infrastructure/src/main/resources/META-INF/native-image/org.corfudb/corfu-infrastructure"
AGENT_MODE="${1:-output}"   # "output" (first run) or "merge" (subsequent runs)

if [ "${AGENT_MODE}" = "merge" ]; then
    AGENT_ARG="config-merge-dir=${CONFIG_DIR}"
else
    AGENT_ARG="config-output-dir=${CONFIG_DIR}"
fi

echo "Agent mode: ${AGENT_MODE}"
echo "Config dir: ${CONFIG_DIR}"

# -- Step 1: Run integration tests (Failsafe 'it' profile) with agent --------
echo ""
echo "=== Step 1: integration tests ==="
JAVA_TOOL_OPTIONS="-agentlib:native-image-agent=${AGENT_ARG}" \
    "${REPO_ROOT}/mvnw" \
        -pl test verify \
        -Dcode-coverage=true \
        -DskipTests=true \
        -Dfailsafe.failIfNoSpecifiedTests=false

# -- Step 2: Merge unit test run ---------------------------------------------
echo ""
echo "=== Step 2: unit tests (merge) ==="
JAVA_TOOL_OPTIONS="-agentlib:native-image-agent=config-merge-dir=${CONFIG_DIR}" \
    "${REPO_ROOT}/mvnw" \
        -pl runtime,infrastructure test

echo ""
echo "Config files generated in: ${CONFIG_DIR}"
echo "Review and curate before committing (remove overly broad wildcard entries)."
