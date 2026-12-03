#!/usr/bin/env bash
# member-db(Postgres) 컨테이너만 띄우거나 내린다.
# 앱을 컨테이너가 아니라 로컬 런타임(./gradlew bootRun)으로 실행할 때 쓴다.
# 컨테이너로 실행하는 run.sh 는 DB 를 직접 띄우므로 이 스크립트가 필요 없다.
#
#   사용법: member-api/infra/db.sh up|down
#
#   up   : DB 를 새로 띄운다. 이미 있으면 지우고 다시 만들므로 처음 상태(빈 DB)로 돌아간다.
#          스키마·더미 데이터는 앱이 기동하며 Flyway 로 넣는다.
#   down : DB 컨테이너를 지운다.
#
# 환경 변수
#   DB_HOST_PORT  호스트에 노출할 DB 포트 (기본 25432). 앱의 기본 접속 주소(application.yml)와 같다.
#                 바꾸면 앱에도 SPRING_DATASOURCE_URL 을 같은 포트로 넘겨야 한다.
set -euo pipefail

INFRA_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
SERVICE_NAME="member-api"
# shellcheck source=lib.sh
source "$INFRA_DIR/lib.sh"

# run.sh 와 같은 이름·네트워크를 쓴다. (두 실행 방식을 오가도 컨테이너가 겹치지 않는다)
NETWORK="${NETWORK:-task-net}"
DB_CONTAINER="${DB_CONTAINER:-member-db}"
APP_CONTAINER="${APP_CONTAINER:-member-api}"
DB_HOST_PORT="${DB_HOST_PORT:-25432}"
DB_NAME="member"

usage() {
  echo "사용법: $0 up|down" >&2
  exit 1
}

[ "$#" -eq 1 ] || usage
require_docker
case "$1" in
  up)
    # DB 를 다시 만들면 run.sh 로 띄운 앱 컨테이너가 빈 DB 에 붙은 채로 남는다. (Flyway 는 기동할 때만 돈다)
    if container_running "$APP_CONTAINER"; then
      fail "$APP_CONTAINER 컨테이너가 실행 중입니다. 컨테이너 실행과 로컬 런타임 실행은 함께 쓸 수 없으니 먼저 scripts/down.sh 로 정리하세요."
    fi
    ensure_network "$NETWORK"
    start_postgres "$DB_CONTAINER" "$NETWORK" "$DB_HOST_PORT" "$DB_NAME"
    log "접속 주소: jdbc:postgresql://localhost:${DB_HOST_PORT}/${DB_NAME} (user·password: ${DB_NAME})"
    ;;
  down)
    remove_container "$DB_CONTAINER"
    remove_network_if_unused "$NETWORK"
    log "정리 완료: $DB_CONTAINER"
    ;;
  *)
    usage
    ;;
esac
