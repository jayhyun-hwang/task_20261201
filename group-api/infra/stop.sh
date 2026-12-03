#!/usr/bin/env bash
# run.sh 로 띄운 group-api 와 group-db 컨테이너를 정리한다.
#   사용법: group-api/infra/stop.sh
set -euo pipefail

INFRA_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
SERVICE_NAME="group-api"
# shellcheck source=lib.sh
source "$INFRA_DIR/lib.sh"

NETWORK="${NETWORK:-task-net}"
DB_CONTAINER="${DB_CONTAINER:-group-db}"
APP_CONTAINER="${APP_CONTAINER:-group-api}"

require_docker
remove_container "$APP_CONTAINER"
remove_container "$DB_CONTAINER"
remove_network_if_unused "$NETWORK"
log "정리 완료: $APP_CONTAINER, $DB_CONTAINER"
