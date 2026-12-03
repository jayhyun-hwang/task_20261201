# task_20261201

멤버 조회 서비스(**member-api**)와 그룹 조회 서비스(**group-api**)를 물리적으로 분리된 두 Spring Boot 서비스로 구현했습니다.
사용자는 member-api만 호출하고, member-api는 그룹 정보를 group-api에 HTTP로 요청해 받아옵니다.

- API 명세: [docs/spec.md](docs/spec.md)
- 설계 문서: [docs/architecture.md](docs/architecture.md) (설계 결정, CQRS 구조, 오류 코드, 테스트 전략)

| 구성 요소 | 역할 | 호스트 주소 |
|---|---|---|
| `member-api` | 멤버 조회 (외부 공개) | http://localhost:8080 |
| `group-api` | 그룹 조회 (internal, member-api만 호출) | http://localhost:8081 (Swagger 확인용) |
| `member-db` | member-api 전용 PostgreSQL 18 | `localhost:25432` (db·user·password: `member`) |
| `group-db` | group-api 전용 PostgreSQL 18 | `localhost:25433` (db·user·password: `group`) |

모든 호스트 포트는 `127.0.0.1`에만 열립니다.
운영 시에는 member-api만 외부에 열고 group-api는 내부망에만 배치한다고 가정합니다. 이 과제에서는 group-api의 Swagger를 확인할 수 있도록 localhost:8081을 열어 둡니다.

## 사전 준비

실행 방법은 두 가지입니다. **Docker 컨테이너로 실행하는 방법을 권장합니다.** Docker만 있으면 되고, 테스트와 같은 환경(JDK 25 컨테이너)에서 명령 하나로 전체 스택이 뜹니다.

