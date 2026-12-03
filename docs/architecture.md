# 설계 문서

[API 명세](spec.md)와 과제 조건을 바탕으로 정한 구조와 설계 결정을 정리한다.

## 1. 요구사항

### 과제 요약

- 멤버 조회 서비스(**member-api**)와 그룹 조회 서비스(**group-api**)를 각각 구현한다.
- member-api는 멤버 summary 목록 API와 멤버 상세 API를 제공한다.
  - 멤버 기본 정보는 자기 data store(member-db)에 직접 접근해 조회한다.
  - 멤버가 속한 그룹 정보는 group-api를 호출해 얻는다.
- group-api는 그룹 summary 목록 API와 그룹 상세 API를 제공한다. 둘 다 멤버 ID를 인자로 받아 그룹 정보를 반환한다.

### 필수 조건

- **물리적으로 분리된 2개 서비스**로 구현한다.
  - 사용자는 member-api를 호출해 멤버 정보를 얻는다.
  - group-api는 사용자에게 직접 노출되지 않는 **internal service**로 운영한다.
- **서비스 간 직접 참조(Direct Reference)는 불가**하다. 필요한 데이터는 네트워크를 통해 상대 서비스의 API를 호출해 얻는다.
  - 이 설계에서 직접 참조는 다음 세 가지를 뜻하고, 모두 금지한다: 코드·모듈 공유, 상대 서비스 DB 접근, 프로세스 내부 호출.
  - 메시지 브로커도 쓰지 않는다.

### 그 밖의 조건

- 두 서비스는 localhost에서 포트로 구분한다.
- 멤버는 그룹에 0~1개 소속된다. 그룹에는 여러 멤버가 있다.
  - 요금제(Pricing): `Free` / `Advanced` / `Premium`
  - 그룹 내 권한(Permission): `Viewer` / `Editor` / `Admin`
- JDK 25, Kotlin 2.3+, Spring Boot 4.1+, Gradle 9+로 CQRS 형태의 변경에 쉬운 구조를 만든다.
- 서비스별 Postgres를 1개씩 둔다. docker compose 없이 docker 스크립트로 모든 컨테이너를 구동한다. 로컬에는 Docker만 있으면 된다.
- 로그는 JSON 파일로 기록하고 git에서 제외한다. 명세는 Swagger UI로 확인한다.
- 더미 데이터는 멤버 100명, 그룹 10개다.
- 테스트는 테스트 전용 DB를 띄워 실행하고 끝나면 종료한다. unit과 e2e를 작성하고, 모든 작업이 끝나면 전체 회귀 테스트를 실행한다.
- 실행 방법을 README에 자세히 설명한다.

### 요구사항 추적

| 요구사항 | 반영 위치 |
|---|---|
| 물리적으로 분리된 2개 서비스 | 서비스마다 독립된 Gradle 빌드, Docker 이미지, 컨테이너, DB를 둔다 (3장, 4장) |
| group-api는 internal service | 사용자 호출 대상은 member-api뿐이다. localhost:8081은 Swagger 확인용으로만 열어 둔다 (결정 8, 4장) |
| 직접 참조 금지, 네트워크 API 호출로만 데이터 획득 | 공유 코드 없음, 상대 DB 접근 없음. `GroupQueryPort` → HTTP 호출 (결정 1, 6장) |
| 멤버 summary 목록·상세 API | `GET /api/members`, `GET /api/member/{memberId}` (5장) |
| 멤버 기본 정보는 member-db에서 직접 조회 | `MemberReadPort` → `JdbcMemberReadAdapter` (6장, 7장) |
| 그룹 정보는 group-api 호출로 획득 | 목록은 summary 1회, 상세는 `/api/group` 1회 호출 (6장 요청 흐름) |
| 그룹 summary·상세 API, 멤버 ID를 인자로 | `GET /api/groups/summary?memberIds=`, `GET /api/group?memberId=` (5장) |
| 그룹 소속 0~1개, Pricing, Permission | `group_members.member_id` PK, check 제약 (7장) |
| 하위 path·query string 자유 정의 | 5장 |
| JDK 25, Kotlin 2.3+, Spring Boot 4.1+, Gradle 9+ 최신 스펙 활용 | 11장 |
| CQRS, 변경에 쉬운 구조 | 6장, 10장 |
| 성공·실패 테스트, unit + e2e, 전체 회귀 | 9장 |
| 테스트 전용 DB(더미 데이터 포함) 기동 후 종료 | 9장 |
| 로그 JSON 파일, `.gitignore` 등록 | 8장 (접근 로그·trace ID 포함) |
| 시그니처 공유 (명세: "구현된 시그니처를 제공", "시그니처를 공유") | 5장 API 시그니처 공유 (OpenAPI 스냅샷) |
| Swagger UI로 명세 확인 | 5장 |
| 컨테이너 실행, 로컬엔 Docker만, compose 없이 docker 스크립트 | 3장, 4장 |
| 서비스별 Postgres 2개 | 4장, 7장 |
| 디렉터리 구조 (`docs/`, `*/infra/`) | 3장 |
| 더미 데이터 멤버 100명, 그룹 10개 | 7장 |
| 실행 방법 상세 설명 | README (12장 4단계) |

