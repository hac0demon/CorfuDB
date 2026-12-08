#!/usr/bin/env bash
# ---------------------------------------------------------------------------
# test-native-e2e.sh
#
# End-to-end verification that the GraalVM native-image corfu-server binary
# (infrastructure/target/corfu-server) and native CorfuStoreSample client
# binary (samples/target/corfu-store-sample) interoperate cleanly in both
# in-memory (-m) and disk-backed (-l) single-node modes.
#
# Usage:
#   ./scripts/test-native-e2e.sh [--build]
#
# Options:
#   --build, -b   Rebuild native binaries with ./mvnw -Pnative before testing
#                 (automatically enabled if either binary is missing).
# ---------------------------------------------------------------------------
set -euo pipefail

REPO_ROOT="$(cd "$(dirname "$0")/.." && pwd)"
SERVER_BIN="${REPO_ROOT}/infrastructure/target/corfu-server"
CLIENT_BIN="${REPO_ROOT}/samples/target/corfu-store-sample"

BUILD_NATIVE=0
for arg in "$@"; do
    case "${arg}" in
        --build|-b)
            BUILD_NATIVE=1
            ;;
        --help|-h)
            sed -n '2,18p' "$0"
            exit 0
            ;;
        *)
            echo "Unknown option: ${arg}" >&2
            exit 2
            ;;
    esac
done

if [ ! -x "${SERVER_BIN}" ] || [ ! -x "${CLIENT_BIN}" ]; then
    BUILD_NATIVE=1
fi

if [ "${BUILD_NATIVE}" -eq 1 ]; then
    echo "=== Building native corfu-server and corfu-store-sample ==="
    "${REPO_ROOT}/mvnw" -pl infrastructure,samples -am -Pnative package \
        -DskipTests -Dmaven.javadoc.skip=true
fi

WORK_DIR="$(mktemp -d "${TMPDIR:-/tmp}/corfu-native-e2e.XXXXXX")"
SRV_PID=""

cleanup() {
    if [ -n "${SRV_PID}" ] && kill -0 "${SRV_PID}" 2>/dev/null; then
        kill -TERM "${SRV_PID}" 2>/dev/null || true
        wait "${SRV_PID}" 2>/dev/null || true
    fi
    rm -rf "${WORK_DIR}"
}
trap cleanup EXIT

pick_free_port() {
    python3 -c 'import socket; s=socket.socket(); s.bind(("127.0.0.1", 0)); print(s.getsockname()[1]); s.close()'
}

wait_for_server() {
    local port="$1"
    local log_file="$2"
    local i
    for i in $(seq 1 60); do
        if ! kill -0 "${SRV_PID}" 2>/dev/null; then
            echo "ERROR: corfu-server exited prematurely" >&2
            cat "${log_file}" >&2
            return 1
        fi
        if (echo >/dev/tcp/127.0.0.1/"${port}") 2>/dev/null; then
            return 0
        fi
        sleep 0.2
    done
    echo "ERROR: Timed out waiting for corfu-server on port ${port}" >&2
    cat "${log_file}" >&2
    return 1
}

stop_server() {
    if [ -n "${SRV_PID}" ] && kill -0 "${SRV_PID}" 2>/dev/null; then
        kill -TERM "${SRV_PID}" 2>/dev/null || true
        wait "${SRV_PID}" 2>/dev/null || true
    fi
    SRV_PID=""
}

run_client_check() {
    local port="$1"
    local label="$2"
    local out_file="${WORK_DIR}/client-${label}.out"
    if command -v timeout >/dev/null 2>&1; then
        timeout 30 "${CLIENT_BIN}" -c "127.0.0.1:${port}" > "${out_file}" 2>&1
    else
        "${CLIENT_BIN}" -c "127.0.0.1:${port}" > "${out_file}" 2>&1
    fi
    cat "${out_file}"

    grep -q 'Car = color: "red"' "${out_file}" || {
        echo "ERROR (${label}): Missing expected initial record output" >&2
        return 1
    }
    grep -q 'Car = color: "silver"' "${out_file}" || {
        echo "ERROR (${label}): Missing expected updated record output" >&2
        return 1
    }
}

# --- Scenario 1: In-memory native corfu-server + native client --------------
PORT_MEM="$(pick_free_port)"
LOG_MEM="${WORK_DIR}/server-mem.log"
echo ""
echo "=== [1/2] Testing native corfu-server (-m -s) on 127.0.0.1:${PORT_MEM} ==="
"${SERVER_BIN}" -m -s -a 127.0.0.1 "${PORT_MEM}" > "${LOG_MEM}" 2>&1 &
SRV_PID=$!
wait_for_server "${PORT_MEM}" "${LOG_MEM}"

run_client_check "${PORT_MEM}" "mem-pass1"
run_client_check "${PORT_MEM}" "mem-pass2"

stop_server
if grep -q "missing method" "${LOG_MEM}"; then
    echo "ERROR (mem): Missing protobuf reflection detected in server log" >&2
    grep -n -C 2 "missing method" "${LOG_MEM}" >&2
    exit 1
fi

# --- Scenario 2: Disk-backed native corfu-server + native client ------------
PORT_DISK="$(pick_free_port)"
LOG_DISK="${WORK_DIR}/server-disk.log"
DATA_DIR="${WORK_DIR}/corfu-data"
mkdir -p "${DATA_DIR}"
echo ""
echo "=== [2/2] Testing native corfu-server (-l -s) on 127.0.0.1:${PORT_DISK} ==="
"${SERVER_BIN}" -s -a 127.0.0.1 -l "${DATA_DIR}" "${PORT_DISK}" > "${LOG_DISK}" 2>&1 &
SRV_PID=$!
wait_for_server "${PORT_DISK}" "${LOG_DISK}"

run_client_check "${PORT_DISK}" "disk-pass1"

stop_server
if [ ! -f "${DATA_DIR}/corfu/log/0.log" ]; then
    echo "ERROR (disk): Expected segment log file ${DATA_DIR}/corfu/log/0.log not found" >&2
    exit 1
fi
if grep -q "missing method" "${LOG_DISK}"; then
    echo "ERROR (disk): Missing protobuf reflection detected in server log" >&2
    grep -n -C 2 "missing method" "${LOG_DISK}" >&2
    exit 1
fi

echo ""
echo "PASS: Native corfu-server and corfu-store-sample E2E checks succeeded."
