-- 멤버 기본 정보. 그룹 정보는 group-api 가 갖고 있으며 여기에는 없다.

CREATE TABLE members (
    id            VARCHAR(10)  PRIMARY KEY CHECK (id ~ '^[a-z0-9]{10}$'),
    -- 이름 정렬은 코드포인트(바이트) 순서로 고정한다. (로케일에 따라 정렬 결과가 달라지지 않게)
    name          VARCHAR(100) COLLATE "C" NOT NULL,
    email         VARCHAR(255) NOT NULL UNIQUE,
    address       VARCHAR(255),
    -- 가입 시각 (UTC)
    registered_at TIMESTAMPTZ  NOT NULL
);

-- 이름 정렬 페이징용. 동명이인은 id 로 2차 정렬한다.
CREATE INDEX idx_members_name_id ON members (name, id);