## 2. 설계 결정

| # | 쟁점 | 결정 |
|---|---|---|
| 1 | 서비스 간 코드 공유 | **금지.** 공유 client 모듈을 두지 않는다. member-api는 group-api 응답용 DTO와 HTTP 클라이언트를 직접 갖는다. 계약은 group-api의 OpenAPI 문서와 테스트로 맞춘다. |
| 2 | group-api 장애·타임아웃 | member-api는 목록과 상세 모두 **503 + ProblemDetail**로 응답한다 (재시도 1회 후). 그룹 정보를 비운 부분 응답은 하지 않는다. |
| 3 | 그룹 소속 | **0~1개.** 미소속 멤버는 목록에서 `group`·`permission`이 `null`이고, 상세에서 `group`이 `null`이다. |
| 4 | 목록 페이징 메타데이터 | 명세 필드는 그대로 두고 `page` 객체를 추가한다. |
| 5 | 요청 파라미터 전달 | GET 요청의 Body는 받지 않는다. **query string**(또는 path)으로만 받는다. |
| 6 | summary의 의미 | `totalMemberCount`는 그룹 전체 인원이다. `members`에는 요청한 멤버 중 그 그룹 소속인 멤버만 담는다. 없는 ID는 무시하고, 중복 ID는 하나로 합친다. |
| 7 | 상세의 `group.registeredDate` | 멤버가 그룹에 추가된 시각이다 (group-api `/api/group`의 값). 그룹 생성 시각은 노출하지 않는다. |
| 8 | 서비스 구분과 group-api 노출 | 포트로 구분한다: member-api `8080`, group-api `8081`. group-api는 internal service로서 member-api만 호출하는 대상이다. **운영 시 group-api는 내부망에만 배치하고 member-api만 외부에 연다고 가정한다.** 이 과제에서는 Swagger 확인을 위해 localhost:8081을 열어 두고, 사용자의 직접 호출을 기술적으로 막지는 않는다. |
| 9 | CQRS Command 측 | 명세에 쓰기 기능이 없으므로 **Query 측만 구현**한다. Command 측 확장 방법은 [10장](#10-확장-지점)에 적는다. |
| 10 | 테스트 실행 | 스크립트가 테스트 DB 컨테이너를 띄우고, Gradle도 컨테이너에서 실행한 뒤 종료 시 정리한다. **테스트 DB에도 더미 데이터를 넣고** 그 데이터로 테스트한다. |
| 11 | 시간 | 모두 **UTC**로 다룬다. DB는 `timestamptz`를 쓰고, 응답은 명세 형식 `yyyy-MM-dd HH:mm`(UTC)을 따른다. 시간대 변환은 클라이언트가 한다. |
| 12 | ID 형식 | 영소문자와 숫자로 된 10자리(`^[a-z0-9]{10}$`)다. 형식이 다르면 400으로 응답한다. |

## 3. 디렉터리 구조

```
task_20261201/
├─ README.md                    # 실행 방법, 사용 도구/모델
├─ CLAUDE.md
├─ docs/
│  ├─ spec.md                   # 원본 API 명세
│  └─ architecture.md           # 이 문서
├─ scripts/                     # 두 서비스를 묶어 다루는 스크립트
│  ├─ up.sh / down.sh           # 전체 스택 구동/정리
│  ├─ db-up.sh                  # DB 2개만 구동 (앱을 로컬 런타임으로 실행할 때)
│  └─ test-all.sh               # 전체 회귀 테스트
├─ group-api/                   # 독립된 Gradle 빌드 (자체 wrapper·버전 카탈로그)
│  ├─ docs/openapi.yaml         # API 시그니처 스냅샷 (5장)
│  ├─ infra/
│  │  ├─ Dockerfile             # 멀티스테이지: temurin 25 JDK로 Gradle 빌드 → temurin 25 JRE 실행
│  │  ├─ db/migration/          # 스키마 (Flyway)
│  │  ├─ db/seed/               # 더미 데이터 (Flyway, 로컬·테스트 공통)
│  │  ├─ lib.sh                 # 스크립트 공통 함수 (서비스마다 각자 갖는다)
│  │  ├─ run.sh / stop.sh       # 이 서비스의 DB·앱 컨테이너 구동/정리
│  │  ├─ db.sh                  # 이 서비스의 DB 컨테이너만 구동/정리 (로컬 런타임 실행용)
│  │  └─ test.sh                # 테스트 DB 기동 → 컨테이너에서 gradle test → 정리
│  ├─ src/main/kotlin/com/task/group/
│  ├─ src/test/kotlin/          # unit
│  ├─ src/e2eTest/kotlin/       # e2e (실제 DB 연동)
│  └─ logs/                     # JSON 로그 (git 제외)
└─ member-api/
   ├─ docs/openapi.yaml
   ├─ infra/                    # group-api와 같은 구성
   ├─ src/main/kotlin/com/task/member/
   ├─ src/test/kotlin/          # unit
   ├─ src/e2eTest/kotlin/       # e2e (실제 DB + WireMock group-api)
   ├─ src/systemTest/kotlin/    # 풀스택 e2e (실제 group-api 연동)
   └─ logs/
```

- 두 서비스는 서로를 참조하지 않는다. 각자 독립된 Gradle 빌드이고 Docker 이미지도 따로 만든다.
- `infra/lib.sh`도 공유하지 않고 서비스마다 하나씩 둔다. 한 서비스 디렉터리만 떼어 내도 스스로 빌드·실행·테스트할 수 있게 하려는 것이다.
- `infra/db`는 Gradle 리소스 디렉터리로 등록해 Flyway가 classpath에서 읽는다. SQL 파일은 `infra/`에만 둔다.

## 4. 런타임 구성

```mermaid
flowchart LR
    client([Client / Swagger UI]) -->|":8080"| member[member-api]
    member -->|"HTTP :8081"| group[group-api]
    member --> mdb[(member-db<br/>postgres 18)]
    group --> gdb[(group-db<br/>postgres 18)]
```

| 컨테이너 | 내부 포트 | 호스트 포트 | 비고 |
|---|---|---|---|
| member-api | 8080 | 8080 | 외부 공개 API |
| group-api | 8081 | 8081 | internal (사용자 호출 대상 아님). Swagger 확인용으로 호스트에 노출 |
| member-db | 5432 | 25432 | 디버깅용 노출 (흔히 쓰는 5432·15432와 충돌하지 않게 고름) |
| group-db | 5432 | 25433 | 디버깅용 노출 |

- 호스트 포트는 모두 `127.0.0.1`에만 바인딩한다. `APP_HOST_PORT`·`DB_HOST_PORT` 환경 변수로 바꾸거나, 빈 값을 주면 노출하지 않는다.
- 컨테이너는 모두 `task-net` 네트워크에 붙는다. member-api는 `http://group-api:8081`로 group-api를 호출한다. 이 주소는 `GROUP_API_BASE_URL`로 바꿀 수 있다.
- DB는 볼륨을 쓰지 않는다. 기동할 때마다 같은 더미 데이터로 시작한다.
- 컨테이너와 JVM의 시간대는 `UTC`로 고정한다.

### 기동 순서와 준비 확인

1. 네트워크를 만들고 member-db와 group-db를 띄운다. 스크립트는 `pg_isready`가 성공할 때까지 기다린다.
2. group-api를 띄운다. `/actuator/health`가 `UP`이 될 때까지 기다린다.
3. member-api를 띄우고 같은 방식으로 기다린다.
4. 정해진 시간 안에 준비되지 않으면 해당 컨테이너의 로그를 출력하고 실패로 끝낸다.

- Actuator는 `health`만 노출한다.
- member-api의 health에는 group-api 상태를 넣지 않는다. group-api 장애가 member-api 재시작 같은 연쇄 장애로 번지지 않게 하려는 것이다. group-api 장애는 API 응답(503)으로만 드러난다.

## 5. API

명세는 기준 path만 정했으므로 하위 path와 query string은 아래처럼 정한다. 응답 필드의 값 표기는 명세를 따른다 (`Premium`, `Editor` 등).

### member-api (`:8080`)

#### `GET /api/members` — 멤버 목록

| 파라미터 | 위치 | 기본값 | 규칙 |
|---|---|---|---|
| `page` | query | `0` | 0 이상 |
| `size` | query | `20` | 1~100 |
| `sort` | query | `name,asc` | `name,asc` 또는 `name,desc`만 허용. 이름이 같으면 `id` 오름차순으로 2차 정렬 |

```json
{
  "members": [
    { "id": "tu3fgxd45k", "name": "user1", "group": "Test1", "permission": "Editor" },
    { "id": "q8w2mzk1ab", "name": "user3", "group": null, "permission": null }
  ],
  "page": { "number": 0, "size": 20, "totalElements": 100, "totalPages": 5 }
}
```

#### `GET /api/member/{memberId}` — 멤버 상세

응답은 명세와 같다. 그룹 미소속이면 `"group": null`이다.

### group-api (`:8081`, internal)

#### `GET /api/groups/summary?memberIds=a,b,c` — 멤버 ID 배열 기반 그룹 요약

- `memberIds`: 1~100개. 쉼표로 구분하거나 파라미터를 반복해서 보낸다.
- 응답은 명세와 같다. 소속된 그룹이 하나도 없으면 `"groups": []`다.

#### `GET /api/group?memberId=...` — 특정 멤버의 소속 그룹 상세

- 응답은 명세와 같다. 소속 그룹이 없으면 404 `MEMBER_GROUP_NOT_FOUND`다.

### 오류 응답

모든 오류는 RFC 9457 `ProblemDetail` 형식이다. 식별용 `code` 필드와, 로그를 찾기 위한 `traceId` 필드를 추가한다.

```json
{
  "type": "about:blank",
  "title": "Not Found",
  "status": 404,
  "detail": "Member not found: zzzzzzzzz0",
  "instance": "/api/member/zzzzzzzzz0",
  "code": "MEMBER_NOT_FOUND",
  "traceId": "4bf92f3577b34da6a3ce929d0e0e4736"
}
```

- 모든 응답(성공 포함)에 `X-Trace-Id` 헤더로 같은 trace ID를 내려준다 ([8장](#8-로깅과-추적)).

| 서비스 | 상황 | status | code |
|---|---|---|---|
| member | page·size·sort 형식 오류, 허용되지 않은 정렬 키 | 400 | `INVALID_REQUEST` |
| member | memberId 형식 오류 | 400 | `INVALID_MEMBER_ID` |
| member | 멤버 없음 | 404 | `MEMBER_NOT_FOUND` |
| member | group-api 연결 실패·타임아웃·5xx (재시도 1회 후) | 503 | `GROUP_SERVICE_UNAVAILABLE` |
| member | group-api 계약 위반 (예상하지 못한 4xx, `code` 없는 404, 형식이 틀린 멤버 ID·시각) | 500 | `INTERNAL_ERROR` |
| group | summary: `memberIds` 누락·빈 값·중복 제거 후 100개 초과 | 400 | `INVALID_REQUEST` |
| group | summary: ID 중 하나라도 형식 오류 | 400 | `INVALID_MEMBER_ID` |
| group | 상세: `memberId` 누락 | 400 | `INVALID_REQUEST` |
| group | 상세: `memberId` 형식 오류 | 400 | `INVALID_MEMBER_ID` |
| group | 상세: 소속 그룹 없음 (없는 멤버 ID 포함) | 404 | `MEMBER_GROUP_NOT_FOUND` |
| 공통 | 없는 경로 | 404 | `NOT_FOUND` |
| 공통 | 허용하지 않는 HTTP 메서드 | 405 | `METHOD_NOT_ALLOWED` |
| 공통 | 그 밖의 예상하지 못한 오류 | 500 | `INTERNAL_ERROR` |

### Swagger UI

- member-api: http://localhost:8080/swagger-ui.html
- group-api: http://localhost:8081/swagger-ui.html

### API 시그니처 공유 (OpenAPI 스냅샷)

명세는 "구현된 시그니처를 다른 서비스나 front-end에 제공"하고 "시그니처를 공유"하도록 요구한다. 결정 1에 따라 호출 코드(클라이언트 모듈)는 공유하지 않고, **OpenAPI 문서를 저장소에 커밋해 공유**한다.

- 파일: [`member-api/docs/openapi.yaml`](../member-api/docs/openapi.yaml), [`group-api/docs/openapi.yaml`](../group-api/docs/openapi.yaml)
- 각 서비스의 e2e 테스트가 실행 중인 앱의 `/v3/api-docs.yaml`과 이 파일을 비교한다. API를 바꾸고 파일을 갱신하지 않으면 테스트가 실패하므로 문서가 코드와 어긋나지 않는다.
- 의도한 변경이면 `{service}/infra/test.sh e2eTest -PupdateOpenApi`로 갱신한다. 파일의 diff가 곧 API 변경 내역이 된다.
- 출력을 고정하려고 키를 정렬하고(`springdoc.writer-with-order-by-keys`), server URL을 상대 경로 `/`로 둔다.
- 서비스 디렉터리 안에 두는 이유: 테스트 컨테이너는 서비스 디렉터리만 마운트하므로, 서비스마다 스스로 생성·검증할 수 있어야 한다.

## 6. 서비스 내부 구조 (CQRS + 포트/어댑터)

```
com.task.member                     com.task.group
├─ api/                             ├─ api/
├─ application/                     ├─ application/
│  ├─ query/                        │  ├─ query/
│  └─ port/                         │  └─ port/
├─ domain/                          ├─ domain/
└─ infrastructure/                  └─ infrastructure/
   ├─ persistence/                     ├─ persistence/
   ├─ groupclient/                     └─ config/
   └─ config/
```

| 계층 | 역할 | 예시 |
|---|---|---|
| `api` | 들어오는 쪽 어댑터. 요청 검증, Query 생성, 응답 DTO 변환, 예외 → ProblemDetail, 접근 로그·`X-Trace-Id` | `MemberQueryController`, `ApiExceptionHandler`, `AccessLogFilter` |
| `application/query` | Query 객체, `QueryHandler`, 조회 전용 모델(View) | `GetMembersQuery`, `GetMembersHandler`, `MemberSummaryView` |
| `application/port` | 나가는 쪽 의존을 추상화한 인터페이스 | `MemberReadPort`, `GroupQueryPort` |
| `domain` | 값 객체와 규칙. 프레임워크에 의존하지 않는다 | `MemberId`, `Permission`·`Pricing`(group-api) |
| `infrastructure/persistence` | JdbcClient로 조회 모델 전용 SQL을 실행하는 포트 구현 | `JdbcMemberReadAdapter` |
| `infrastructure/groupclient` | group-api HTTP 클라이언트(`@HttpExchange`)와 **자체 DTO**, 클라이언트 등록·재시도 활성화 설정, 응답을 포트 모델로 바꾸고 실패를 원인별 예외로 옮기는 포트 구현 | `GroupApiClient`, `GroupApiClientConfig`, `GroupQueryAdapter` |
| `infrastructure/config` | OpenAPI 설정 | `OpenApiConfig` |

- **의존 방향:** `api → application → domain`. `infrastructure`는 `application/port`를 구현한다. `application`은 `api`나 `infrastructure`를 모른다. 이 규칙은 ArchUnit 테스트(`ArchitectureTest`)로 검증한다.
- `QueryHandler` 같은 공통 추상화도 서비스마다 각자 정의한다 (결정 1).
- 조회 측은 JPA 엔티티 대신 화면(응답)에 맞춘 SQL 프로젝션으로 View를 바로 만든다.

### 요청 흐름

멤버 목록. 페이지 단위로 group-api를 1번만 호출하므로 N+1이 생기지 않는다.

```mermaid
sequenceDiagram
    participant C as Client
    participant M as member-api
    participant MDB as member-db
    participant G as group-api
    C->>M: GET /api/members?page=0&size=20&sort=name,asc
    M->>MDB: 이름 정렬로 한 페이지 조회 + 전체 개수
    M->>G: GET /api/groups/summary?memberIds=...(페이지 내 ID)
    G-->>M: groups[]
    M->>M: memberId 기준으로 그룹명·권한 결합 (미소속 → null)
    M-->>C: 200 { members, page }
```

멤버 상세:

```mermaid
sequenceDiagram
    participant C as Client
    participant M as member-api
    participant MDB as member-db
    participant G as group-api
    C->>M: GET /api/member/{memberId}
    M->>MDB: 멤버 조회
    alt 멤버 없음
        M-->>C: 404 MEMBER_NOT_FOUND
    else 멤버 있음
        M->>G: GET /api/group?memberId=...
        alt 200
            M-->>C: 200 (group 포함)
        else 404 MEMBER_GROUP_NOT_FOUND
            M-->>C: 200 (group: null)
        else 연결 실패·타임아웃·5xx (재시도 1회 후)
            M-->>C: 503 GROUP_SERVICE_UNAVAILABLE
        end
    end
```

### group-api 호출 정책

- 연결 타임아웃 1초, 읽기 타임아웃 2초 (`GROUP_API_CONNECT_TIMEOUT`·`GROUP_API_READ_TIMEOUT`으로 변경 가능)
- 재시도: 연결 실패·타임아웃·5xx일 때만 100ms 뒤 1회 (GET은 멱등). 4xx는 재시도하지 않는다.
- `GroupQueryAdapter`가 실패를 두 가지 예외로 나눈다.
  - `GroupServiceUnavailableException`: 연결 실패·타임아웃·5xx. 재시도 대상이고, 재시도 후에도 실패하면 503이다.
  - `GroupServiceContractException`: 예상하지 못한 4xx, `code` 없는 404, 응답 형식 불일치(형식이 틀린 멤버 ID·시각 등). 재시도해도 결과가 같으므로 바로 500이다. group-api가 준 값의 형식 오류를 사용자 요청 오류(400)로 내보내지 않는다.
- 상세 조회의 404는 `code`가 `MEMBER_GROUP_NOT_FOUND`일 때만 "미소속"으로 본다. 경로 오류 같은 다른 404를 미소속으로 잘못 처리하지 않으려는 것이다.

## 7. 데이터 모델과 더미 데이터

### member-db

`members`

| 컬럼 | 타입 | 비고 |
|---|---|---|
| `id` | `varchar(10)` PK | `^[a-z0-9]{10}$` |
| `name` | `varchar(100)` not null | |
| `email` | `varchar(255)` not null, unique | |
| `address` | `varchar(255)` | |
| `registered_at` | `timestamptz` not null | 가입 시각 (UTC) |

- 인덱스 `(name, id)`: 이름 정렬 페이징용

### group-db

`groups`

| 컬럼 | 타입 | 비고 |
|---|---|---|
| `id` | `varchar(10)` PK | |
| `name` | `varchar(100)` not null, unique | |
| `pricing` | `varchar(20)` not null | `FREE` / `ADVANCED` / `PREMIUM` (check 제약) |
| `created_at` | `timestamptz` not null | 내부 관리용, API로 노출하지 않음 |

`group_members`

| 컬럼 | 타입 | 비고 |
|---|---|---|
| `member_id` | `varchar(10)` PK | 멤버 ID 논리 키. PK라서 멤버당 그룹은 최대 1개 |
| `group_id` | `varchar(10)` not null, FK → `groups.id` | |
| `permission` | `varchar(20)` not null | `VIEWER` / `EDITOR` / `ADMIN` (check 제약) |
| `registered_at` | `timestamptz` not null | 그룹에 추가된 시각 (UTC) |

- 인덱스 `group_id`: 그룹별 인원 집계용
- member-db와는 DB가 다르므로 `member_id`에 FK를 걸 수 없다. 정합성은 더미 데이터에서 맞춘다.

### 더미 데이터

- **멤버 100명** (member-db)
  - 고정 ID를 쓰므로 실행할 때마다 같다.
  - 이름은 다양하게 짓고, 2차 정렬을 확인할 수 있게 동명이인을 일부 넣는다.
- **그룹 10개** (group-db): 요금제를 섞어서 배정한다.
- **소속** (group-db `group_members`)
  - 멤버 대부분을 그룹에 고르지 않게 나눠 배정하고, **일부(예: 5명)는 미소속**으로 둔다.
  - 그룹마다 `Admin`을 1명 이상 둔다.
- 두 DB의 seed는 같은 멤버 ID 목록을 쓴다. 이는 데이터 값을 맞춘 것이고 코드 참조가 아니다.
- seed는 로컬 실행과 테스트 DB에 똑같이 적용한다 (결정 10).

## 8. 로깅과 추적

- Spring Boot structured logging(ECS 형식)으로 **JSON 파일**을 기록한다: `{service}/logs/{service}.json`
- 컨테이너의 `/app/logs`를 호스트 `{service}/logs/`에 마운트한다. `logs/`는 `.gitignore`로 제외한다.
- 콘솔에는 사람이 읽기 쉬운 형식으로 출력한다.
- 파일은 크기와 날짜 기준으로 순환한다 (Boot 기본 정책).
- 로그 위치는 `LOG_DIR` 환경 변수로 바꾼다. 테스트는 `build/logs/`에, 풀스택 e2e는 `build/system-test-logs/`에 기록해 개발용 로그와 섞이지 않는다.
- member-api는 group-api 호출 실패를 호출 경로·원인과 함께 남긴다. 연결 실패·5xx는 `WARN`, 계약 위반은 `ERROR` 레벨이다.

### 분산 추적 (trace ID)

- Micrometer Tracing(OpenTelemetry 브리지)으로 요청마다 trace ID를 만든다. 수집기가 없으므로 exporter는 두지 않는다. `spring-boot-starter-opentelemetry`는 OTLP exporter와 메트릭 푸시까지 포함해, 수집기 없이 연결 실패 경고만 남기므로 쓰지 않는다.
- 전파는 W3C `traceparent` 헤더로 한다.
  - 클라이언트가 `traceparent`를 보내면 그 trace를 이어받는다.
  - member-api가 group-api를 호출할 때(재시도 포함) 같은 trace ID를 넘긴다. 그래서 한 사용자 요청의 두 서비스 로그가 같은 trace ID를 갖는다.
- trace ID·span ID는 MDC를 거쳐 **모든 JSON 로그 줄**에 `traceId`·`spanId` 필드로 들어간다.
- 모든 응답에 `X-Trace-Id` 헤더를, 오류 응답에는 `traceId` 필드를 넣는다. 사용자가 오류를 알릴 때 이 값으로 두 서비스의 로그를 바로 찾는다.
- 샘플링은 100%다. exporter가 없어 비용이 작고, 모든 요청의 로그를 이어 볼 수 있어야 하기 때문이다.

### 접근 로그

`AccessLogFilter`가 `/api/**` 요청이 끝날 때 한 줄을 남긴다. 5xx는 `WARN`, 나머지는 `INFO`다. 헬스체크(10초마다 호출)와 Swagger 요청은 남기지 않는다. 필드 이름은 ECS를 따른다 (`event.duration`은 나노초).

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

## 9. 테스트 전략

| 종류 | 위치 | 대상 | 외부 의존 | 개수 (group / member) |
|---|---|---|---|---|
| unit | `src/test` | QueryHandler(포트를 가짜 객체로 대체), 값 객체 검증, Controller(`@WebMvcTest`), group-api 응답·오류 변환, 계층 의존 규칙 | 없음 | 27 / 49 |
| e2e | `src/e2eTest` | 앱을 실제로 기동해 HTTP로 호출 (성공·실패 케이스, trace 전파·접근 로그, OpenAPI 스냅샷) | 테스트 DB(더미 데이터). member-api는 group-api를 WireMock으로 대체 | 22 / 28 |
| 풀스택 e2e | member-api `src/systemTest` | 실제 member-api → group-api → DB 2개 연동, 두 서비스 로그가 같은 trace ID로 이어지는지 | 4개 컨테이너 모두 | – / 6 |

전체 회귀(`scripts/test-all.sh`)는 132개다.

**실패 케이스 예시**
- 형식 오류(400)
- 없는 멤버(404)
- 미소속 멤버(`group: null`)
- group-api 5xx·연결 끊김(재시도 1회 → 503, 호출 2번), 읽기 타임아웃(503)
- group-api 계약 위반: 예상하지 못한 4xx, 형식이 틀린 멤버 ID 등 (재시도 없이 500, 호출 1번)
- 페이징 범위 밖(빈 목록, group-api 호출 없음)
- 없는 경로(404), 허용하지 않는 메서드(405)

**실행 흐름**
- `{service}/infra/test.sh`
  1. 테스트 전용 네트워크와 Postgres 컨테이너를 띄운다. DB 포트는 호스트에 열지 않는다.
  2. JDK 25 컨테이너에서 Gradle wrapper로 `test`와 `e2eTest`를 실행한다. 앱이 기동하면서 Flyway가 스키마와 더미 데이터를 넣는다.
  3. 성공·실패와 관계없이(`trap`) 컨테이너와 네트워크를 제거한다.
- `scripts/test-all.sh` (전체 회귀)
  1. group-api `test.sh`를 실행한다.
  2. member-api `test.sh`를 실행한다.
  3. 전체 스택을 별도 이름과 네트워크로 띄워 풀스택 e2e를 실행한다.
  4. 정리한다.
- Gradle 의존성 캐시는 서비스별 Docker 볼륨(`group-api-gradle-cache`, `member-api-gradle-cache`)으로 재사용해 반복 실행 속도를 높인다. 볼륨을 서비스마다 나눈 이유는 두 컨테이너가 같은 캐시를 동시에 쓸 때 생기는 Gradle 잠금 충돌을 피하기 위해서다.
- 개발용으로 띄운 스택과 테스트 컨테이너는 이름·네트워크를 달리해 충돌하지 않게 한다 (`*-test`, `*-e2e`, `*-test-net`, `task-e2e-net`).
- Gradle 테스트 태스크는 매번 실행되도록 up-to-date 검사와 빌드 캐시를 끈다. 테스트 결과가 DB 상태에 달려 있기 때문이다.

## 10. 확장 지점

- **Command 측 추가**
  1. `application/command/`(Command + CommandHandler)를 만든다.
  2. `domain`에 애그리거트를 둔다.
  3. 쓰기용 포트(`MemberWritePort`)와 `infrastructure/persistence` 구현을 만든다.
  - Query 측 코드는 바꿀 필요가 없다.
- **저장소 교체**: 포트 구현(`infrastructure/persistence`)만 바꾼다. 읽기 전용 복제본이나 별도 조회 DB로 분리할 수도 있다.
- **group-api 연동 방식 변경**: `GroupQueryPort` 구현만 바꾼다. 캐시 추가, 다른 프로토콜로 전환 등이 해당한다.

## 11. 기술 스택

| 영역 | 선택 (고정 버전) |
|---|---|
| 언어/런타임 | Kotlin 2.5.0, JDK 25 (Gradle toolchain) |
| 프레임워크 | Spring Boot 4.2.0 / Spring Framework 7.1 (Web MVC, 가상 스레드) |
| DB 접근 | Spring `JdbcClient` (조회 전용 SQL 프로젝션), Flyway 12 |
| DB | PostgreSQL 18 |
| 서비스 간 호출 | HTTP Interface(`@HttpExchange`) + `RestClient`, Spring Framework 7 내장 `@Retryable` |
| API 문서 | springdoc-openapi 3.2.1 (Swagger UI) |
| 로깅 | Spring Boot structured logging (ECS JSON) |
| 추적 | Micrometer Tracing + OpenTelemetry 브리지 (W3C `traceparent`, exporter 없음) |
| 테스트 | JUnit 6 (Jupiter), MockK 1.14.13, WireMock 3.13.2, ArchUnit 1.5.1, `RestTestClient` |
| 빌드 | Gradle 9.9.3 (Kotlin DSL, 버전 카탈로그, JVM Test Suite), 서비스별 독립 빌드 |
| 컨테이너 | `eclipse-temurin:25-jdk` 빌드·테스트 이미지, `eclipse-temurin:25-jre` 실행 이미지, `postgres:18` |

버전은 각 서비스의 `gradle/libs.versions.toml`에 고정한다. Spring 관련 라이브러리 버전은 Spring Boot BOM이 관리한다.

### 최신 스펙 활용

| 대상 | 활용 |
|---|---|
| JDK 25 | 가상 스레드로 요청을 처리한다. group-api 호출 같은 블로킹 I/O가 스레드를 오래 점유하지 않는다. |
| Spring Framework 7 / Spring Boot 4 | `@ImportHttpServices`로 HTTP Interface 클라이언트를 등록한다. 내장 resilience(`@Retryable`)로 재시도하고, JSpecify 기반 null-safety와 Jackson 3를 쓴다. |
| Spring Boot structured logging | 별도 인코더 라이브러리 없이 설정만으로 JSON 로그 파일을 남긴다. |
| RFC 9457 ProblemDetail | 프레임워크 기본 지원으로 오류 응답 형식을 통일한다. |
| Gradle 9 | 버전 카탈로그와 JDK toolchain을 쓴다. JVM Test Suite로 `e2eTest`·`systemTest` source set을 구성한다. |
| Kotlin 2.5 | K2 컴파일러를 쓴다. Spring의 JSpecify null 정보를 Kotlin 타입으로 받는다. `@JvmInline value class`로 `MemberId`를 감싼다. |
| Spring Framework 7 테스트 | `RestTestClient`로 MockMvc 없이 실제 서버를 HTTP로 호출한다 (e2e·풀스택 e2e). |

## 12. 구현 순서

1. **group-api**: Gradle 설정 → 스키마·더미 데이터 → Query 측(포트·핸들러·어댑터) → API·오류 처리 → Swagger·로깅·health → unit·e2e → `infra` 스크립트
2. **member-api**: 같은 순서로 진행하고, group-api 클라이언트(자체 DTO·타임아웃·재시도)를 추가한다
3. **scripts/**: `up.sh`, `down.sh`, `test-all.sh`와 풀스택 e2e
4. **README**: 실행 방법을 자세히 적는다 (사전 준비, 구동, Swagger 확인, 테스트, 로그 위치, 정리)
5. 전체 회귀 테스트를 실행한다

모든 단계를 완료했고, 전체 회귀 테스트 132개가 통과했다 (2026-12-04).
