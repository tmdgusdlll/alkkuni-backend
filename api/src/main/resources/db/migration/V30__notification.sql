-- 회수 알림 한 건(4단계 PR ③, PLANNING.md "회수 매칭·알림"). 발송 batch(notify-recalls)가 매일 대상을 다시 계산해 PENDING으로 넣고 보낸다.
-- batch가 JDBC로만 다루고 api는 읽지 않아 엔티티를 두지 않는다.
CREATE TABLE notification (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    -- 탈퇴하면 알림 기록도 함께 지운다
    member_id       BIGINT      NOT NULL REFERENCES member (id) ON DELETE CASCADE,
    -- 회수는 지우지 않는다(목록에서 빠지면 DELISTED)
    recall_id       BIGINT      NOT NULL REFERENCES recall (id),
    -- PENDING(보낼 것·일시 오류로 다시 보낼 것) / SENT / FAILED(주소 문제, 또는 일시 오류 3번째)
    status          VARCHAR(20) NOT NULL CHECK (status IN ('PENDING', 'SENT', 'FAILED')),
    attempts        INT         NOT NULL DEFAULT 0,
    created_at      TIMESTAMP   NOT NULL,
    last_attempt_at TIMESTAMP,
    sent_at         TIMESTAMP,
    -- 같은 회수를 같은 회원에게 두 번 보내지 않는다. 대상 계산은 ON CONFLICT DO NOTHING으로 매일 다시 넣는다
    UNIQUE (member_id, recall_id)
);
