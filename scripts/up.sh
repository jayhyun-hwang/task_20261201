#!/usr/bin/env bash
# 전체 스택을 띄운다: group-db → group-api → member-db → member-api (로컬에는 Docker 만 필요)
#
#   사용법: scripts/up.sh
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"

"$ROOT_DIR/group-api/infra/run.sh"
"$ROOT_DIR/member-api/infra/run.sh"

cat <<'EOF'

========================================================================
 전체 스택이 준비되었습니다.

 member-api (외부 공개)
   - 멤버 목록  : http://localhost:8080/api/members?page=0&size=20&sort=name,asc
   - 멤버 상세  : http://localhost:8080/api/member/tu3fgxd45k
   - Swagger UI : http://localhost:8080/swagger-ui.html

 group-api (internal, Swagger 확인용으로만 노출)
   - Swagger UI : http://localhost:8081/swagger-ui.html

 JSON 로그 : member-api/logs/member-api.json, group-api/logs/group-api.json
 정리      : scripts/down.sh
========================================================================
EOF
