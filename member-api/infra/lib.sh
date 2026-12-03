#!/usr/bin/env bash
# infra 스크립트(run.sh, stop.sh, test.sh)가 source 하는 공통 함수.
# macOS 기본 bash(3.2)에서도 동작하도록 작성했다.

POSTGRES_IMAGE="postgres:18"
JDK_IMAGE="eclipse-temurin:25-jdk"
GRADLE_CACHE_VOLUME="member-api-gradle-cache"

log() { printf '\033[1;36m[%s]\033[0m %s\n' "$SERVICE_NAME" "$*"; }

fail() {
  printf '\033[1;31m[%s] ERROR:\033[0m %s\n' "$SERVICE_NAME" "$*" >&2
  exit 1
}

require_docker() {
  command -v docker >/dev/null 2>&1 || fail "docker 명령을 찾을 수 없습니다. Docker 를 설치하세요."
  docker info >/dev/null 2>&1 || fail "Docker 데몬에 연결할 수 없습니다. Docker 를 실행하세요."
}

ensure_network() {
  docker network inspect "$1" >/dev/null 2>&1 || docker network create "$1" >/dev/null
}

# 컨테이너가 하나도 붙어 있지 않을 때만 네트워크를 지운다.
remove_network_if_unused() {
  local attached
  attached=$(docker network inspect -f '{{len .Containers}}' "$1" 2>/dev/null || echo "missing")
  if [ "$attached" = "0" ]; then
    docker network rm "$1" >/dev/null 2>&1 || true
  fi
}

remove_container() {
  docker rm -f "$1" >/dev/null 2>&1 || true
}

container_running() {
  [ "$(docker inspect -f '{{.State.Running}}' "$1" 2>/dev/null)" = "true" ]
}

container_healthy() {
  [ "$(docker inspect -f '{{.State.Health.Status}}' "$1" 2>/dev/null)" = "healthy" ]
}

# wait_until <container> <timeout-seconds> <command...>
# command 가 성공할 때까지 기다린다. 컨테이너가 죽거나 시간을 넘기면 로그를 출력하고 실패한다.
wait_until() {
  local container=$1 timeout=$2 waited=0
  shift 2
  until "$@" >/dev/null 2>&1; do
    if ! container_running "$container"; then
      docker logs --tail 80 "$container" >&2 || true
      fail "$container 컨테이너가 종료되었습니다. 위 로그를 확인하세요."
    fi
    if [ "$waited" -ge "$timeout" ]; then
      docker logs --tail 80 "$container" >&2 || true
      fail "$container 가 ${timeout}초 안에 준비되지 않았습니다. 위 로그를 확인하세요."
    fi
    sleep 1
    waited=$((waited + 1))
  done
  log "$container 준비 완료 (${waited}s)"
}

# start_postgres <container> <network> <host-port: 빈 값이면 노출 안 함> <db 이름(=user=password)>
start_postgres() {
  local name=$1 network=$2 host_port=$3 db=$4
  remove_container "$name"
  log "Postgres 컨테이너 시작: $name${host_port:+ (localhost:$host_port)}"
  if [ -n "$host_port" ]; then
    docker run -d --name "$name" --network "$network" -p "127.0.0.1:${host_port}:5432" \
      -e POSTGRES_DB="$db" -e POSTGRES_USER="$db" -e POSTGRES_PASSWORD="$db" "$POSTGRES_IMAGE" >/dev/null
  else
    docker run -d --name "$name" --network "$network" \
      -e POSTGRES_DB="$db" -e POSTGRES_USER="$db" -e POSTGRES_PASSWORD="$db" "$POSTGRES_IMAGE" >/dev/null
  fi
  # 초기화 중에는 TCP 를 열지 않으므로 127.0.0.1 로 확인해야 초기화 완료 후에만 성공한다.
  wait_until "$name" 60 docker exec "$name" pg_isready -h 127.0.0.1 -U "$db" -d "$db"
}

# build_image <image> <service-dir>
build_image() {
  log "이미지 빌드: $1 (처음에는 의존성 다운로드로 몇 분 걸릴 수 있습니다)"
  docker build -t "$1" -f "$2/infra/Dockerfile" "$2"
}
