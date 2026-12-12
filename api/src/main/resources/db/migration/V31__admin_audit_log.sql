-- 관리자 감사 로그(4단계 PR ④, PLANNING.md "관리자 운영 도구"). 누가·언제·무엇을·전후 값을 남긴다.
-- 변경과 같은 트랜잭션에서 INSERT만 한다(수정·삭제 경로를 두지 않는다). api의 AdminAuditLogger만 쓴다.
CREATE TABLE admin_audit_log (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    -- 관리자 회원 id. FK를 두지 않는다: 탈퇴해도 기록은 남아야 한다
    member_id   BIGINT      NOT NULL,
    -- RECALL_CANDIDATE_ACCEPT / RECALL_CANDIDATE_REJECT / RECALL_UNLINK
    action      VARCHAR(50) NOT NULL,
    -- RECALL. 후보 동작도 회수 기준으로 모아 본다
    target_type VARCHAR(50) NOT NULL,
    target_id   BIGINT      NOT NULL,
    -- 바뀐 값만(productId, matchStatus, matchedAt, candidateId, candidateStatus)
    before      JSONB,
    after       JSONB,
    created_at  TIMESTAMP   NOT NULL
);

CREATE INDEX idx_admin_audit_log_target ON admin_audit_log (target_type, target_id);
