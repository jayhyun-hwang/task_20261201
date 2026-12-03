#!/usr/bin/env bash
# member-api 의 unit + e2e 테스트를 컨테이너 안에서 실행한다. 로컬에는 Docker 만 있으면 된다.
# 테스트 전용 Postgres 를 띄우고(앱이 기동하며 스키마·더미 데이터를 넣는다), 끝나면 성공·실패와 관계없이 정리한다.
# group-api 는 e2e 테스트 안에서 WireMock 으로 대체하므로 띄우지 않는다.
#
#   사용법: member-api/infra/test.sh [Gradle 태스크...]   (기본: test e2eTest)
#   결과 리포트: member-api/build/reports/tests/
set -euo pipefail

INFRA_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
SERVICE_DIR="$(dirname "$INFRA_DIR")"
SERVICE_NAME="member-api"
# shellcheck source=lib.sh
source "$INFRA_DIR/lib.sh"

NETWORK="member-api-test-net"
DB_CONTAINER="member-db-test"
RUNNER_CONTAINER="member-api-test-runner"
DB_NAME="member"

cleanup() {
  remove_container "$RUNNER_CONTAINER"
  remove_container "$DB_CONTAINER"
  docker network rm "$NETWORK" >/dev/null 2>&1 || true
  log "테스트 DB·네트워크 정리 완료"
}
trap cleanup EXIT

require_docker
cleanup
ensure_network "$NETWORK"
start_postgres "$DB_CONTAINER" "$NETWORK" "" "$DB_NAME"

if [ "$#" -eq 0 ]; then
  set -- test e2eTest
fi
log "테스트 실행: $*"
docker run --rm --name "$RUNNER_CONTAINER" --network "$NETWORK" \
  -v "$SERVICE_DIR:/workspace" -w /workspace \
  -v "$GRADLE_CACHE_VOLUME:/root/.gradle" \
  -e SPRING_DATASOURCE_URL="jdbc:postgresql://${DB_CONTAINER}:5432/${DB_NAME}" \
  -e SPRING_DATASOURCE_USERNAME="$DB_NAME" \
  -e SPRING_DATASOURCE_PASSWORD="$DB_NAME" \
  "$JDK_IMAGE" ./gradlew --no-daemon --console=plain "$@"
log "테스트 성공"
