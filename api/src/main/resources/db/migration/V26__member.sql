-- 회원과 소셜 계정(PLANNING.md "인증", 3단계). core Member·SocialAccount 엔티티와 1:1(ddl-auto=validate).
-- 여러 제공자로 가입한 같은 사람은 MVP에서 합치지 않는다. 그래서 이메일은 유니크가 아니고 식별에 쓰지 않는다
-- (카카오 권고: 이메일은 사용자가 바꿀 수 있다). 회원은 (제공자, 제공자 사용자 ID)로 찾는다.
CREATE TABLE member (
    id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    -- 제공자가 준 이메일. 동의를 거부했거나 주지 않으면 NULL(2026-12-06 정함: 직접 입력·확인 메일은 4단계 알림 설정 때)
    email          VARCHAR(255),
    -- 제공자가 인증된 이메일이라고 한 경우만 true. 회수 알림은 true인 주소로만 보낸다(4단계)
    email_verified BOOLEAN      NOT NULL DEFAULT false,
    nickname       VARCHAR(100),
    role           VARCHAR(20)  NOT NULL CHECK (role IN ('USER', 'ADMIN')),
    created_at     TIMESTAMP    NOT NULL
);

CREATE TABLE social_account (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    member_id        BIGINT       NOT NULL REFERENCES member (id) ON DELETE CASCADE,
    provider         VARCHAR(20)  NOT NULL CHECK (provider IN ('KAKAO', 'NAVER', 'GOOGLE')),
    provider_user_id VARCHAR(255) NOT NULL,
    created_at       TIMESTAMP    NOT NULL,
    UNIQUE (provider, provider_user_id)
);

-- 탈퇴·연결 해제 때 회원의 소셜 계정을 지운다(ON DELETE CASCADE가 FK 쪽을 찾는다).
CREATE INDEX idx_social_account_member_id ON social_account (member_id);

-- 로그인 세션 저장소(spring-session-jdbc 4.1 schema-postgresql.sql 그대로, ADR-011).
-- 기본값(api 메모리)이면 배포·재시작 때 모든 사용자가 로그아웃된다. 스키마는 Flyway가 만들고 Spring Session은 만들지 않는다.
CREATE TABLE SPRING_SESSION (
    PRIMARY_ID CHAR(36) NOT NULL,
    SESSION_ID CHAR(36) NOT NULL,
    CREATION_TIME BIGINT NOT NULL,
    LAST_ACCESS_TIME BIGINT NOT NULL,
    MAX_INACTIVE_INTERVAL INT NOT NULL,
    EXPIRY_TIME BIGINT NOT NULL,
    PRINCIPAL_NAME VARCHAR(100),
    CONSTRAINT SPRING_SESSION_PK PRIMARY KEY (PRIMARY_ID)
);

CREATE UNIQUE INDEX SPRING_SESSION_IX1 ON SPRING_SESSION (SESSION_ID);
CREATE INDEX SPRING_SESSION_IX2 ON SPRING_SESSION (EXPIRY_TIME);
CREATE INDEX SPRING_SESSION_IX3 ON SPRING_SESSION (PRINCIPAL_NAME);

CREATE TABLE SPRING_SESSION_ATTRIBUTES (
    SESSION_PRIMARY_ID CHAR(36) NOT NULL,
    ATTRIBUTE_NAME VARCHAR(200) NOT NULL,
    ATTRIBUTE_BYTES BYTEA NOT NULL,
    CONSTRAINT SPRING_SESSION_ATTRIBUTES_PK PRIMARY KEY (SESSION_PRIMARY_ID, ATTRIBUTE_NAME),
    CONSTRAINT SPRING_SESSION_ATTRIBUTES_FK FOREIGN KEY (SESSION_PRIMARY_ID) REFERENCES SPRING_SESSION(PRIMARY_ID) ON DELETE CASCADE
);