| | [방법 A. Docker 컨테이너 실행 (권장)](#방법-a-docker-컨테이너로-실행-권장) | [방법 B. 로컬 런타임 실행](#방법-b-로컬-런타임으로-실행) |
|---|---|---|
| 필요한 것 | Docker | Docker (DB용) + JDK 25 |
| 앱이 실행되는 곳 | 컨테이너 | 호스트의 JVM (`./gradlew bootRun`) |
| 명령 | `scripts/up.sh` | `scripts/db-up.sh` 후 서비스마다 `./gradlew bootRun` |

- **Docker**: Docker Desktop 또는 BuildKit을 지원하는 Docker Engine (23 이상). 두 방법 모두 필요합니다.
  - 방법 A는 JDK, Gradle, PostgreSQL을 설치하지 않아도 됩니다. 빌드·테스트·실행이 모두 컨테이너 안에서 이루어집니다.
- **JDK 25** (방법 B만): Gradle toolchain이 JDK 25를 찾아 빌드·실행합니다. 자동으로 내려받지는 않으므로 미리 설치해야 합니다.
  - 예: [SDKMAN](https://sdkman.io)에서 `sdk list java`로 Temurin 25 식별자(`25.x.x-tem`)를 확인해 `sdk install java <식별자>`로 설치합니다. macOS에서 SDKMAN 설치 스크립트는 Bash 4 이상이 필요합니다(`brew install bash`).
  - Gradle은 wrapper(`gradlew`)가 내려받으므로 따로 설치하지 않아도 됩니다.
- `bash`: 저장소의 스크립트는 macOS 기본 bash 3.2에서도 동작합니다.
- 비어 있어야 하는 포트: `8080`, `8081`, `25432`, `25433`. 이미 쓰고 있다면 [문제 해결](#문제-해결)을 참고하세요.
- 첫 실행 때는 Docker 이미지와 Gradle 의존성을 내려받으므로 인터넷 연결이 필요하고 몇 분 걸립니다. 그다음부터는 캐시를 씁니다.

모든 명령은 저장소 루트에서 실행합니다.

## 1. 전체 스택 실행

### 방법 A. Docker 컨테이너로 실행 (권장)

```bash
scripts/up.sh
```

스크립트는 아래 순서로 진행하고, 단계마다 준비될 때까지 기다립니다.

1. `task-net` 네트워크를 만듭니다.
2. `group-db`를 띄우고 `pg_isready`로 준비를 확인합니다.
3. `group-api` 이미지를 빌드해 띄우고 `/actuator/health`가 `UP`이 될 때까지 기다립니다.
4. `member-db`와 `member-api`도 같은 방식으로 띄웁니다.

앱이 기동하면 Flyway가 스키마와 더미 데이터(멤버 100명, 그룹 10개)를 넣습니다. DB는 볼륨을 쓰지 않으므로 다시 띄울 때마다 같은 데이터로 시작합니다.
코드를 바꾼 뒤 `scripts/up.sh`를 다시 실행하면 이미지를 다시 빌드하고 컨테이너를 교체합니다.

준비가 끝나면 다음과 같이 출력됩니다.

```
========================================================================
 전체 스택이 준비되었습니다.

 member-api (외부 공개)
   - 멤버 목록  : http://localhost:8080/api/members?page=0&size=20&sort=name,asc
   - 멤버 상세  : http://localhost:8080/api/member/tu3fgxd45k
   - Swagger UI : http://localhost:8080/swagger-ui.html
 ...
```

### 방법 B. 로컬 런타임으로 실행

DB만 컨테이너로 띄우고, 앱은 호스트의 JDK 25로 직접 실행합니다. 코드를 고치며 바로 다시 띄우거나 IDE에서 디버깅할 때 편합니다.

```bash
scripts/db-up.sh     # group-db(localhost:25433), member-db(localhost:25432)만 띄움
```

터미널 2개에서 앱을 띄웁니다. member-api가 group-api를 호출하므로 group-api를 먼저 띄웁니다.

```bash
# 터미널 1
cd group-api && ./gradlew bootRun      # http://localhost:8081

# 터미널 2
cd member-api && ./gradlew bootRun     # http://localhost:8080
```

- 별도 설정은 필요 없습니다. `application.yml`의 기본 접속 주소(DB `localhost:25432`·`25433`, group-api `http://localhost:8081`)를 그대로 씁니다.
- 더미 데이터 적재(Flyway), 로그 파일 위치(`<서비스>/logs/*.json`), JVM 시간대(UTC)는 방법 A와 같습니다.
- 앱은 각 터미널에서 Ctrl+C로 끄고, DB는 `scripts/down.sh`로 지웁니다.
- `scripts/db-up.sh`를 다시 실행하면 DB를 처음 상태로 다시 만듭니다. 앱도 다시 띄워야 Flyway가 데이터를 넣습니다.
- 방법 A와 같은 포트를 쓰므로 둘을 함께 띄울 수 없습니다. 방법 A로 띄운 앱 컨테이너가 있으면 `db-up.sh`가 멈추고 `scripts/down.sh`로 먼저 정리하라고 안내합니다.

## 2. API 호출

### 멤버 목록 `GET /api/members`

| 파라미터 | 기본값 | 규칙 |
|---|---|---|
| `page` | `0` | 0 이상 |
| `size` | `20` | 1~100 |
| `sort` | `name,asc` | `name,asc` 또는 `name,desc`. 이름이 같으면 `id` 오름차순 |

```bash
curl 'http://localhost:8080/api/members?page=0&size=3&sort=name,asc'
```

```json
{
  "members": [
    { "id": "wtw1udcqw1", "name": "Aiden Ahn", "group": "Test2", "permission": "Editor" },
    { "id": "pzg7xly2fc", "name": "Aiden Baek", "group": "Test1", "permission": "Editor" },
    { "id": "cv4np8h4re", "name": "Aiden Choi", "group": "Test6", "permission": "Admin" }
  ],
  "page": { "number": 0, "size": 3, "totalElements": 100, "totalPages": 34 }
}
```

그룹에 속하지 않은 멤버는 `group`과 `permission`이 `null`입니다.

### 멤버 상세 `GET /api/member/{memberId}`

```bash
curl http://localhost:8080/api/member/tu3fgxd45k
```

```json
{
  "id": "tu3fgxd45k",
  "name": "Ryan Lim",
  "email": "ryan.lim@company.com",
  "address": "seoul, gangnamgu",
  "registeredDate": "2026-08-15 13:00",
  "group": {
    "id": "arutjf9348",
    "name": "Test1",
    "registeredDate": "2026-08-15 13:00",
    "pricing": "Premium",
    "permission": "Editor"
  }
}
```

- 시각은 모두 **UTC**이고 `yyyy-MM-dd HH:mm` 형식입니다. 시간대 변환은 클라이언트가 합니다.
- `group.registeredDate`는 멤버가 그룹에 추가된 시각입니다.
- 그룹 미소속 멤버(예: `9gy1pjx5aa`)는 `"group": null`입니다.

### 오류 응답

오류는 RFC 9457 `ProblemDetail`(`application/problem+json`) 형식입니다. 원인을 구분하는 `code`와, 로그를 찾을 때 쓰는 `traceId` 필드가 붙습니다.

```bash
curl http://localhost:8080/api/member/zzzzzzzzz0
```

```json
{"detail":"Member not found: zzzzzzzzz0","instance":"/api/member/zzzzzzzzz0","status":404,"title":"Not Found","code":"MEMBER_NOT_FOUND","traceId":"6f1c2a9d0b7e4c33a1f58e2d9c4b7a10"}
```

| 상황 | status | code |
|---|---|---|
| page·size·sort 오류 | 400 | `INVALID_REQUEST` |
| 멤버 ID 형식 오류 (`^[a-z0-9]{10}$`가 아님) | 400 | `INVALID_MEMBER_ID` |
| 없는 멤버 | 404 | `MEMBER_NOT_FOUND` |
| group-api 연결 실패·타임아웃·5xx (1회 재시도 후) | 503 | `GROUP_SERVICE_UNAVAILABLE` |

전체 오류 코드는 [설계 문서 5장](docs/architecture.md#오류-응답)에 있습니다.

### trace ID로 요청 추적

모든 응답에는 `X-Trace-Id` 헤더가 붙습니다. member-api가 group-api를 호출할 때도 W3C `traceparent` 헤더로 같은 trace ID를 넘기므로, **한 요청의 두 서비스 로그를 trace ID 하나로 찾을 수 있습니다.**

```bash
curl -si http://localhost:8080/api/member/tu3fgxd45k | grep -i x-trace-id
# X-Trace-Id: 6f1c2a9d0b7e4c33a1f58e2d9c4b7a10

grep 6f1c2a9d0b7e4c33a1f58e2d9c4b7a10 member-api/logs/member-api.json group-api/logs/group-api.json
```

호출하는 쪽이 이미 trace를 갖고 있다면 `traceparent` 헤더를 보내면 됩니다. 그러면 그 trace ID를 이어받습니다.

```bash
curl -si -H 'traceparent: 00-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01' \
  'http://localhost:8080/api/members?size=1' | grep -i x-trace-id
# X-Trace-Id: 4bf92f3577b34da6a3ce929d0e0e4736
```

### group-api 장애 재현

```bash
docker stop group-api
curl -i http://localhost:8080/api/member/tu3fgxd45k   # 503 GROUP_SERVICE_UNAVAILABLE
curl http://localhost:8080/actuator/health            # member-api 자체는 계속 UP
docker start group-api                                # 몇 초 뒤 다시 200
```

## 3. Swagger UI

| 서비스 | Swagger UI | OpenAPI JSON |
|---|---|---|
| member-api | http://localhost:8080/swagger-ui.html | http://localhost:8080/v3/api-docs |
| group-api | http://localhost:8081/swagger-ui.html | http://localhost:8081/v3/api-docs |

group-api는 internal service입니다. 사용자의 호출 대상은 아니지만, 명세를 확인할 수 있도록 localhost:8081을 열어 두었습니다.

### API 시그니처 공유 (OpenAPI 파일)

서버를 띄우지 않아도 시그니처를 볼 수 있도록 OpenAPI 문서를 저장소에 커밋해 두었습니다. 다른 서비스나 front-end는 이 파일로 클라이언트를 만들 수 있습니다.

| 서비스 | 파일 |
|---|---|
| member-api | [`member-api/docs/openapi.yaml`](member-api/docs/openapi.yaml) |
| group-api | [`group-api/docs/openapi.yaml`](group-api/docs/openapi.yaml) |

- 각 서비스의 e2e 테스트가 실행 중인 앱의 문서와 이 파일을 비교합니다. API를 바꾸고 파일을 갱신하지 않으면 테스트가 실패하므로, 파일이 코드와 어긋나지 않습니다.
- 의도한 API 변경이면 다음 명령으로 파일을 갱신하고 함께 커밋합니다. 파일의 diff가 곧 API 변경 내역입니다.
  ```bash
  member-api/infra/test.sh e2eTest -PupdateOpenApi
  group-api/infra/test.sh e2eTest -PupdateOpenApi
  ```

## 4. 로그 확인

각 서비스는 Spring Boot structured logging(ECS 형식)으로 JSON 로그 파일을 남깁니다. 한 줄이 JSON 객체 하나입니다.

- 모든 줄에 `traceId`·`spanId`가 들어갑니다.
- `/api` 요청마다 접근 로그를 한 줄 남깁니다. 메서드, 경로, 상태 코드, 처리 시간이 들어가며, 5xx는 `WARN`, 나머지는 `INFO`입니다. 헬스체크와 Swagger 요청은 남기지 않습니다.

| 서비스 | 파일 |
|---|---|
| member-api | `member-api/logs/member-api.json` |
| group-api | `group-api/logs/group-api.json` |

```bash
tail -f member-api/logs/member-api.json
# jq가 있다면 레벨·trace ID·메시지만 보기
tail -f member-api/logs/member-api.json | jq -r '"\(.["@timestamp"]) \(.log.level) \(.traceId) \(.message)"'
```

접근 로그 한 줄의 예 (보기 좋게 줄을 나눔):

```json
{
  "@timestamp": "2026-12-04T06:40:12.345Z",
  "log": { "level": "INFO", "logger": "com.task.member.api.AccessLogFilter" },
  "service": { "name": "member-api" },
  "message": "GET /api/member/tu3fgxd45k 200 7ms",
  "traceId": "4bf92f3577b34da6a3ce929d0e0e4736",
  "spanId": "00f067aa0ba902b7",
  "http": { "request": { "method": "GET" }, "response": { "status_code": 200 } },
  "url": { "path": "/api/member/tu3fgxd45k" },
  "event": { "duration": 7012345 }
}
```

`event.duration`은 ECS 규칙에 따라 나노초 단위입니다.

- `logs/` 디렉터리는 `.gitignore`에 등록되어 있습니다.
- 컨테이너 표준 출력은 사람이 읽기 쉬운 형식입니다: `docker logs -f member-api`

## 5. 정리

```bash
scripts/down.sh
```

컨테이너 4개와 `task-net` 네트워크를 지웁니다. 방법 B로 띄운 DB 2개도 같은 명령으로 지웁니다(앱은 Ctrl+C로 끕니다). 빌드한 이미지와 Gradle 캐시까지 모두 지우려면 다음을 추가로 실행합니다.

```bash
docker image rm member-api:local group-api:local
docker volume rm member-api-gradle-cache group-api-gradle-cache
```

## 6. 테스트

### 전체 회귀 테스트

```bash
scripts/test-all.sh
```

| 단계 | 내용 | 테스트 수 |
|---|---|---|
| 1. group-api unit + e2e | 테스트 전용 `group-db-test`를 띄워 실행 | 27 + 22 |
| 2. member-api unit + e2e | 테스트 전용 `member-db-test`를 띄우고, group-api는 WireMock으로 대체 | 49 + 28 |
| 3. 풀스택 e2e | DB 2개, group-api, member-api를 격리된 네트워크(`task-e2e-net`)에 띄우고 실제 HTTP로 검증. 두 서비스 로그가 같은 trace ID로 이어지는지도 확인 | 6 |

- 테스트 DB에도 실행용과 같은 더미 데이터가 들어가고, 테스트는 그 데이터로 검증합니다.
- 테스트용 컨테이너와 네트워크는 성공·실패와 관계없이 끝나면 지웁니다.
- 테스트용 이름(`*-test`, `*-e2e`)과 네트워크를 따로 쓰고 호스트 포트를 열지 않습니다. 그래서 `scripts/up.sh`로 띄운 스택이 실행 중이어도 함께 돌릴 수 있습니다.
- 세 단계를 모두 실행한 뒤 요약을 출력하고, 하나라도 실패하면 0이 아닌 종료 코드로 끝납니다.

```
[test-all] ========== 전체 회귀 테스트 결과 ==========
  PASS  group-api unit + e2e
  PASS  member-api unit + e2e
  PASS  풀스택 e2e
```

캐시가 있을 때 약 2~3분 걸립니다.

### 서비스별 테스트

```bash
group-api/infra/test.sh                 # unit + e2e
member-api/infra/test.sh                # unit + e2e
member-api/infra/test.sh test           # unit만
member-api/infra/test.sh e2eTest --tests '*MemberApiE2ETest*'   # Gradle 인자를 그대로 넘길 수 있음
```

### 테스트 리포트

- HTML 리포트: `group-api/build/reports/tests/`, `member-api/build/reports/tests/` (스위트별 `test/`, `e2eTest/`, `systemTest/`)
- 테스트 중 앱 로그: `*/build/logs/`, 풀스택 e2e 로그: `*/build/system-test-logs/`

## 7. 서비스 개별 실행과 설정

전체 스택 대신 서비스 하나만 띄우거나 내릴 수 있습니다. member-api는 group-api를 호출하므로 group-api를 먼저 띄웁니다.

```bash
group-api/infra/run.sh     # group-db + group-api
member-api/infra/run.sh    # member-db + member-api
member-api/infra/stop.sh
group-api/infra/stop.sh

group-api/infra/db.sh up   # DB만 (방법 B). 'down' 으로 정리
member-api/infra/db.sh up
```

`run.sh`는 다음 환경 변수로 설정을 바꿀 수 있습니다. `db.sh`도 `DB_HOST_PORT`와 `NETWORK`를 같은 뜻으로 씁니다.

| 변수 | 기본값 | 설명 |
|---|---|---|
| `APP_HOST_PORT` | `8080` / `8081` | 앱을 노출할 호스트 포트. 빈 값이면 노출하지 않음 |
| `DB_HOST_PORT` | `25432` / `25433` | DB를 노출할 호스트 포트. 빈 값이면 노출하지 않음 |
| `NETWORK` | `task-net` | Docker 네트워크 (두 서비스가 같아야 함) |
| `LOG_DIR` | `<서비스>/logs` | JSON 로그를 쓸 호스트 디렉터리 |
| `GROUP_API_BASE_URL` | `http://group-api:8081` | (member-api) group-api 주소 |

member-api 앱 설정은 `member-api/src/main/resources/application.yml`에 있습니다. group-api 호출 타임아웃은 `GROUP_API_CONNECT_TIMEOUT`(기본 `1s`)과 `GROUP_API_READ_TIMEOUT`(기본 `2s`)으로 바꿀 수 있습니다.

## 문제 해결

**포트가 이미 사용 중이라는 오류** (`Bind for 127.0.0.1:25432 failed: port is already allocated`)

- DB 포트는 디버깅용입니다. 열지 않아도 앱은 Docker 네트워크로 DB에 접속하므로 문제없습니다.
  ```bash
  DB_HOST_PORT= scripts/up.sh
  ```
- 앱 포트를 바꾸려면 서비스별로 따로 띄웁니다. `scripts/up.sh`에 `APP_HOST_PORT`를 주면 두 서비스에 같은 값이 적용되기 때문입니다.
  ```bash
  APP_HOST_PORT=18081 group-api/infra/run.sh
  APP_HOST_PORT=18080 member-api/infra/run.sh
  ```

- 방법 B(로컬 런타임)에서는 앱이 호스트 포트로 DB에 접속하므로 DB 포트를 닫을 수 없습니다. 포트를 바꿀 때는 앱에도 같은 값을 환경 변수로 넘깁니다. `SERVER_PORT`(앱 포트), `SPRING_DATASOURCE_URL`(DB 주소), `GROUP_API_BASE_URL`(member-api가 호출할 group-api 주소)를 씁니다.
  ```bash
  DB_HOST_PORT=35432 member-api/infra/db.sh up
  cd member-api && SPRING_DATASOURCE_URL=jdbc:postgresql://localhost:35432/member ./gradlew bootRun
  ```

**방법 B에서 `Cannot find a Java installation ... languageVersion=25`**: JDK 25가 없거나 Gradle이 찾지 못한 경우입니다. [사전 준비](#사전-준비)대로 JDK 25를 설치하거나 `JAVA_HOME`을 JDK 25로 지정합니다.

**앱이 준비되지 않고 시간 초과로 끝남**: 스크립트가 해당 컨테이너의 마지막 로그를 출력합니다. `docker logs member-api`로 전체 로그를 확인할 수 있습니다.

**Linux에서 `build/` 디렉터리를 지울 수 없음**: 테스트 컨테이너는 root로 실행되므로, Linux 호스트에서는 `build/`가 root 소유로 만들어질 수 있습니다. `sudo rm -rf group-api/build member-api/build`로 지웁니다. macOS의 Docker Desktop에서는 해당하지 않습니다.

## CQRS 적용 범위

명세의 API 4개는 모두 조회이고 쓰기 기능이 없습니다. 그래서 **Query 측만 구현**하고, 쓰지 않을 Command 측 코드는 미리 만들지 않았습니다.

지금 분리되어 있는 것:

- **유스케이스마다 Query 객체와 QueryHandler를 둡니다.** 예: `GetMembersQuery` → `GetMembersHandler`. Controller는 요청을 Query로 바꿔 Handler에 넘기기만 합니다. 입력 검증은 Query 생성 시점에 합니다.
- **읽기 전용 포트를 둡니다.** `MemberReadPort`, `GroupReadPort`, `GroupQueryPort`. application 계층은 이 인터페이스만 알고, DB·HTTP 구현은 infrastructure에 있습니다.
- **조회 모델은 응답에 맞춘 View입니다.** JPA 엔티티나 도메인 애그리거트를 거치지 않고, 화면(응답)에 필요한 컬럼만 SQL 프로젝션으로 읽어 View를 바로 만듭니다.
- 계층 의존 방향은 ArchUnit 테스트로 강제합니다.

쓰기 기능이 생기면:

1. `application/command/`에 Command와 CommandHandler를 둡니다.
2. `domain`에 애그리거트와 불변식을 둡니다.
3. 쓰기 포트(`MemberWritePort` 등)와 그 구현을 추가합니다.

Query 측 코드는 바꾸지 않아도 됩니다. 조회 부하가 커지면 읽기 포트 구현만 읽기 복제본이나 별도 조회 저장소로 바꿀 수 있습니다. 자세한 내용은 [설계 문서 6장·10장](docs/architecture.md#6-서비스-내부-구조-cqrs--포트어댑터)에 있습니다.

## 디렉터리 구조

```
├─ docs/                # 명세, 설계 문서
├─ scripts/             # up.sh, down.sh, db-up.sh, test-all.sh (두 서비스를 묶어 다룸)
├─ group-api/           # 독립된 Gradle 빌드
│  ├─ docs/openapi.yaml # API 시그니처 (e2e 테스트가 코드와 일치 여부를 검증)
│  ├─ infra/            # Dockerfile, db/migration·seed, run·stop·db·test 스크립트
│  └─ src/              # main, test(unit), e2eTest
└─ member-api/          # 독립된 Gradle 빌드
   ├─ docs/openapi.yaml
   ├─ infra/
   └─ src/              # main, test(unit), e2eTest, systemTest(풀스택 e2e)
```

두 서비스는 코드·빌드·DB를 공유하지 않습니다. 자세한 내용은 [설계 문서](docs/architecture.md)를 참고하세요.

## 사용한 AI 도구

| 항목 | 내용 |
|---|---|
| 도구 | [Claude Code](https://claude.com/claude-code) (Anthropic CLI, v2.1.335) |
| 모델 | Claude Opus 5.5 (`claude-opus-5-5`) |

## AI 세션 기록

- AI와 주고받은 질문·답변은 [`ai-logs/`](ai-logs/)에 세션별 Markdown 파일(`<시작시각>_<세션ID>.md`)로 시간 순서대로 자동 기록됩니다.
- Claude Code 훅(`.claude/settings.json`의 UserPromptSubmit · Stop · SessionEnd)이 `.claude/hooks/ai_log.py`를 실행해, 매번 세션 transcript 전체를 다시 읽어 로그를 만들기 때문에 빠지거나 중복되는 내용이 없습니다.
