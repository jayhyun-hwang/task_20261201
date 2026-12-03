#!/usr/bin/env bash
# scripts/up.sh 로 띄운 전체 스택(컨테이너 4개)이나 scripts/db-up.sh 로 띄운 DB 2개를 정리한다. task-net 네트워크도 지운다.
#
#   사용법: scripts/down.sh
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"

"$ROOT_DIR/member-api/infra/stop.sh"
"$ROOT_DIR/group-api/infra/stop.sh"
