-- 그룹과 그룹 소속 정보.
-- 멤버 정보는 member-api 의 DB 에 있으므로 여기에는 멤버 ID(논리 키)만 둔다. DB 가 달라 FK 는 걸 수 없다.

CREATE TABLE groups (
    id         VARCHAR(10)  PRIMARY KEY CHECK (id ~ '^[a-z0-9]{10}$'),
    name       VARCHAR(100) NOT NULL UNIQUE,
    pricing    VARCHAR(20)  NOT NULL CHECK (pricing IN ('FREE', 'ADVANCED', 'PREMIUM')),
    created_at TIMESTAMPTZ  NOT NULL
);

CREATE TABLE group_members (
    -- PK 이므로 멤버는 최대 1개 그룹에만 소속된다.
    member_id     VARCHAR(10) PRIMARY KEY CHECK (member_id ~ '^[a-z0-9]{10}$'),
    group_id      VARCHAR(10) NOT NULL REFERENCES groups (id),
    permission    VARCHAR(20) NOT NULL CHECK (permission IN ('VIEWER', 'EDITOR', 'ADMIN')),
    -- 멤버가 그룹에 추가된 시각 (UTC)
    registered_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_group_members_group_id ON group_members (group_id);
