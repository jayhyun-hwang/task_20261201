#!/usr/bin/env bash
# 로컬 런타임(./gradlew bootRun)으로 앱을 실행할 때 필요한 DB 2개(group-db, member-db)만 띄운다.
# 컨테이너로 전체를 띄우는 scripts/up.sh 는 DB 도 직접 띄우므로 이 스크립트가 필요 없다.
# 정리는 scripts/down.sh 로 한다.
#
#   사용법: scripts/db-up.sh
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"

"$ROOT_DIR/group-api/infra/db.sh" up
"$ROOT_DIR/member-api/infra/db.sh" up

cat <<'EOF'

========================================================================
 DB 2개가 준비되었습니다. 터미널 2개에서 앱을 차례로 실행하세요. (JDK 25 필요)

   1) cd group-api  && ./gradlew bootRun     # http://localhost:8081
   2) cd member-api && ./gradlew bootRun     # http://localhost:8080

 앱은 Ctrl+C 로 끄고, DB 는 scripts/down.sh 로 정리합니다.
========================================================================
EOF
