#!/usr/bin/env bash
# scripts/up.sh 로 띄운 전체 스택을 정리한다. (컨테이너 4개와 task-net 네트워크)
#
#   사용법: scripts/down.sh
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"

"$ROOT_DIR/member-api/infra/stop.sh"
"$ROOT_DIR/group-api/infra/stop.sh"
