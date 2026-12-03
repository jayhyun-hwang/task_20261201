#!/usr/bin/env bash
# 전체 회귀 테스트. 로컬에는 Docker 만 있으면 된다.
#   1. group-api  unit + e2e  (테스트 전용 DB)
#   2. member-api unit + e2e  (테스트 전용 DB + WireMock group-api)
#   3. 풀스택 e2e             (DB 2개 + group-api + member-api 를 격리된 네트워크에 띄우고 HTTP 로 검증,
#                              두 서비스의 JSON 로그가 trace ID 로 이어지는지도 확인)
# 모든 단계를 실행한 뒤 결과를 요약하고, 하나라도 실패하면 0 이 아닌 값으로 끝난다.
# 테스트용 컨테이너·네트워크는 성공·실패와 관계없이 정리한다. (개발용 스택 scripts/up.sh 와 겹치지 않는다)
#
#   사용법: scripts/test-all.sh
set -uo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"

# 풀스택 e2e 전용 이름 (개발용 스택과 충돌하지 않게 한다)
E2E_NETWORK="task-e2e-net"
E2E_GROUP_DB="group-db-e2e"
E2E_GROUP_API="group-api-e2e"
E2E_MEMBER_DB="member-db-e2e"
E2E_MEMBER_API="member-api-e2e"
E2E_RUNNER="member-api-system-test-runner"
E2E_MEMBER_LOG_DIR="$ROOT_DIR/member-api/build/system-test-logs"
E2E_GROUP_LOG_DIR="$ROOT_DIR/group-api/build/system-test-logs"

log() { printf '\033[1;35m[test-all]\033[0m %s\n' "$*"; }

cleanup_e2e() {
  docker rm -f "$E2E_RUNNER" "$E2E_MEMBER_API" "$E2E_MEMBER_DB" "$E2E_GROUP_API" "$E2E_GROUP_DB" >/dev/null 2>&1 || true
  docker network rm "$E2E_NETWORK" >/dev/null 2>&1 || true
}
trap cleanup_e2e EXIT

run_full_stack_e2e() {
  cleanup_e2e
  # 호스트 포트를 열지 않고 격리된 네트워크 안에서만 통신한다.
  NETWORK="$E2E_NETWORK" DB_CONTAINER="$E2E_GROUP_DB" APP_CONTAINER="$E2E_GROUP_API" \
    APP_HOST_PORT="" DB_HOST_PORT="" LOG_DIR="$E2E_GROUP_LOG_DIR" \
    "$ROOT_DIR/group-api/infra/run.sh" || return 1
  NETWORK="$E2E_NETWORK" DB_CONTAINER="$E2E_MEMBER_DB" APP_CONTAINER="$E2E_MEMBER_API" \
    GROUP_API_CONTAINER="$E2E_GROUP_API" APP_HOST_PORT="" DB_HOST_PORT="" LOG_DIR="$E2E_MEMBER_LOG_DIR" \
    "$ROOT_DIR/member-api/infra/run.sh" || return 1

  log "풀스택 e2e 실행 (member-api systemTest → http://$E2E_MEMBER_API:8080)"
  # 두 서비스의 JSON 로그를 읽어 trace ID 로 이어지는지도 검증한다. (group-api 로그는 읽기 전용 마운트)
  docker run --rm --name "$E2E_RUNNER" --network "$E2E_NETWORK" \
    -v "$ROOT_DIR/member-api:/workspace" -w /workspace \
    -v "member-api-gradle-cache:/root/.gradle" \
    -v "$E2E_GROUP_LOG_DIR:/group-api-logs:ro" \
    -e SYSTEM_TEST_BASE_URL="http://$E2E_MEMBER_API:8080" \
    -e MEMBER_API_LOG_FILE="/workspace/build/system-test-logs/member-api.json" \
    -e GROUP_API_LOG_FILE="/group-api-logs/group-api.json" \
    eclipse-temurin:25-jdk ./gradlew --no-daemon --console=plain systemTest
}

STAGES=("group-api unit + e2e" "member-api unit + e2e" "풀스택 e2e")
RESULTS=()

log "1/3 ${STAGES[0]}"
if "$ROOT_DIR/group-api/infra/test.sh"; then RESULTS+=("PASS"); else RESULTS+=("FAIL"); fi

log "2/3 ${STAGES[1]}"
if "$ROOT_DIR/member-api/infra/test.sh"; then RESULTS+=("PASS"); else RESULTS+=("FAIL"); fi

log "3/3 ${STAGES[2]}"
if run_full_stack_e2e; then RESULTS+=("PASS"); else RESULTS+=("FAIL"); fi
cleanup_e2e

echo
log "========== 전체 회귀 테스트 결과 =========="
FAILED=0
for i in 0 1 2; do
  if [ "${RESULTS[$i]}" = "PASS" ]; then
    printf '  \033[1;32mPASS\033[0m  %s\n' "${STAGES[$i]}"
  else
    printf '  \033[1;31mFAIL\033[0m  %s\n' "${STAGES[$i]}"
    FAILED=1
  fi
done
log "테스트 리포트: group-api/build/reports/tests/, member-api/build/reports/tests/"
exit "$FAILED"
