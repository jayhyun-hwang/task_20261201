#!/usr/bin/env bash
# member-db(Postgres)와 member-api 컨테이너를 띄운다. 로컬에는 Docker 만 있으면 된다.
# member-api 는 group-api 를 HTTP 로 호출하므로 group-api 를 먼저 띄워야 그룹 정보가 채워진다. (scripts/up.sh 가 순서대로 띄운다)
#
#   사용법: member-api/infra/run.sh
#
# 환경 변수로 이름·포트를 바꿀 수 있다. (scripts/test-all.sh 의 풀스택 e2e 가 사용한다)
#   NETWORK             Docker 네트워크          (기본 task-net, group-api 와 같아야 한다)
#   GROUP_API_BASE_URL  group-api 주소           (기본 http://group-api:8081)
#   APP_HOST_PORT       호스트에 노출할 앱 포트  (기본 8080, 빈 값이면 노출하지 않음)
#   DB_HOST_PORT        호스트에 노출할 DB 포트  (기본 25432, 빈 값이면 노출하지 않음)
set -euo pipefail

INFRA_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
SERVICE_DIR="$(dirname "$INFRA_DIR")"
SERVICE_NAME="member-api"
# shellcheck source=lib.sh
source "$INFRA_DIR/lib.sh"

NETWORK="${NETWORK:-task-net}"
DB_CONTAINER="${DB_CONTAINER:-member-db}"
APP_CONTAINER="${APP_CONTAINER:-member-api}"
IMAGE="${IMAGE:-member-api:local}"
APP_HOST_PORT="${APP_HOST_PORT-8080}"
DB_HOST_PORT="${DB_HOST_PORT-25432}"
LOG_DIR="${LOG_DIR:-$SERVICE_DIR/logs}"
GROUP_API_CONTAINER="${GROUP_API_CONTAINER:-group-api}"
GROUP_API_BASE_URL="${GROUP_API_BASE_URL:-http://${GROUP_API_CONTAINER}:8081}"
DB_NAME="member"

require_docker
if ! container_running "$GROUP_API_CONTAINER"; then
  log "주의: $GROUP_API_CONTAINER 컨테이너가 실행 중이 아닙니다. 그룹 정보가 필요한 요청은 503 으로 응답합니다."
fi
ensure_network "$NETWORK"
start_postgres "$DB_CONTAINER" "$NETWORK" "$DB_HOST_PORT" "$DB_NAME"
build_image "$IMAGE" "$SERVICE_DIR"

mkdir -p "$LOG_DIR"
remove_container "$APP_CONTAINER"
log "앱 컨테이너 시작: $APP_CONTAINER${APP_HOST_PORT:+ (localhost:$APP_HOST_PORT)} → group-api: $GROUP_API_BASE_URL"
# 호스트 사용자 uid 로 실행해 마운트한 로그 파일을 호스트에서 바로 읽고 지울 수 있게 한다.
docker run -d --name "$APP_CONTAINER" --network "$NETWORK" \
  ${APP_HOST_PORT:+-p "127.0.0.1:${APP_HOST_PORT}:8080"} \
  --user "$(id -u):$(id -g)" \
  -v "$LOG_DIR:/app/logs" \
  -e SPRING_DATASOURCE_URL="jdbc:postgresql://${DB_CONTAINER}:5432/${DB_NAME}" \
  -e SPRING_DATASOURCE_USERNAME="$DB_NAME" \
  -e SPRING_DATASOURCE_PASSWORD="$DB_NAME" \
  -e GROUP_API_BASE_URL="$GROUP_API_BASE_URL" \
  "$IMAGE" >/dev/null
wait_until "$APP_CONTAINER" 120 container_healthy "$APP_CONTAINER"

if [ -n "$APP_HOST_PORT" ]; then
  log "Swagger UI : http://localhost:${APP_HOST_PORT}/swagger-ui.html"
fi
log "JSON 로그  : $LOG_DIR/member-api.json"
