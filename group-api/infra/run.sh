#!/usr/bin/env bash
# group-db(Postgres)와 group-api 컨테이너를 띄운다. 로컬에는 Docker 만 있으면 된다.
#
#   사용법: group-api/infra/run.sh
#
# 환경 변수로 이름·포트를 바꿀 수 있다. (scripts/test-all.sh 의 풀스택 e2e 가 사용한다)
#   NETWORK        Docker 네트워크          (기본 task-net)
#   APP_HOST_PORT  호스트에 노출할 앱 포트  (기본 8081, 빈 값이면 노출하지 않음)
#   DB_HOST_PORT   호스트에 노출할 DB 포트  (기본 25433, 빈 값이면 노출하지 않음)
set -euo pipefail

INFRA_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
SERVICE_DIR="$(dirname "$INFRA_DIR")"
SERVICE_NAME="group-api"
# shellcheck source=lib.sh
source "$INFRA_DIR/lib.sh"

NETWORK="${NETWORK:-task-net}"
DB_CONTAINER="${DB_CONTAINER:-group-db}"
APP_CONTAINER="${APP_CONTAINER:-group-api}"
IMAGE="${IMAGE:-group-api:local}"
APP_HOST_PORT="${APP_HOST_PORT-8081}"
DB_HOST_PORT="${DB_HOST_PORT-25433}"
LOG_DIR="${LOG_DIR:-$SERVICE_DIR/logs}"
DB_NAME="group"

require_docker
ensure_network "$NETWORK"
start_postgres "$DB_CONTAINER" "$NETWORK" "$DB_HOST_PORT" "$DB_NAME"
build_image "$IMAGE" "$SERVICE_DIR"

mkdir -p "$LOG_DIR"
remove_container "$APP_CONTAINER"
log "앱 컨테이너 시작: $APP_CONTAINER${APP_HOST_PORT:+ (localhost:$APP_HOST_PORT)}"
# 호스트 사용자 uid 로 실행해 마운트한 로그 파일을 호스트에서 바로 읽고 지울 수 있게 한다.
docker run -d --name "$APP_CONTAINER" --network "$NETWORK" \
  ${APP_HOST_PORT:+-p "127.0.0.1:${APP_HOST_PORT}:8081"} \
  --user "$(id -u):$(id -g)" \
  -v "$LOG_DIR:/app/logs" \
  -e SPRING_DATASOURCE_URL="jdbc:postgresql://${DB_CONTAINER}:5432/${DB_NAME}" \
  -e SPRING_DATASOURCE_USERNAME="$DB_NAME" \
  -e SPRING_DATASOURCE_PASSWORD="$DB_NAME" \
  "$IMAGE" >/dev/null
wait_until "$APP_CONTAINER" 120 container_healthy "$APP_CONTAINER"

if [ -n "$APP_HOST_PORT" ]; then
  log "Swagger UI : http://localhost:${APP_HOST_PORT}/swagger-ui.html"
fi
log "JSON 로그  : $LOG_DIR/group-api.json"
