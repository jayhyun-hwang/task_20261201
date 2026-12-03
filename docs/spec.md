# API 명세

## 1. 멤버 조회 서비스

- 멤버 정보 조회를 담당한다. 멤버 기본 정보가 저장된 data store에 직접 접근한다.
- 멤버 기본 정보에는 그룹 정보가 없다. 그룹 정보가 필요하면 그룹 조회 서비스를 호출해 조합한다.
- 사용자 요청을 받는 외부 라우팅과 연결되어 있고, 다른 자사 서비스와 연결될 수도 있다.
  구현된 시그니처를 다른 서비스나 front-end에 제공해야 할 수 있다.

### GET /api/members — 멤버 목록 조회

등록된 멤버의 요약 정보를 목록으로 반환한다.

- 멤버 ID, 이름, 소속 그룹 이름, 그룹 내 권한을 하나의 Object로 하는 리스트를 반환한다.
- 멤버 정보는 멤버 테이블에서 직접 조회한다.
- 그룹 정보는 멤버 ID를 그룹 조회 서비스에 전달해 획득한 뒤 DTO로 조합한다.
- 멤버 이름(name) 기준 오름/내림차순 정렬만 가능하다.
- 페이징 필수.
- Request: Query string 또는 Body로 pagination·sorting 정보 전달
- Response (성공 시 200 OK, application/json)

```json
{
    "members":
    [
        { "id": "tu3fgxd45k", "name": "user1", "group": "Test1", "permission": "Editor" },
        { "id": "dj8fy4bewk", "name": "user2", "group": "Test1", "permission": "Viewer" },
        ...
    ]
}
```

### GET /api/member — 멤버 상세 조회

선택한 멤버의 기본 정보와 속한 그룹의 상세 정보를 반환한다.

- 멤버 ID로 멤버 테이블에서 기본 정보를 직접 조회한다.
- 소속 그룹 정보는 그룹 조회 서비스를 호출해 획득한 뒤 조합한다.
- Request: Path, Query string 또는 Body로 멤버 ID 전달
- Response (성공 시 200 OK, application/json)

```json
{
    "id": "tu3fgxd45k",
    "name": "user1",
    "email": "user1@company.com",
    "address": "seoul, gangnamgu",
    "registeredDate": "2026-08-15 13:00", // 해당 멤버가 join 한 시각
    "group": {
        "id": "arutjf9348",
        "name": "Test1",
        "registeredDate": "2026-08-15 13:00",
        "pricing": "Premium",
        "permission": "Editor"
    }
}
```

---

## 2. 그룹 조회 서비스

- 그룹 정보 조회를 담당한다. 이 서비스의 data store에 직접 접근한다.
- data store에는 그룹 정보와 그룹에 포함된 멤버의 최소 정보(멤버 ID)만 있고,
  멤버 ID를 논리적(혹은 물리적) key로 인식하는 컬럼이 있다.
- 외부 라우팅과 연결되지 않은 internal service다. 다른 자사 서비스와의 연결을 전제하므로
  시그니처를 공유해야 하고, 호출 모듈을 직접 제공해야 할 수도 있다.

### GET /api/groups/summary — 멤버 ID 배열 기반 그룹 요약

멤버 ID 배열을 받아 해당 멤버들이 속한 그룹들의 요약 정보를 반환한다.

- 각 멤버가 소속된 그룹을 조회한 뒤, 그룹 이름과 그룹 내 멤버의 권한을 반환한다.
- Request: Query string 또는 Body로 멤버 ID 배열 전달
- Response (성공 시 200 OK, application/json)

```json
{
    "groups": [
        {
            "groupId": "arutjf9348",
            "groupName": "Test1",
            "totalMemberCount": 2,
            "members": [
                { "memberId": "tu3fgxd45k", "permission": "Editor" },
                { "memberId": "dj8fy4bewk", "permission": "Viewer" }
            ]
        }
    ]
}
```

### GET /api/group — 특정 멤버의 소속 그룹 상세

멤버 ID를 받아 해당 멤버가 소속된 그룹의 상세 정보를 반환한다.

- Request: Path나 Query string으로 멤버 ID 전달
- Response (성공 시 200 OK, application/json)

```json
{
    "memberId": "tu3fgxd45k",
    "groupId": "arutjf9348",
    "groupName": "Test1",
    "registeredDate": "2026-08-15 13:00", // 해당 멤버가 그룹에 추가된 시각
    "pricing": "Premium",
    "permission": "Editor"
}
```
